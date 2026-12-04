package app.finaxce;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.util.Log;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class ReceiptWatch {
    private static final String SETTINGS = "jazzcash.watch";
    private static final String SEEN = "seen";
    private static final int BATCH = 8;
    private static final int MAX_BLOB = 24 * 1024 * 1024;
    private static final int MAX_SIDE = 2300;
    private static final Object LOCK = new Object();
    private static final Executor WORK = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Finaxce receipt scan");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static final class Config {
        final Uri folder;
        final String label;
        final long since;
        final boolean enabled;
        final boolean autoPost;
        final String wallet;
        final String accountId;
        final boolean includeExisting;

        Config(SharedPreferences settings) {
            String uri = settings.getString("folder", null);
            folder = uri == null ? null : Uri.parse(uri);
            label = settings.getString("label", "Selected folder");
            since = settings.getLong("since", 0);
            enabled = folder != null && settings.getBoolean("enabled", false);
            autoPost = settings.getBoolean("autoPost", true);
            wallet = settings.getString("wallet", "");
            accountId = settings.getString("account", Ledger.Account.CASH.id);
            includeExisting = settings.getBoolean("includeExisting", false);
        }
    }

    static final class Report {
        final int added;
        final int review;
        final int errors;
        final boolean more;
        final boolean unavailable;

        Report(int added, int review, int errors, boolean more, boolean unavailable) {
            this.added = added;
            this.review = review;
            this.errors = errors;
            this.more = more;
            this.unavailable = unavailable;
        }
    }

    private static final class ImageFile {
        final Uri uri;
        final long changed;
        final long size;
        final String token;

        ImageFile(Uri uri, String id, long changed, long size) {
            this.uri = uri;
            this.changed = changed;
            this.size = size;
            token = ReceiptInbox.hash(id + "|" + changed + "|" + size);
        }
    }

    private ReceiptWatch() {}

    static Config config(Context context) {
        return new Config(settings(context));
    }

    static void setFolder(Context context, Uri uri, String label) throws IOException {
        synchronized (LOCK) {
            SharedPreferences settings = settings(context);
            Config current = new Config(settings);
            SharedPreferences.Editor edit = settings.edit().putString("folder", uri.toString())
                    .putString("label", label).putBoolean("enabled", true);
            if (!uri.equals(current.folder)) {
                edit.putLong("since", System.currentTimeMillis()).remove(SEEN).remove("skipped").remove("retry").remove("baselined");
            }
            if (!edit.commit()) throw new IOException("Could not save folder");
        }
    }

    static void setEnabled(Context context, boolean enabled) throws IOException {
        synchronized (LOCK) {
            if (!settings(context).edit().putBoolean("enabled", enabled).commit()) {
                throw new IOException("Could not change receipt watcher");
            }
        }
    }

    static void setOptions(Context context, String wallet, boolean autoPost, Ledger.Account account)
            throws IOException {
        synchronized (LOCK) {
            if (!settings(context).edit().putString("wallet", wallet).putBoolean("autoPost", autoPost)
                    .putString("account", account.id).commit()) throw new IOException("Could not save receipt options");
        }
    }

    static void setIncludeExisting(Context context, boolean include) throws IOException {
        synchronized (LOCK) {
            SharedPreferences settings = settings(context);
            SharedPreferences.Editor edit = settings.edit().putBoolean("includeExisting", include);
            // Previous versions did not track which images they skipped during the first scan.
            if (include && !settings.contains("skipped")) edit.remove(SEEN).remove("retry").remove("baselined");
            if (!edit.commit()) throw new IOException("Could not save receipt history option");
        }
    }

    static boolean isPkr(Context context) {
        try {
            return new LedgerStore(context).load(LocalDate.now()).currency == Ledger.Currency.PKR;
        } catch (JSONException | IllegalArgumentException | java.time.DateTimeException ignored) {
            return false;
        }
    }

    static void disconnect(Context context) throws IOException {
        synchronized (LOCK) {
            if (!settings(context).edit().remove("folder").remove("label").remove("since").remove(SEEN)
                    .remove("skipped").remove("retry").remove("baselined").putBoolean("enabled", false).commit()) {
                throw new IOException("Could not remove folder");
            }
        }
    }

    static Uri childUri(Uri folder) {
        return DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder));
    }

    static void scanAsync(Context context, Consumer<Report> callback) {
        Context application = context.getApplicationContext();
        WORK.execute(() -> {
            Report report;
            try {
                report = scan(application);
            } catch (RuntimeException exception) {
                Log.w("Finaxce", "Receipt folder unavailable");
                report = new Report(0, 0, 0, false, true);
            }
            Report result = report;
            MAIN.post(() -> callback.accept(result));
        });
    }

    static void importImage(Context context, Uri uri, Consumer<Report> callback) {
        Context application = context.getApplicationContext();
        WORK.execute(() -> {
            ReceiptInbox.Item item = null;
            int errors = 0;
            try (TextRecognizer reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
                String fingerprint = fingerprint(application.getContentResolver(), uri);
                item = recognize(application, reader, uri, fingerprint, null);
            } catch (Exception exception) {
                errors = 1;
                Log.w("Finaxce", "Could not read selected receipt");
            }
            Report report = report(item, errors);
            MAIN.post(() -> callback.accept(report));
        });
    }

    private static Report scan(Context context) {
        Config config = config(context);
        if (!config.enabled || !isPkr(context)) return new Report(0, 0, 0, false, false);
        ContentResolver resolver = context.getContentResolver();
        List<ImageFile> images = files(resolver, config.folder);
        if (images == null) return new Report(0, 0, 0, false, true);

        SharedPreferences settings = settings(context);
        Set<String> seen = new HashSet<>(settings.getStringSet(SEEN, java.util.Collections.emptySet()));
        Set<String> skipped = new HashSet<>(settings.getStringSet("skipped", java.util.Collections.emptySet()));
        Set<String> retry = new HashSet<>(settings.getStringSet("retry", java.util.Collections.emptySet()));
        boolean first = !settings.getBoolean("baselined", false);
        Set<String> current = new HashSet<>();
        List<ImageFile> pending = new ArrayList<>();
        for (ImageFile image : images) {
            current.add(image.token);
            if (first && image.changed <= config.since && !seen.contains(image.token)) skipped.add(image.token);
            if (!seen.contains(image.token) && (config.includeExisting || !skipped.contains(image.token))) pending.add(image);
        }
        seen.retainAll(current);
        retry.retainAll(current);
        skipped.retainAll(current);
        if (!saveSeen(context, config, seen, retry, skipped)) return new Report(0, 0, 0, false, false);
        pending.sort(Comparator.comparingLong((ImageFile image) -> image.changed).reversed());

        int added = 0;
        int review = 0;
        int errors = 0;
        int handled = 0;
        if (pending.isEmpty()) return new Report(0, 0, 0, false, false);
        try (TextRecognizer reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
            for (ImageFile image : pending) {
                if (handled >= BATCH || !currentConfig(context, config)) break;
                handled++;
                try {
                    if (image.size <= MAX_BLOB) {
                        String fingerprint = fingerprint(resolver, image.uri);
                        ReceiptInbox.Item item = recognize(context, reader, image.uri, fingerprint, config);
                        Report result = report(item, 0);
                        added += result.added;
                        review += result.review;
                    }
                    seen.add(image.token);
                    skipped.remove(image.token);
                    retry.remove(image.token);
                } catch (Exception exception) {
                    errors++;
                    if (!retry.add(image.token)) {
                        seen.add(image.token);
                        retry.remove(image.token);
                    }
                }
            }
        } catch (Exception exception) {
            errors++;
        }
        saveSeen(context, config, seen, retry, skipped);
        return new Report(added, review, errors, pending.size() > handled, false);
    }

    private static List<ImageFile> files(ContentResolver resolver, Uri tree) {
        String id = DocumentsContract.Document.COLUMN_DOCUMENT_ID;
        String type = DocumentsContract.Document.COLUMN_MIME_TYPE;
        String name = DocumentsContract.Document.COLUMN_DISPLAY_NAME;
        String changed = DocumentsContract.Document.COLUMN_LAST_MODIFIED;
        String size = DocumentsContract.Document.COLUMN_SIZE;
        List<ImageFile> result = new ArrayList<>();
        try (Cursor cursor = resolver.query(childUri(tree), new String[] {id, type, name, changed, size},
                null, null, null)) {
            if (cursor == null) return null;
            while (cursor.moveToNext()) {
                String mime = cursor.getString(1);
                String filename = cursor.getString(2);
                if (mime == null || !mime.startsWith("image/")) {
                    if (filename == null || !filename.toLowerCase(Locale.ROOT).matches(".*\\.(jpg|jpeg|png|webp|heif|heic)$")) {
                        continue;
                    }
                }
                String document = cursor.getString(0);
                if (document == null) continue;
                Uri uri = DocumentsContract.buildDocumentUriUsingTree(tree, document);
                result.add(new ImageFile(uri, document, cursor.getLong(3), cursor.getLong(4)));
            }
        } catch (IllegalArgumentException | SecurityException exception) {
            return null;
        }
        return result;
    }

    private static ReceiptInbox.Item recognize(Context context, TextRecognizer reader, Uri uri,
                                                String fingerprint, Config scan)
            throws Exception {
        Bitmap image = bitmap(context.getContentResolver(), uri);
        int rotation = rotation(context.getContentResolver(), uri);
        Text recognized = Tasks.await(reader.process(InputImage.fromBitmap(image, rotation)),
                55, TimeUnit.SECONDS);
        String text = receiptText(recognized);
        synchronized (LOCK) {
            Config config = config(context);
            if (scan != null && !same(config, scan)) return null;
            JazzCashReceipt receipt = JazzCashReceipt.parse(text, config.wallet, LocalDate.now());
            if (receipt == null) return null;
            ReceiptInbox.Item item = new ReceiptInbox(context).accept(receipt, fingerprint, config.accountId, config.autoPost);
            if (item != null) {
                ReceiptAlerts.post(context, item);
                if (item.status == ReceiptInbox.Status.POSTED) {
                    try {
                        FinaxceWidgets.refresh(context, new LedgerStore(context).load(LocalDate.now()));
                    } catch (JSONException ignored) {
                        // The entry is already saved and can be opened from the inbox.
                    }
                }
            }
            return item;
        }
    }

    private static String receiptText(Text recognized) {
        List<ReceiptRows.Line> lines = new ArrayList<>();
        for (Text.TextBlock block : recognized.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect bounds = line.getBoundingBox();
                if (bounds != null && !bounds.isEmpty()) {
                    lines.add(new ReceiptRows.Line(line.getText(), bounds.left, bounds.top, bounds.right, bounds.bottom));
                }
            }
        }
        return lines.isEmpty() ? recognized.getText() : ReceiptRows.read(lines);
    }

    private static Bitmap bitmap(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream stream = open(resolver, uri)) {
            BitmapFactory.decodeStream(stream, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Unrecognized image");
        options.inSampleSize = 1;
        int longer = Math.max(options.outWidth, options.outHeight);
        while (longer / options.inSampleSize > MAX_SIDE) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        try (InputStream stream = open(resolver, uri)) {
            Bitmap image = BitmapFactory.decodeStream(stream, null, options);
            if (image == null) throw new IOException("Unreadable image");
            return image;
        }
    }

    private static int rotation(ContentResolver resolver, Uri uri) {
        try (InputStream stream = open(resolver, uri)) {
            int value = new ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            if (value == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (value == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (value == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (IOException ignored) {
            // Screenshots commonly omit EXIF metadata.
        }
        return 0;
    }

    private static String fingerprint(ContentResolver resolver, Uri uri) throws IOException {
        MessageDigest digest = ReceiptInbox.digest();
        int total = 0;
        try (InputStream stream = open(resolver, uri)) {
            byte[] buffer = new byte[16 * 1024];
            int bytes;
            while ((bytes = stream.read(buffer)) != -1) {
                total += bytes;
                if (total > MAX_BLOB) throw new IOException("Image is too large");
                digest.update(buffer, 0, bytes);
            }
        }
        return ReceiptInbox.hex(digest.digest());
    }

    private static InputStream open(ContentResolver resolver, Uri uri) throws IOException {
        InputStream stream = resolver.openInputStream(uri);
        if (stream == null) throw new IOException("Image could not be opened");
        return stream;
    }

    private static boolean saveSeen(Context context, Config scan, Set<String> seen, Set<String> retry, Set<String> skipped) {
        synchronized (LOCK) {
            if (!currentConfig(context, scan)) return false;
            return settings(context).edit().putStringSet(SEEN, new HashSet<>(seen))
                    .putStringSet("retry", new HashSet<>(retry)).putStringSet("skipped", new HashSet<>(skipped))
                    .putBoolean("baselined", true).commit();
        }
    }

    private static boolean currentConfig(Context context, Config scan) {
        return same(config(context), scan);
    }

    private static boolean same(Config current, Config scan) {
        return current.enabled && scan.folder.equals(current.folder) && scan.since == current.since
                && current.includeExisting == scan.includeExisting;
    }

    private static Report report(ReceiptInbox.Item item, int errors) {
        return new Report(item != null && item.status == ReceiptInbox.Status.POSTED ? 1 : 0,
                item != null && item.status == ReceiptInbox.Status.REVIEW ? 1 : 0, errors, false, false);
    }

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
    }
}
