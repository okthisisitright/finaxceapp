package app.finaxce;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class LedgerBackup {
    static final int EXPORT = 7201;
    static final int IMPORT = 7202;
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final Executor WORK = Executors.newSingleThreadExecutor();

    private LedgerBackup() {}

    static void run(Context context, int request, Uri file, Consumer<String> result) {
        Context application = context.getApplicationContext();
        WORK.execute(() -> {
            String message;
            try {
                if (request == EXPORT) {
                    exportFile(application, file);
                    message = "Backup saved.";
                } else {
                    Ledger restored = importFile(application, file);
                    FinaxceWidgets.refresh(application, restored);
                    message = "Backup restored.";
                }
            } catch (Ledger.Invalid exception) {
                message = exception.getMessage();
            } catch (IOException | JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
                message = request == EXPORT ? "Could not save a backup." : "This file could not be restored.";
            }
            String completion = message;
            new Handler(Looper.getMainLooper()).post(() -> result.accept(completion));
        });
    }

    private static void exportFile(Context context, Uri file) throws IOException, JSONException {
        LedgerStore store = new LedgerStore(context);
        byte[] bytes;
        synchronized (LedgerStore.LOCK) {
            JSONObject backup = new JSONObject().put("finaxceBackup", 1)
                    .put("ledger", LedgerStore.encode(store.load(LocalDate.now())))
                    .put("receipts", new JSONObject(store.preferences.getString(ReceiptInbox.KEY, "{}")));
            bytes = backup.toString().getBytes(StandardCharsets.UTF_8);
        }
        if (bytes.length > MAX_BYTES) throw new IOException("Backup is too large");
        try (OutputStream output = context.getContentResolver().openOutputStream(file, "wt")) {
            if (output == null) throw new IOException("No output stream");
            output.write(bytes);
        }
    }

    private static Ledger importFile(Context context, Uri file) throws IOException, JSONException {
        JSONObject backup = new JSONObject(read(context, file));
        if (backup.getInt("finaxceBackup") != 1) throw new IOException("Unsupported backup");
        Ledger incoming = LedgerStore.decode(backup.getJSONObject("ledger")).validated();
        JSONObject receipts = backup.getJSONObject("receipts");
        Iterator<String> keys = receipts.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!key.matches("[0-9a-f]{64}") || ReceiptInbox.item(receipts, key, incoming) == null) {
                throw new JSONException("Invalid receipt record");
            }
        }
        LedgerStore store = new LedgerStore(context);
        synchronized (LedgerStore.LOCK) {
            Ledger current = store.load(LocalDate.now());
            boolean modified = !current.entries.isEmpty() || !current.limits.isEmpty() || current.accounts.size() > Ledger.Account.DEFAULTS.size()
                    || current.categories.size() > Ledger.Category.DEFAULTS.size()
                    || new JSONObject(store.preferences.getString(ReceiptInbox.KEY, "{}")).length() > 0;
            if (modified) throw new Ledger.Invalid("Restore requires a fresh ledger with no records, custom accounts or categories.");
            if (!LedgerStore.write(store.preferences.edit(), incoming).putString(ReceiptInbox.KEY, receipts.toString()).commit()) {
                throw new IOException("Could not save backup");
            }
        }
        return incoming;
    }

    private static String read(Context context, Uri file) throws IOException {
        try (InputStream input = context.getContentResolver().openInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("No input stream");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_BYTES) throw new IOException("Backup is too large");
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
