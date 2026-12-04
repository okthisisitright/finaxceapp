package app.finaxce;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class ReceiptController {
    private static final int PICK_FOLDER = 7101;
    private static final int PICK_IMAGE = 7102;
    private static final int ALERT_PERMISSION = 7103;

    private final Activity activity;
    private final Supplier<UiKit> currentUi;
    private final Supplier<Ledger> ledger;
    private final Consumer<String> message;
    private final Consumer<String> editReceipt;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable queuedScan = () -> scan(false);
    private final ContentObserver changes = new ContentObserver(main) {
        @Override public void onChange(boolean selfChange) {
            queueScan(2200);
        }
    };
    private Panels.Surface panel;
    private LinearLayout inboxRows;
    private boolean watching;
    private boolean scanning;

    ReceiptController(Activity activity, Supplier<UiKit> currentUi, Supplier<Ledger> ledger,
                      Consumer<String> message, Consumer<String> editReceipt) {
        this.activity = activity;
        this.currentUi = currentUi;
        this.ledger = ledger;
        this.message = message;
        this.editReceipt = editReceipt;
    }

    void resume() {
        ReceiptWatch.Config config = ReceiptWatch.config(activity);
        if (!config.enabled || ledger.get().currency != Ledger.Currency.PKR) return;
        configureJobs(false);
        if (!watching) {
            try {
                activity.getContentResolver().registerContentObserver(ReceiptWatch.childUri(config.folder), true, changes);
                watching = true;
            } catch (IllegalArgumentException | SecurityException ignored) {
                // The scheduled scan remains available when a provider cannot be observed.
            }
        }
        queueScan(300);
    }

    void pause() {
        main.removeCallbacks(queuedScan);
        if (watching) activity.getContentResolver().unregisterContentObserver(changes);
        watching = false;
    }

    private void queueScan(long delay) {
        main.removeCallbacks(queuedScan);
        main.postDelayed(queuedScan, delay);
    }

    void show() {
        closePanel();
        UiKit ui = currentUi.get();
        ReceiptWatch.Config config = ReceiptWatch.config(activity);
        LinearLayout content = ui.column();
        panel = new Panels.Surface(ui, "JazzCash receipts", content, true);

        boolean usesPkr = ledger.get().currency == Ledger.Currency.PKR;
        Ledger.Account selected = ledger.get().account(config.accountId);
        if (selected == null) selected = Ledger.Account.CASH;
        String folder = config.folder == null ? "Choose a receipts folder" : config.label;
        TextView heading = ui.text(folder, 18, ui.theme.ink, true);
        heading.setTextIsSelectable(false);
        content.addView(heading);
        String status = config.folder == null
                ? "Choose the folder where you save JazzCash receipt images. Finaxce reads new images on this phone."
                : (config.enabled ? "Watching for new images" : "Watching paused") + " · " + selected.label;
        ui.addBelow(content, ui.text(status, 14, ui.theme.muted, false), MATCH, WRAP, 4);

        if (!usesPkr) {
            ui.addBelow(content, ui.text("JazzCash receipts use PKR. Set the ledger currency to PKR to import them.",
                    14, ui.theme.muted, false), MATCH, WRAP, 8);
        }
        CheckBox previous = new CheckBox(ui.context);
        previous.setText("Record previous receipts");
        previous.setTextColor(ui.theme.ink);
        previous.setMinHeight(ui.dp(48));
        previous.setChecked(config.includeExisting);
        previous.setEnabled(usesPkr);
        previous.setOnCheckedChangeListener((view, checked) -> {
            try {
                ReceiptWatch.setIncludeExisting(activity, checked);
                changeMonitoring();
            } catch (IOException exception) {
                message.accept("Could not save receipt history option.");
                show();
            }
        });
        ui.addBelow(content, previous, MATCH, WRAP, 8);
        ui.addBelow(content, ui.text("Turn on to scan images already in the folder. Otherwise watching starts when you connect it.",
                13, ui.theme.muted, false), MATCH, WRAP, 2);
        LinearLayout quick = ui.row();
        Button folderButton = button(ui, config.folder == null ? "Choose folder" : "Change folder", this::pickFolder);
        folderButton.setEnabled(usesPkr);
        quick.addView(folderButton, ui.weighted(0));
        Button importButton = button(ui, "Import one image", this::pickImage);
        importButton.setEnabled(usesPkr);
        quick.addView(importButton, ui.weighted(8));
        ui.addBelow(content, quick, MATCH, WRAP, 12);

        if (config.folder != null) {
            LinearLayout watcher = ui.row();
            Button scan = button(ui, "Scan now", () -> scan(true));
            scan.setEnabled(usesPkr && config.enabled && !scanning);
            watcher.addView(scan, ui.weighted(0));
            watcher.addView(button(ui, config.enabled ? "Pause watching" : "Resume watching",
                    () -> toggle(!config.enabled)), ui.weighted(8));
            ui.addBelow(content, watcher, MATCH, WRAP, 7);
        }
        ui.addBelow(content, button(ui, "Receipt options", this::options), MATCH, WRAP, 7);
        if (!ReceiptAlerts.available(activity)) {
            ui.addBelow(content, button(ui, "Enable notifications", () -> askAlerts(true)), MATCH, WRAP, 7);
        }

        LinearLayout headingRow = ui.sectionHeader("Needs attention");
        ui.addBelow(content, headingRow, MATCH, WRAP, 15);
        inboxRows = ui.column();
        ui.addBelow(content, inboxRows, MATCH, WRAP, 4);
        updateItems();
        showPanel();
    }

    void updateItems() {
        if (inboxRows == null) return;
        UiKit ui = currentUi.get();
        inboxRows.removeAllViews();
        List<ReceiptInbox.Item> pending;
        try {
            pending = new ReceiptInbox(activity).pending(ledger.get());
        } catch (JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
            inboxRows.addView(ui.text("Could not open the receipt inbox.", 14, ui.theme.muted, false));
            return;
        }
        if (pending.isEmpty()) {
            inboxRows.addView(ui.text("New receipts that need details will appear here.", 14, ui.theme.muted, false));
            return;
        }
        for (ReceiptInbox.Item item : pending) {
            String label = item.status == ReceiptInbox.Status.POSTED ? "Add details" : "Review receipt";
            if (item.cents != null) label += " · " + Ledger.Currency.PKR.money(item.cents);
            if (item.direction != null) {
                label += item.direction == JazzCashReceipt.Direction.RECEIVED ? " · Income" : " · Expense";
            }
            Button row = button(ui, label, () -> {
                closePanel();
                editReceipt.accept(item.key);
            });
            ui.addBelow(inboxRows, row, MATCH, WRAP, 6);
        }
    }

    void closePanel() {
        if (panel != null) panel.dismissNow();
        panel = null;
        inboxRows = null;
    }

    private void options() {
        closePanel();
        UiKit ui = currentUi.get();
        ReceiptWatch.Config config = ReceiptWatch.config(activity);
        LinearLayout content = ui.column();

        EditText wallet = ui.input("Optional", InputType.TYPE_CLASS_PHONE);
        wallet.setSingleLine(true);
        wallet.setText(config.wallet.length() == 10 ? "0" + config.wallet : config.wallet);
        content.addView(ui.labeled("Your JazzCash number or last four digits", wallet));
        ui.addBelow(content, ui.text("Helps tell which side of the transfer is yours. Stored on this phone.",
                13, ui.theme.muted, false), MATCH, WRAP, 5);

        CheckBox auto = new CheckBox(ui.context);
        auto.setText("Auto-add clear receipts");
        auto.setTextColor(ui.theme.ink);
        auto.setChecked(config.autoPost);
        auto.setMinHeight(ui.dp(48));
        ui.addBelow(content, auto, MATCH, WRAP, 7);
        Ledger.Account initial = ledger.get().account(config.accountId);
        if (initial == null || initial.kind != Ledger.AccountKind.CASH) initial = Ledger.Account.CASH;
        Ledger.Account[] account = {initial};
        Button selectAccount = Panels.choiceField(ui, "Ledger account", ledger.get().cashAccounts(),
                initial, chosen -> account[0] = chosen);
        ui.addBelow(content, ui.labeled("Ledger account", selectAccount), MATCH, WRAP, 7);
        if (config.folder != null) {
            ui.addBelow(content, button(ui, "Disconnect folder", this::disconnect), MATCH, WRAP, 8);
        }
        panel = new Panels.Surface(ui, "Receipt options", content, true);
        panel.action("Save options", true, false, () -> {
            String input = wallet.getText().toString().trim();
            String number = JazzCashReceipt.walletNumber(input);
            if (!input.isEmpty() && number.isEmpty()) {
                ui.error(wallet, "Enter your Pakistani mobile number or its last four digits");
                return;
            }
            try {
                ReceiptWatch.setOptions(activity, number, auto.isChecked(), account[0]);
                show();
            } catch (IOException exception) {
                message.accept("Could not save receipt options.");
            }
        });
        showPanel();
    }

    private void showPanel() {
        Panels.Surface current = panel;
        current.setOnDismissListener(dialog -> {
            if (panel == current) {
                panel = null;
                inboxRows = null;
            }
        });
        current.show();
    }

    private void pickFolder() {
        closePanel();
        Intent choose = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        activity.startActivityForResult(choose, PICK_FOLDER);
    }

    private void pickImage() {
        closePanel();
        Intent choose = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivityForResult(choose, PICK_IMAGE);
    }

    boolean result(int request, int result, Intent data) {
        if (request != PICK_FOLDER && request != PICK_IMAGE) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) {
            show();
            return true;
        }
        Uri uri = data.getData();
        if (request == PICK_FOLDER) {
            Uri previous = ReceiptWatch.config(activity).folder;
            try {
                if (!DocumentsContract.isTreeUri(uri)) throw new IllegalArgumentException();
                activity.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ReceiptWatch.setFolder(activity, uri, folderName(uri));
            } catch (IllegalArgumentException | SecurityException | IOException exception) {
                if (!uri.equals(previous)) release(uri);
                message.accept("Choose a folder that Android can share.");
                show();
                return true;
            }
            if (previous != null && !previous.equals(uri)) release(previous);
            changeMonitoring();
            show();
            askAlerts(false);
            return true;
        }
        message.accept("Reading the selected image…");
        ReceiptWatch.importImage(activity, uri, report -> {
            if (activity.isDestroyed()) return;
            if (report.errors > 0) message.accept("Could not read the selected image.");
            else if (report.added == 0 && report.review == 0) {
                message.accept("No new JazzCash receipt found.");
            } else {
                message.accept(report.added > 0 ? "JazzCash entry added." : "JazzCash receipt ready for review.");
            }
            show();
        });
        return true;
    }

    private static String folderName(Uri folder) {
        String id = DocumentsContract.getTreeDocumentId(folder);
        int slash = Math.max(id.lastIndexOf('/'), id.lastIndexOf(':'));
        String suffix = id.substring(slash + 1);
        return suffix.isEmpty() || suffix.matches("[0-9]+") ? "Selected folder" : suffix;
    }

    private void askAlerts(boolean fromButton) {
        if (ReceiptAlerts.available(activity)) return;
        if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, ALERT_PERMISSION);
        } else if (fromButton) {
            activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
        }
    }

    private void toggle(boolean enable) {
        try {
            ReceiptWatch.setEnabled(activity, enable);
            changeMonitoring();
            show();
        } catch (IOException exception) {
            message.accept("Could not change receipt watching.");
        }
    }

    private void disconnect() {
        Uri folder = ReceiptWatch.config(activity).folder;
        try {
            ReceiptWatch.disconnect(activity);
            if (folder != null) release(folder);
            changeMonitoring();
            show();
        } catch (IOException exception) {
            message.accept("Could not disconnect the folder.");
        }
    }

    private void release(Uri uri) {
        try {
            activity.getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // The user or the provider may have already revoked this grant.
        }
    }

    void changeMonitoring() {
        pause();
        configureJobs(true);
        resume();
    }

    private void configureJobs(boolean reset) {
        try {
            ReceiptJobs.configure(activity, reset);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            message.accept("Background receipt scanning is unavailable. Scan now still works.");
        }
    }

    private void scan(boolean interactive) {
        if (scanning) {
            if (interactive) message.accept("A receipt scan is already running.");
            else queueScan(2500);
            return;
        }
        if (!ReceiptWatch.config(activity).enabled) return;
        scanning = true;
        ReceiptWatch.scanAsync(activity, report -> {
            scanning = false;
            if (activity.isDestroyed()) return;
            if (interactive) {
                if (report.unavailable) message.accept("This folder is unavailable. Choose it again.");
                else if (report.added + report.review > 0) {
                    message.accept(report.added + " added · " + report.review + " to review");
                } else if (report.errors > 0) message.accept("Some images could not be read.");
                else message.accept("No new JazzCash receipts.");
            }
            updateItems();
            if (watching && report.more) queueScan(3500);
        });
    }

    private static Button button(UiKit ui, String label, Runnable click) {
        Button button = ui.button(label, ui.theme.ink, ui.theme.raised, 48);
        button.setOnClickListener(view -> click.run());
        return button;
    }
}
