package app.finaxce;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONException;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.Objects;
import java.util.function.UnaryOperator;

public final class MainActivity extends Activity {
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private enum Page {
        OVERVIEW("Overview"), TRANSACTIONS("Transactions"), BUDGETS("Budgets"), ACCOUNTS("Accounts");

        final String label;

        Page(String label) {
            this.label = label;
        }
    }

    private final LocalDate today = LocalDate.now();
    private Ledger ledger;
    private LedgerStore store;
    private ReceiptController receipts;
    private String ledgerRevision;
    private boolean writingLedger;
    private String queuedReceipt;
    private final SharedPreferences.OnSharedPreferenceChangeListener ledgerObserver = (preferences, key) -> {
        if (writingLedger) return;
        if (LedgerStore.KEY.equals(key)) refreshLedger();
        if (ReceiptInbox.KEY.equals(key) && receipts != null) receipts.updateItems();
    };
    private final HeroArt.Pictures pictures = new HeroArt.Pictures();
    private SharedPreferences appearanceSettings;
    private Appearance appearance;
    private Typography typography;
    private UiKit ui;
    private FrameLayout shell;
    private ThemeScenes.Backdrop backdrop;
    private ThemeScenes.Reveal themeOverlay;
    private LinearLayout root;
    private FrameLayout pageHost;
    private FrameLayout dockHost;
    private FinaxceDock dock;
    private ScrollView pageScroll;
    private RecyclerView activityList;
    private TextView notice;
    private Panels.Surface transactionEditor;
    private String startupNotice;
    private final EnumMap<Page, Viewport> viewports = new EnumMap<>(Page.class);
    private Page page = Page.OVERVIEW;
    private YearMonth month = YearMonth.from(today);
    private String range = "1M";
    private String search = "";
    private int transactionType = 0;
    private Ledger.Account transactionAccount;
    private boolean showBalance;
    private boolean storageReadable = true;

    @Override protected void onCreate(Bundle savedState) {
        setTheme(R.style.Theme_Finaxce);
        super.onCreate(savedState);
        store = new LedgerStore(this);
        try {
            synchronized (LedgerStore.LOCK) {
                ledger = store.load(today);
                ledgerRevision = store.preferences.getString(LedgerStore.KEY, null);
            }
        } catch (JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
            ledger = Ledger.sample(today);
            storageReadable = false;
            toast("Finaxce could not read saved data.");
        }

        if (savedState != null) {
            page = Page.valueOf(savedState.getString("page", "OVERVIEW"));
            month = YearMonth.parse(savedState.getString("month", month.toString()));
            range = savedState.getString("range", "1M");
            search = savedState.getString("search", "");
            transactionType = savedState.getInt("transactionType");
            String account = savedState.getString("transactionAccount");
            transactionAccount = account == null ? null : Ledger.Account.valueOf(account);
            showBalance = savedState.getBoolean("showBalance", false);
        }

        appearanceSettings = getSharedPreferences("appearance", MODE_PRIVATE);
        appearance = Appearance.fromPreference(appearanceSettings.getString("theme", null));
        typography = new Typography(this);
        ui = new UiKit(appearance.widgetContext(this), appearance, typography);
        receipts = new ReceiptController(this, () -> ui, () -> ledger, this::toast, this::openReceipt);

        shell = new FrameLayout(this);
        backdrop = new ThemeScenes.Backdrop(this, appearance);
        shell.addView(backdrop, new FrameLayout.LayoutParams(MATCH, MATCH));
        root = ui.column();
        root.setFocusableInTouchMode(true);
        pageHost = new FrameLayout(this);
        dockHost = new FrameLayout(this);
        root.addView(pageHost, new LinearLayout.LayoutParams(MATCH, 0, 1));
        root.addView(dockHost, new LinearLayout.LayoutParams(MATCH, WRAP));
        if (Build.VERSION.SDK_INT >= 30) {
            prepareEdgeToEdge();
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
                return insets;
            });
        }
        shell.addView(root, new FrameLayout.LayoutParams(MATCH, MATCH));
        setContentView(shell);
        root.requestApplyInsets();
        if (savedState != null) {
            for (Page tab : Page.values()) {
                int[] saved = savedState.getIntArray("viewport." + tab.name());
                if (saved != null && saved.length == 2) viewports.put(tab, new Viewport(saved[0], saved[1]));
            }
        }
        render(viewports.get(page), 0);
        if (!handleLaunchAction(getIntent()) && savedState == null) LaunchScene.show(shell, ui);
        if (startupNotice != null) toast(startupNotice);
    }

    @Override protected void onStart() {
        super.onStart();
        store.preferences.registerOnSharedPreferenceChangeListener(ledgerObserver);
        refreshLedger();
    }

    @Override protected void onResume() {
        super.onResume();
        receipts.resume();
    }

    @Override protected void onPause() {
        receipts.pause();
        super.onPause();
    }

    @Override protected void onStop() {
        store.preferences.unregisterOnSharedPreferenceChangeListener(ledgerObserver);
        super.onStop();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        receipts.result(request, result, data);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchAction(intent);
    }

    private boolean handleLaunchAction(Intent intent) {
        if (intent == null) return false;
        String action = intent.getAction();
        if (ReceiptAlerts.ACTION.equals(action)) {
            String key = intent.getStringExtra(ReceiptAlerts.EXTRA);
            setIntent(new Intent(intent).setAction(null).setData(null));
            shell.post(() -> openReceipt(key));
            return true;
        }
        if (FinaxceWidgets.EXPENSE.equals(action) || FinaxceWidgets.INCOME.equals(action)) {
            setIntent(new Intent(intent).setAction(null));
            shell.post(() -> editTransaction(null, FinaxceWidgets.INCOME.equals(action)));
            return true;
        }
        if (FinaxceWidgets.BUDGET.equals(action)) {
            setIntent(new Intent(intent).setAction(null));
            shell.post(() -> {
                YearMonth current = YearMonth.now();
                if (!current.equals(month)) {
                    month = current;
                    viewports.remove(Page.BUDGETS);
                    if (page == Page.BUDGETS) render(null, 0);
                }
                navigate(Page.BUDGETS);
            });
            return true;
        }
        return false;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("page", page.name());
        state.putString("month", month.toString());
        state.putString("range", range);
        state.putString("search", search);
        state.putInt("transactionType", transactionType);
        if (transactionAccount != null) state.putString("transactionAccount", transactionAccount.name());
        state.putBoolean("showBalance", showBalance);
        viewports.put(page, viewport());
        for (Page tab : Page.values()) {
            Viewport saved = viewports.get(tab);
            if (saved != null) state.putIntArray("viewport." + tab.name(), new int[] {saved.index, saved.offset});
        }
    }

    private static final class Viewport {
        final int index;
        final int offset;

        Viewport(int index, int offset) {
            this.index = index;
            this.offset = offset;
        }
    }

    private Viewport viewport() {
        if (activityList != null) {
            LinearLayoutManager layout = (LinearLayoutManager) activityList.getLayoutManager();
            int index = Math.max(0, layout.findFirstVisibleItemPosition());
            View child = layout.findViewByPosition(index);
            return new Viewport(index, child == null ? 0 : layout.getDecoratedTop(child) - activityList.getPaddingTop());
        }
        return new Viewport(0, pageScroll == null ? 0 : pageScroll.getScrollY());
    }

    private void render() {
        render(viewport(), 0);
    }

    private void render(Viewport saved, int direction) {
        backdrop.apply(appearance);
        updateSystemBars();
        pageHost.removeAllViews();
        pageScroll = null;
        activityList = null;

        if (dock == null) {
            dock = new FinaxceDock(ui, page.ordinal(), index -> navigate(Page.values()[index]), () -> {
                hideKeyboard();
                editTransaction(null);
            });
            FrameLayout spaced = new FrameLayout(ui.context);
            spaced.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(8));
            spaced.addView(dock, new FrameLayout.LayoutParams(MATCH, WRAP));
            dockHost.removeAllViews();
            dockHost.addView(center(spaced), new FrameLayout.LayoutParams(MATCH, WRAP));
        }
        dock.select(page.ordinal());

        LinearLayout destination = ui.column();
        pageHost.addView(destination, new FrameLayout.LayoutParams(MATCH, MATCH));
        if (page != Page.OVERVIEW) destination.addView(center(buildHeader()), new LinearLayout.LayoutParams(MATCH, WRAP));
        if (page == Page.TRANSACTIONS) {
            RecyclerView list = buildTransactions();
            activityList = list;
            FrameLayout centered = center(list, MATCH);
            destination.addView(centered, new LinearLayout.LayoutParams(MATCH, 0, 1));
            if (saved != null) {
                LinearLayoutManager layout = (LinearLayoutManager) list.getLayoutManager();
                int index = Math.min(saved.index, list.getAdapter().getItemCount() - 1);
                layout.scrollToPositionWithOffset(Math.max(0, index), saved.offset);
            }
        } else {
            ScrollView scroll = new ScrollView(ui.context);
            pageScroll = scroll;
            scroll.setClipToPadding(false);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout screen = ui.column();
            screen.setPadding(ui.dp(14), page == Page.OVERVIEW ? 0 : ui.dp(5), ui.dp(14), ui.dp(22));
            switch (page) {
                case OVERVIEW: buildOverview(screen); break;
                case BUDGETS: buildBudgets(screen); break;
                case ACCOUNTS: buildAccounts(screen); break;
                default: break;
            }
            scroll.addView(center(screen), new ScrollView.LayoutParams(MATCH, WRAP));
            destination.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
            if (saved != null && saved.offset > 0) screen.post(() -> scroll.scrollTo(0, saved.offset));
        }
        root.requestFocus();
        if (direction != 0 && ValueAnimator.areAnimatorsEnabled()) {
            destination.setTranslationX(ui.dp(10) * direction);
            Motion.screen(destination);
            destination.animate().translationX(0).setDuration(155).start();
        }
    }

    private FrameLayout center(View content) {
        return center(content, WRAP);
    }

    private FrameLayout center(View content, int height) {
        FrameLayout frame = new FrameLayout(ui.context);
        int width = getResources().getDisplayMetrics().widthPixels > ui.dp(680) ? ui.dp(680) : MATCH;
        frame.addView(content, new FrameLayout.LayoutParams(width, height, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        return frame;
    }

    @SuppressWarnings("deprecation")
    private void prepareEdgeToEdge() {
        if (Build.VERSION.SDK_INT < 35) getWindow().setDecorFitsSystemWindows(false);
    }

    @SuppressWarnings("deprecation")
    private void updateSystemBars() {
        if (Build.VERSION.SDK_INT < 35) {
            int barColor = Build.VERSION.SDK_INT >= 30 ? Color.TRANSPARENT : appearance.background;
            getWindow().setStatusBarColor(barColor);
            getWindow().setNavigationBarColor(barColor);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance(appearance.light ? flags : 0, flags);
        } else {
            View decor = getWindow().getDecorView();
            int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags = decor.getSystemUiVisibility() & ~mask;
            decor.setSystemUiVisibility(flags | (appearance.light ? mask : 0));
        }
    }

    private LinearLayout buildHeader() {
        LinearLayout header = ui.column();
        header.setPadding(ui.dp(18), ui.dp(9), ui.dp(18), ui.dp(11));

        header.addView(brandRow(false), new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView title = ui.text(page.label, 41, appearance.ink, true);
        title.setLetterSpacing(-.064f);
        ui.markHeading(title);

        TextView date = ui.text(today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)),
                14, appearance.muted, false);
        date.setLetterSpacing(.015f);
        if (ThemeGallery.hasArtwork(appearance)) {
            ThemeGallery.Scene scene = page == Page.TRANSACTIONS ? ThemeGallery.Scene.ACTIVITY
                    : page == Page.BUDGETS ? ThemeGallery.Scene.BUDGETS : ThemeGallery.Scene.ACCOUNTS;
            if (appearance == Appearance.MYSTERY) {
                int coverHeight = Math.max(ui.dp(128),
                        Math.round(ui.sp(49) * 1.16f + ui.sp(14) * 1.3f) + ui.dp(32));
                ui.addBelow(header, mysteryMasthead(title, date, scene), MATCH, coverHeight, 6);
                return header;
            }
            header.setClipChildren(false);
            header.setClipToPadding(false);
            FrameLayout masthead = new FrameLayout(ui.context);
            masthead.setClipChildren(false);
            masthead.setMinimumHeight(ui.dp(101));
            View art = pictures.gallery.plate(ui.context, appearance, scene);
            FrameLayout.LayoutParams artSpace = new FrameLayout.LayoutParams(ui.dp(174), ui.dp(101),
                    Gravity.RIGHT | Gravity.BOTTOM);
            artSpace.rightMargin = -ui.dp(18);
            masthead.addView(art, artSpace);

            LinearLayout labels = ui.column();
            labels.setPadding(0, ui.dp(11), 0, ui.dp(9));
            labels.addView(title, new LinearLayout.LayoutParams(MATCH, WRAP));
            ui.addBelow(labels, date, MATCH, WRAP, 5);
            masthead.addView(labels, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
            ui.addBelow(header, masthead, MATCH, WRAP, 3);
        } else {
            ui.addBelow(header, title, MATCH, WRAP, 15);
            ui.addBelow(header, date, MATCH, WRAP, 5);
        }
        return header;
    }

    private View mysteryMasthead(TextView title, TextView date, ThemeGallery.Scene scene) {
        FrameLayout panel = new FrameLayout(ui.context);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        panel.setBackground(ThemeGallery.backdrop(appearance, ui.dp(24)));
        panel.setClipToOutline(true);
        panel.addView(pictures.gallery.plate(ui.context, appearance, scene), new FrameLayout.LayoutParams(MATCH, MATCH));

        title.setTypeface(typography.display);
        title.setTextSize(49);
        title.setMaxLines(1);
        title.setAutoSizeTextTypeUniformWithConfiguration(22, 49, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        title.setLetterSpacing(-.036f);
        title.setTextColor(appearance.heroInk);
        date.setTextColor(appearance.heroMuted);
        LinearLayout labels = ui.column();
        labels.setPadding(ui.dp(15), ui.dp(10), ui.dp(12), ui.dp(13));
        labels.addView(title, new LinearLayout.LayoutParams(MATCH, WRAP));
        ui.addBelow(labels, date, MATCH, WRAP, 3);
        panel.addView(labels, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        return panel;
    }

    private LinearLayout brandRow(boolean hero) {
        LinearLayout brandRow = ui.row();
        int ink = hero ? appearance.heroInk : appearance.ink;
        int control = hero ? Appearance.alpha(appearance.heroBase, 224) : appearance.surface;
        View badge = LaunchScene.mark(ui);
        brandRow.addView(badge, new LinearLayout.LayoutParams(ui.dp(35), ui.dp(35)));
        TextView brand = ui.text("finaxce.", 23, ink, true);
        brand.setTypeface(typography.bold);
        brand.setLetterSpacing(-.065f);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setMaxLines(1);
        brand.setAutoSizeTextTypeUniformWithConfiguration(13, 23, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams brandSpace = new LinearLayout.LayoutParams(0,
                Math.max(ui.dp(34), Math.round(ui.sp(23) * 1.16f)), 1f);
        brandSpace.setMarginStart(ui.dp(8));
        brandRow.addView(brand, brandSpace);
        if (ledger.demo && storageReadable) {
            int demoText = hero ? appearance.heroInk : appearance.muted;
            int demoFill = hero ? control : Color.TRANSPARENT;
            if (getResources().getConfiguration().fontScale > 1.4f) {
                FrameLayout demo = ui.tile("info", demoText, demoFill, 48, 16);
                demo.setBackground(ui.touch(demoFill, 16));
                demo.setContentDescription("Demo data");
                demo.setFocusable(true);
                demo.setOnClickListener(view -> confirmRemoveDemo());
                brandRow.addView(demo, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            } else {
                Button demo = ui.button("Demo data", demoText, demoFill, 48);
                demo.setOnClickListener(view -> confirmRemoveDemo());
                brandRow.addView(demo, new LinearLayout.LayoutParams(WRAP, WRAP));
            }
        }

        FrameLayout palette = ui.tile("palette", ink, control, 48, 16);
        palette.setContentDescription("Change theme. Current theme " + appearance.label);
        palette.setBackground(ui.touch(control, 16));
        palette.setFocusable(true);
        palette.setOnClickListener(view -> {
            hideKeyboard();
            ThemePicker.show(ui, pictures, this::selectTheme);
        });
        Motion.press(palette);
        ui.addSpaced(brandRow, palette, ui.dp(48), ui.dp(48), 4);
        return brandRow;

    }

    private void selectTheme(Appearance selected, int[] previewOrigin) {
        if (selected == appearance) return;
        if (!appearanceSettings.edit().putString("theme", selected.name()).commit()) {
            toast("Could not save the theme.");
            return;
        }
        if (notice != null) {
            shell.removeView(notice);
            notice = null;
        }

        Bitmap snapshot = ValueAnimator.areAnimatorsEnabled() && shell.getWidth() > 0 && shell.getHeight() > 0
                ? ThemeScenes.capture(shell) : null;
        if (themeOverlay != null) themeOverlay.stop();
        ThemeScenes.Reveal reveal = null;
        if (snapshot != null) {
            int[] layerOrigin = new int[2];
            shell.getLocationOnScreen(layerOrigin);
            previewOrigin[0] -= layerOrigin[0];
            previewOrigin[1] -= layerOrigin[1];
            reveal = new ThemeScenes.Reveal(this, snapshot, selected, previewOrigin);
            shell.addView(reveal, new FrameLayout.LayoutParams(MATCH, MATCH));
        }

        Viewport old = viewport();
        appearance = selected;
        ui = new UiKit(appearance.widgetContext(this), appearance, typography);
        dock = null;
        render(old, 0);
        FinaxceWidgets.refresh(this, ledger);
        if (reveal != null) {
            ThemeScenes.Reveal active = reveal;
            themeOverlay = active;
            active.start(() -> {
                shell.removeView(active);
                if (themeOverlay == active) themeOverlay = null;
            });
        }
    }

    private void navigate(Page destination) {
        if (page == destination) return;
        hideKeyboard();
        int direction = Integer.compare(destination.ordinal(), page.ordinal());
        viewports.put(page, viewport());
        page = destination;
        render(viewports.get(destination), direction);
    }

    private int heroHeight() {
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) return 0;
        int usableHeight = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
        if (usableHeight <= 0) {
            android.graphics.Rect screen = new android.graphics.Rect();
            getWindow().getDecorView().getWindowVisibleDisplayFrame(screen);
            usableHeight = screen.height();
            if (usableHeight <= 0) usableHeight = getResources().getDisplayMetrics().heightPixels;
        }
        float portion = appearance == Appearance.MYSTERY ? .65f : .56f;
        return Math.min(ui.dp(520), Math.round(usableHeight * portion));
    }

    private void buildOverview(LinearLayout screen) {
        DashboardCards cards = new DashboardCards(ui, pictures, ledger, month, today, showBalance);
        ui.addBelow(screen, cards.balance(brandRow(true), heroHeight(), visible -> showBalance = visible), MATCH, WRAP, 0);
        ui.addBelow(screen, cards.cashFlow(range, selected -> range = selected), MATCH, WRAP, 15);
        if (ThemeGallery.hasArtwork(appearance)) {
            ui.addBelow(screen, editorial(ThemeGallery.Scene.FEATURE), MATCH,
                    ui.dp(appearance == Appearance.MYSTERY ? 182 : 152), 15);
        }

        LinearLayout recent = ui.card();
        LinearLayout heading = ui.sectionHeader("Recent transactions");
        Button seeAll = ui.button("View all", appearance.action, appearance.surface, 48);
        seeAll.setOnClickListener(view -> showTransactions(null));
        heading.addView(seeAll);
        recent.addView(heading);
        List<Ledger.Entry> entries = ledger.entriesIn(month);
        if (entries.isEmpty()) ui.addBelow(recent, ui.text("No transactions this month.", 15, appearance.muted, false), MATCH, WRAP, 13);
        for (int index = 0; index < Math.min(4, entries.size()); index++) {
            if (index > 0) recent.addView(ui.divider());
            LedgerRows.Row row = new LedgerRows.Row(ui, today, false, this::editTransaction);
            row.bind(entries.get(index));
            recent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        ui.addBelow(screen, recent, MATCH, WRAP, 15);
        ui.addBelow(screen, cards.spending(), MATCH, WRAP, 15);
        if (ThemeGallery.hasArtwork(appearance)) {
            ui.addBelow(screen, editorial(ThemeGallery.Scene.CLOSING), MATCH,
                    ui.dp(appearance == Appearance.MYSTERY ? 164 : 128), 15);
        }
    }

    private FrameLayout editorial(ThemeGallery.Scene scene) {
        FrameLayout image = new FrameLayout(ui.context);
        image.setBackground(ui.block(appearance.heroBase, 24));
        image.setClipToOutline(true);
        image.addView(pictures.gallery.plate(ui.context, appearance, scene),
                new FrameLayout.LayoutParams(MATCH, MATCH));
        if (appearance == Appearance.GRID_LEGENDS) {
            String subject = scene == ThemeGallery.Scene.FEATURE ? "Ferrari 499P · No. 51" : "Marc Márquez · Brno";
            TextView caption = ui.text(subject, 14, appearance.heroInk, true);
            caption.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            caption.setBackground(ui.block(0xe51b1617, 18));
            FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(WRAP, WRAP,
                    Gravity.START | Gravity.BOTTOM);
            position.setMarginStart(ui.dp(12));
            position.bottomMargin = ui.dp(12);
            image.addView(caption, position);
        }
        return image;
    }

    private void addMonthPicker(LinearLayout screen) {
        Button picker = ui.button(month.format(Ledger.MONTH) + "  ▾", appearance.ink, appearance.surface, 48);
        picker.setContentDescription("Reporting month, " + month.format(Ledger.MONTH));
        picker.setOnClickListener(view -> {
            TreeSet<YearMonth> options = new TreeSet<>(Comparator.reverseOrder());
            YearMonth current = YearMonth.from(today);
            for (int offset = 0; offset < 12; offset++) options.add(current.minusMonths(offset));
            for (Ledger.Entry entry : ledger.entries) options.add(YearMonth.from(entry.date));
            for (String key : ledger.limits.keySet()) options.add(YearMonth.parse(key.split("/", 2)[0]));
            Panels.month(ui, options, month, chosen -> {
                if (month.equals(chosen)) return;
                month = chosen;
                render(null, 0);
            });
        });
        screen.addView(picker, new LinearLayout.LayoutParams(WRAP, WRAP));
    }

    private RecyclerView buildTransactions() {
        RecyclerView list = new RecyclerView(ui.context);
        list.setLayoutManager(new LinearLayoutManager(ui.context));
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setPadding(ui.dp(14), ui.dp(5), ui.dp(14), ui.dp(16));

        LedgerRows.ActivityAdapter transactions = new LedgerRows.ActivityAdapter(ui, today, this::editTransaction);
        LinearLayout header = ui.column();
        header.setLayoutParams(new RecyclerView.LayoutParams(MATCH, WRAP));
        EditText input = ui.input("Search transactions", InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setMinimumHeight(ui.dp(50));
        input.setText(search);
        header.addView(input, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView count = ui.text("", 13, appearance.muted, true);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Runnable update = () -> {
            List<Ledger.Entry> entries = matchingTransactions();
            int size = entries.size();
            count.setText(size == 0 ? "No matching transactions." : size + (size == 1 ? " transaction" : " transactions"));
            transactions.submitList(entries);
        };
        List<String> types = Arrays.asList("All types", "Expenses", "Income");
        List<String> accounts = new ArrayList<>();
        accounts.add("All accounts");
        for (Ledger.Account account : Ledger.Account.values()) accounts.add(account.label);
        Button type = Panels.choiceField(ui, "Transaction type", types, types.get(transactionType), value -> {
            transactionType = types.indexOf(value);
            update.run();
        });
        Button account = Panels.choiceField(ui, "Account", accounts, transactionAccount == null
                ? accounts.get(0) : transactionAccount.label, value -> {
            int index = accounts.indexOf(value);
            transactionAccount = index == 0 ? null : Ledger.Account.values()[index - 1];
            update.run();
        });
        LinearLayout filters = ui.row();
        filters.addView(type, ui.weighted(0));
        filters.addView(account, ui.weighted(8));
        ui.addBelow(header, filters, MATCH, WRAP, 9);
        ui.addBelow(header, count, MATCH, WRAP, 17);
        header.setPadding(0, 0, 0, ui.dp(12));

        list.setAdapter(new ConcatAdapter(new LedgerRows.HeaderAdapter(header), transactions));
        update.run();
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                search = value.toString();
                update.run();
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        return list;
    }

    private List<Ledger.Entry> matchingTransactions() {
        String query = search.trim().toLowerCase(Locale.ROOT);
        List<Ledger.Entry> entries = ledger.sorted();
        entries.removeIf(entry -> (transactionType == 1 && entry.category.income)
                || (transactionType == 2 && !entry.category.income)
                || (transactionAccount != null && entry.account != transactionAccount)
                || (!entry.description.toLowerCase(Locale.ROOT).contains(query)
                    && !entry.category.label.toLowerCase(Locale.ROOT).contains(query)
                    && !entry.account.label.toLowerCase(Locale.ROOT).contains(query)));
        return entries;
    }

    private void showTransactions(Ledger.Account account) {
        transactionAccount = account;
        transactionType = 0;
        search = "";
        viewports.remove(Page.TRANSACTIONS);
        navigate(Page.TRANSACTIONS);
    }

    private void buildBudgets(LinearLayout screen) {
        addMonthPicker(screen);
        List<Ledger.Category> categories = Ledger.categories(false);
        Ledger.Budget budget = ledger.monthlyBudget(month);
        long limitTotal = budget.limit;
        long spentTotal = budget.spent;
        long available = limitTotal - spentTotal;

        LinearLayout summary = ui.card();
        String status = limitTotal == 0 ? "Unbudgeted spending" : available >= 0 ? "Remaining" : "Over budget";
        summary.addView(ui.sectionHeader(status));
        int totalColor = limitTotal > 0 && available < 0 ? appearance.danger : appearance.ink;
        TextView total = ui.text(Ledger.money(Math.abs(available)), 42, totalColor, false);
        total.setTypeface(typography.bold);
        total.setLetterSpacing(-.067f);
        total.setMaxLines(1);
        total.setAutoSizeTextTypeUniformWithConfiguration(23, 42, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        ui.addBelow(summary, total, MATCH, Math.max(ui.dp(55), Math.round(ui.sp(45) * 1.17f)), 5);
        ui.addBelow(summary, new BudgetMeter(ui, "Monthly budget", spentTotal, limitTotal), MATCH, ui.dp(51), 9);
        LinearLayout figures = ui.row();
        figures.addView(figure("Spent", spentTotal, appearance.ink), ui.weighted(0));
        figures.addView(figure("Budgeted", limitTotal, appearance.ink), ui.weighted(8));
        ui.addBelow(summary, figures, MATCH, WRAP, 13);
        ui.addBelow(screen, summary, MATCH, WRAP, 14);

        for (Ledger.Category category : categories) {
            long limit = ledger.limit(month, category);
            long spent = ledger.spent(month, category);
            long remaining = limit - spent;
            LinearLayout panel = ui.card();
            LinearLayout heading = ui.row();
            heading.addView(ui.tile(category.icon, appearance.categoryInk(category.color), ui.mutedTile(category.color), 38, 11),
                    new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
            TextView title = ui.text(category.label, 16, appearance.ink, true);
            ui.markHeading(title);
            LinearLayout.LayoutParams titleSpace = new LinearLayout.LayoutParams(0, WRAP, 1f);
            titleSpace.setMarginStart(ui.dp(9));
            heading.addView(title, titleSpace);

            Button edit = ui.button(limit == 0 ? "Set limit" : "Edit", appearance.action, appearance.raised, 48);
            edit.setContentDescription("Edit " + category.label + " budget");
            edit.setOnClickListener(view -> editBudget(category));
            heading.addView(edit);
            panel.addView(heading);

            TextView spentValue = ui.text(Ledger.money(spent), 29, appearance.ink, true);
            spentValue.setLetterSpacing(-.05f);
            ui.addBelow(panel, spentValue, MATCH, WRAP, 10);
            String limitLabel = limit == 0 ? "Spent" : "Spent · " + Ledger.money(limit) + " budget";
            ui.addBelow(panel, ui.text(limitLabel, 13, appearance.muted, false), MATCH, WRAP, 4);
            ui.addBelow(panel, new BudgetMeter(ui, category.label, spent, limit), MATCH, ui.dp(40), 12);
            String detail = limit == 0 ? "No limit set"
                    : Ledger.money(Math.abs(remaining)) + (remaining >= 0 ? " left" : " over budget");
            ui.addBelow(panel, ui.text(detail, 13, limit > 0 && remaining < 0 ? appearance.danger : appearance.muted, true),
                    MATCH, WRAP, 8);
            ui.addBelow(screen, panel, MATCH, WRAP, 11);
        }
        if (appearance == Appearance.MYSTERY) {
            ui.addBelow(screen, editorial(ThemeGallery.Scene.BUDGET_END), MATCH, ui.dp(160), 12);
        }
    }

    private View figure(String label, long cents, int color) {
        LinearLayout layout = ui.column();
        layout.addView(ui.text(label, 12, appearance.muted, false));
        TextView amount = ui.text(Ledger.money(cents), 18, color, true);
        amount.setMaxLines(1);
        amount.setAutoSizeTextTypeUniformWithConfiguration(10, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        ui.addBelow(layout, amount, MATCH, ui.dp(27), 3);
        return layout;
    }

    private void buildAccounts(LinearLayout screen) {
        LinearLayout total = ui.card();
        total.setBackground(ui.block(appearance.raised, 25));
        total.addView(ui.sectionHeader("Combined balance"));
        TextView balance = ui.text(Ledger.money(ledger.balance(today)), 38, appearance.ink, true);
        balance.setLetterSpacing(-.064f);
        ui.addBelow(total, balance, MATCH, WRAP, 6);
        Button receiptButton = ui.button("JazzCash receipts", appearance.action, appearance.surface, 48);
        receiptButton.setOnClickListener(view -> receipts.show());
        ui.addBelow(total, receiptButton, WRAP, WRAP, 11);
        screen.addView(total, new LinearLayout.LayoutParams(MATCH, WRAP));

        for (Ledger.Account account : Ledger.Account.values()) {
            LinearLayout panel = ui.card();
            LinearLayout header = ui.row();
            header.addView(ui.tile(account.icon, appearance.categoryInk(account.color), ui.mutedTile(account.color), 38, 11),
                    new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
            TextView title = ui.text(account.label, 17, appearance.ink, true);
            ui.markHeading(title);
            ui.addSpaced(header, title, WRAP, WRAP, 10);
            panel.addView(header);

            ui.addBelow(panel, ui.text(Ledger.money(ledger.balance(account, today)), 26, appearance.ink, true), MATCH, WRAP, 10);
            Button transactions = ui.button("View transactions", appearance.action, appearance.raised, 44);
            transactions.setOnClickListener(view -> showTransactions(account));
            ui.addBelow(panel, transactions, WRAP, ui.dp(44), 12);
            ui.addBelow(screen, panel, MATCH, WRAP, 12);
        }
        if (appearance == Appearance.MYSTERY) {
            ui.addBelow(screen, editorial(ThemeGallery.Scene.ACCOUNTS_END), MATCH, ui.dp(164), 12);
        }
    }

    private void editTransaction(Ledger.Entry previous) {
        editTransaction(previous, false);
    }

    private void editTransaction(Ledger.Entry previous, boolean startWithIncome) {
        if (transactionEditor != null && transactionEditor.isShowing()) return;
        if (previous != null && previous.id.startsWith(ReceiptInbox.ENTRY_PREFIX)) {
            String key = previous.id.substring(ReceiptInbox.ENTRY_PREFIX.length());
            ReceiptInbox.Item item = receiptItem(key);
            if (item != null && item.status == ReceiptInbox.Status.POSTED) {
                openReceipt(key);
                return;
            }
        }
        trackEditor(TransactionEditor.show(ui, previous, LocalDate.now(), startWithIncome, entry -> {
            if (!save(current -> current.withEntry(entry))) return false;
            render();
            toast(previous == null ? "Transaction added" : "Transaction updated");
            return true;
        }, this::confirmDelete));
    }

    private ReceiptInbox.Item receiptItem(String key) {
        try {
            return new ReceiptInbox(this).find(key);
        } catch (JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
            return null;
        }
    }

    private void openReceipt(String key) {
        if (isDestroyed() || isFinishing() || key == null) return;
        if (transactionEditor != null && transactionEditor.isShowing()) {
            queuedReceipt = key;
            return;
        }
        refreshLedger();
        ReceiptInbox.Item item = receiptItem(key);
        if (item == null || item.status == ReceiptInbox.Status.HANDLED
                || item.status == ReceiptInbox.Status.POSTED && item.entryIn(ledger) == null) {
            toast("This receipt has already been handled.");
            return;
        }
        receipts.closePanel();
        ReceiptAlerts.clear(this, key);
        Ledger.Entry entry = item.entryIn(ledger);
        trackEditor(TransactionEditor.receipt(ui, item, entry, changed -> finishReceipt(key, changed, false),
                (previous, close) -> discardReceipt(key, close, true),
                close -> discardReceipt(key, close, false)));
    }

    private void trackEditor(Panels.Surface editor) {
        transactionEditor = editor;
        editor.setOnDismissListener(dialog -> {
            if (transactionEditor != editor) return;
            transactionEditor = null;
            String waiting = queuedReceipt;
            queuedReceipt = null;
            if (waiting != null) shell.post(() -> openReceipt(waiting));
        });
    }

    private void discardReceipt(String key, Runnable closeEditor, boolean posted) {
        String text = posted ? "The imported transaction will be removed from your ledger."
                : "This receipt will be removed from your review inbox.";
        Panels.confirm(ui, posted ? "Delete transaction?" : "Dismiss receipt?", text,
                posted ? "Delete" : "Dismiss", () -> {
                    if (!finishReceipt(key, null, true)) return false;
                    closeEditor.run();
                    return true;
                });
    }

    private boolean finishReceipt(String key, Ledger.Entry entry, boolean discard) {
        if (!storageReadable) {
            toast("Could not save to this device.");
            return false;
        }
        writingLedger = true;
        try {
            synchronized (LedgerStore.LOCK) {
                ReceiptInbox inbox = new ReceiptInbox(this);
                ledger = discard ? inbox.dismiss(key) : inbox.complete(key, entry);
                ledgerRevision = store.preferences.getString(LedgerStore.KEY, null);
            }
        } catch (IOException | JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
            toast("Could not save this receipt.");
            return false;
        } finally {
            writingLedger = false;
        }
        ReceiptAlerts.clear(this, key);
        receipts.updateItems();
        FinaxceWidgets.refresh(this, ledger);
        render();
        toast(discard ? "Receipt dismissed" : "Receipt details saved");
        return true;
    }

    private void confirmDelete(Ledger.Entry entry, Runnable closeEditor) {
        Panels.confirm(ui, "Delete transaction?", "“" + entry.description + "” will be removed from the ledger.", "Delete", () -> {
            if (!save(current -> current.withoutEntry(entry.id))) return false;
            closeEditor.run();
            render();
            toast("Transaction deleted");
            return true;
        });
    }

    private void editBudget(Ledger.Category category) {
        YearMonth selected = month;
        LinearLayout layout = ui.column();
        layout.addView(ui.text(selected.format(Ledger.MONTH), 14, appearance.muted, false));
        EditText amount = ui.input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        long limit = ledger.limit(selected, category);
        if (limit != 0) amount.setText(BigDecimal.valueOf(limit, 2).toPlainString());
        ui.addBelow(layout, ui.labeled("Monthly limit (PKR)", amount), MATCH, WRAP, 12);
        Panels.Surface dialog = new Panels.Surface(ui, category.label + " budget", layout, true);
        dialog.action("Cancel", false, false, dialog::dismiss);
        dialog.action("Save", true, false, () -> {
            Long cents = ui.readAmount(amount, true);
            if (cents != null && save(current -> current.withLimit(selected, category, cents))) {
                dialog.dismiss();
                render();
                toast("Budget updated");
            }
        });
        dialog.show();
    }

    private void confirmRemoveDemo() {
        Panels.confirm(ui, "Remove demo data?",
                "Sample balances and transactions will be removed. Transactions and budget limits you added will stay.",
                "Remove demo data", () -> {
                    if (!save(Ledger::withoutDemo)) return false;
                    render();
                    toast("Demo data removed");
                    return true;
                });
    }

    private boolean save(UnaryOperator<Ledger> change) {
        if (!storageReadable) {
            toast("Could not save to this device.");
            return false;
        }
        writingLedger = true;
        try {
            synchronized (LedgerStore.LOCK) {
                ledger = store.update(LocalDate.now(), change);
                ledgerRevision = store.preferences.getString(LedgerStore.KEY, null);
            }
        } catch (IOException | JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
            toast("Could not save to this device.");
            return false;
        } finally {
            writingLedger = false;
        }
        FinaxceWidgets.refresh(this, ledger);
        return true;
    }

    private void refreshLedger() {
        if (!storageReadable) return;
        try {
            synchronized (LedgerStore.LOCK) {
                String revision = store.preferences.getString(LedgerStore.KEY, null);
                if (Objects.equals(revision, ledgerRevision)) return;
                ledger = store.load(LocalDate.now());
                ledgerRevision = revision;
            }
            render();
            receipts.updateItems();
        } catch (JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
            storageReadable = false;
            toast("Finaxce could not read saved data.");
        }
    }

    private void hideKeyboard() {
        View focused = getCurrentFocus();
        if (focused != null) getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(focused.getWindowToken(), 0);
    }

    private void toast(String message) {
        if (shell == null) {
            startupNotice = message;
            return;
        }
        if (notice != null) shell.removeView(notice);
        TextView next = ui.text(message, 14, appearance.ink, true);
        next.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        next.setBackground(ui.block(appearance.surface, 19));
        next.setElevation(ui.dp(4));
        next.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        position.bottomMargin = root.getPaddingBottom() + ui.dp(88);
        position.leftMargin = ui.dp(16);
        position.rightMargin = ui.dp(16);
        shell.addView(next, position);
        notice = next;
        Motion.screen(next);
        next.announceForAccessibility(message);
        next.postDelayed(() -> {
            shell.removeView(next);
            if (notice == next) notice = null;
        }, 3200);
    }
}
