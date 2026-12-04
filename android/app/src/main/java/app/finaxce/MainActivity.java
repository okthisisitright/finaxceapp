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

import androidx.core.view.OneShotPreDrawListener;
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

    private LocalDate today = LocalDate.now();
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
            ledger = Ledger.empty();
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
            transactionAccount = account == null ? null : ledger.account(account);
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
        LocalDate current = LocalDate.now();
        if (!current.equals(today)) {
            if (month.equals(YearMonth.from(today))) month = YearMonth.from(current);
            today = current;
            render();
        }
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
        if (request == LedgerBackup.IMPORT || request == LedgerBackup.EXPORT) {
            if (result == RESULT_OK && data != null && data.getData() != null) {
                LedgerBackup.run(this, request, data.getData(), message -> {
                    if (!isDestroyed()) {
                        if (request == LedgerBackup.IMPORT) {
                            refreshLedger();
                            receipts.changeMonitoring();
                        }
                        toast(message);
                    }
                });
            }
            return;
        }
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
        if (transactionAccount != null) state.putString("transactionAccount", transactionAccount.id);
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
        ui.currency = ledger.currency;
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
        if (page == Page.TRANSACTIONS || page == Page.BUDGETS) destination.addView(center(buildHeader()), new LinearLayout.LayoutParams(MATCH, WRAP));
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
                case ACCOUNTS:
                    screen.addView(buildHeader(), new LinearLayout.LayoutParams(MATCH, WRAP));
                    buildAccounts(screen);
                    break;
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
        int horizontal = ui.dp(page == Page.ACCOUNTS ? 4 : 18);
        header.setPadding(horizontal, ui.dp(9), horizontal, ui.dp(11));

        header.addView(brandRow(false), new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView title = ui.text(page.label, 41, appearance.ink, true);
        title.setLetterSpacing(-.064f);
        ui.markHeading(title);

        TextView date = ui.text(today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)),
                14, appearance.muted, false);
        date.setLetterSpacing(.015f);
        ui.addBelow(header, title, MATCH, WRAP, 15);
        ui.addBelow(header, date, MATCH, WRAP, 5);
        return header;
    }

    private LinearLayout brandRow(boolean hero) {
        LinearLayout brandRow = ui.row();
        int ink = hero ? appearance.heroInk : appearance.ink;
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
        return brandRow;

    }

    private void selectTheme(Appearance selected, int[] origin, Panels.Surface settings, Panels.Surface picker) {
        if (themeOverlay != null) return;
        if (selected == appearance) {
            picker.dismiss();
            return;
        }
        if (!appearanceSettings.edit().putString("theme", selected.name()).commit()) {
            android.widget.Toast.makeText(this, "Could not save the theme.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }

        ThemeScenes.Reveal reveal = null;
        if (ValueAnimator.areAnimatorsEnabled() && shell.getWidth() > 0 && shell.getHeight() > 0) {
            Bitmap outgoing = ThemeScenes.capture(shell, settings.getWindow(), picker.getWindow());
            int[] location = new int[2];
            shell.getLocationOnScreen(location);
            origin[0] -= location[0];
            origin[1] -= location[1];
            reveal = new ThemeScenes.Reveal(this, outgoing, selected, origin);
            themeOverlay = reveal;
            shell.addView(reveal, new FrameLayout.LayoutParams(MATCH, MATCH));
        }

        if (notice != null) {
            shell.removeView(notice);
            notice = null;
        }
        viewports.remove(Page.OVERVIEW);
        page = Page.OVERVIEW;
        appearance = selected;
        ui = new UiKit(appearance.widgetContext(this), appearance, typography);
        dock = null;
        render(null, 0);
        FinaxceWidgets.refresh(this, ledger);

        if (reveal == null) {
            picker.dismissNow();
            settings.dismissNow();
            return;
        }
        ThemeScenes.Reveal active = reveal;
        OneShotPreDrawListener.add(active, () -> active.postOnAnimation(() -> {
            if (isDestroyed()) return;
            picker.dismissNow();
            settings.dismissNow();
            active.start(() -> {
                shell.removeView(active);
                themeOverlay = null;
            });
        }));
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
        return Math.min(ui.dp(520), Math.round(usableHeight * .56f));
    }

    private void buildOverview(LinearLayout screen) {
        DashboardCards cards = new DashboardCards(ui, pictures, ledger, month, today, showBalance);
        ui.addBelow(screen, cards.balance(brandRow(true), heroHeight(), visible -> showBalance = visible), MATCH, WRAP, 0);
        ui.addBelow(screen, cards.cashFlow(range, selected -> range = selected), MATCH, WRAP, 15);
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
        Button settings = ui.button("Settings", appearance.action, appearance.surface, 48);
        settings.setBackground(ui.touch(appearance.surface, 42));
        settings.setOnClickListener(view -> showSettings());
        ui.addBelow(screen, settings, MATCH, WRAP, 17);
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
        List<String> types = Arrays.asList("All types", "Expenses", "Income", "Transfers");
        Ledger.Account allAccounts = Ledger.Account.custom("", "All accounts", Ledger.AccountKind.CASH);
        List<Ledger.Account> accounts = new ArrayList<>();
        accounts.add(allAccounts);
        accounts.addAll(ledger.accounts);
        Button type = Panels.choiceField(ui, "Transaction type", types, types.get(transactionType), value -> {
            transactionType = types.indexOf(value);
            update.run();
        });
        Button account = Panels.choiceField(ui, "Account", accounts, transactionAccount == null
                ? allAccounts : ledger.account(transactionAccount.id), value -> {
            transactionAccount = value == allAccounts ? null : value;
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
        entries.removeIf(entry -> (transactionType == 1 && (entry.isTransfer() || entry.category.income))
                || (transactionType == 2 && (entry.isTransfer() || !entry.category.income))
                || (transactionType == 3 && !entry.isTransfer())
                || (transactionAccount != null && !entry.inAccount(transactionAccount))
                || (!entry.description.toLowerCase(Locale.ROOT).contains(query)
                    && !(entry.isTransfer() ? "transfer" : entry.category.label.toLowerCase(Locale.ROOT)).contains(query)
                    && !entry.account.label.toLowerCase(Locale.ROOT).contains(query)
                    && (entry.destination == null || !entry.destination.label.toLowerCase(Locale.ROOT).contains(query))));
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
        List<Ledger.Category> categories = ledger.categories(false);
        categories.removeIf(category -> ledger.limit(month, category) <= 0);
        categories.sort(Comparator.comparingDouble((Ledger.Category category) ->
                (double) ledger.spent(month, category) / ledger.limit(month, category)).reversed());
        Ledger.Budget budget = ledger.monthlyBudget(month);
        long limitTotal = budget.limit;
        long spentTotal = budget.spent;
        long available = limitTotal - spentTotal;

        LinearLayout summary = ui.card();
        String status = limitTotal == 0 ? "No budgets yet" : available >= 0 ? "Remaining" : "Over budget";
        summary.addView(ui.sectionHeader(status));
        int totalColor = limitTotal > 0 && available < 0 ? appearance.danger : appearance.ink;
        TextView total = ui.text(ui.money(Math.abs(available)), 42, totalColor, false);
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
        if (limitTotal == 0) {
            ui.addBelow(summary, ui.text("Create a monthly limit to track spending in a category.",
                    14, appearance.muted, false), MATCH, WRAP, 10);
        }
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

            Button edit = ui.button("Edit", appearance.action, appearance.raised, 48);
            edit.setContentDescription("Edit " + category.label + " budget");
            edit.setOnClickListener(view -> editBudget(category));
            heading.addView(edit);
            panel.addView(heading);

            TextView spentValue = ui.text(ui.money(spent), 29, appearance.ink, true);
            spentValue.setLetterSpacing(-.05f);
            ui.addBelow(panel, spentValue, MATCH, WRAP, 10);
            long percentUsed = Math.round(100d * spent / limit);
            String limitLabel = "of " + ui.money(limit) + " budget · " + percentUsed + "% used";
            ui.addBelow(panel, ui.text(limitLabel, 13, appearance.muted, false), MATCH, WRAP, 4);
            ui.addBelow(panel, new BudgetMeter(ui, category.label, spent, limit), MATCH, ui.dp(40), 12);
            String detail = ui.money(Math.abs(remaining)) + (remaining >= 0 ? " left" : " over budget");
            ui.addBelow(panel, ui.text(detail, 13, remaining < 0 ? appearance.danger : appearance.muted, true),
                    MATCH, WRAP, 8);
            ui.addBelow(screen, panel, MATCH, WRAP, 11);
        }
        Button add = ui.button("New budget", appearance.onAccent, appearance.accent, 48);
        add.setOnClickListener(view -> newBudget());
        ui.addBelow(screen, add, MATCH, WRAP, 14);
    }

    private View figure(String label, long cents, int color) {
        LinearLayout layout = ui.column();
        layout.addView(ui.text(label, 12, appearance.muted, false));
        TextView amount = ui.text(ui.money(cents), 18, color, true);
        amount.setMaxLines(1);
        amount.setAutoSizeTextTypeUniformWithConfiguration(10, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        ui.addBelow(layout, amount, MATCH, ui.dp(27), 3);
        return layout;
    }

    private void buildAccounts(LinearLayout screen) {
        LinearLayout total = ui.card();
        total.setBackground(ui.block(appearance.raised, 25));
        total.addView(ui.sectionHeader("Net balance"));
        TextView balance = ui.text(ui.money(ledger.balance(today)), 38, appearance.ink, true);
        balance.setLetterSpacing(-.064f);
        ui.addBelow(total, balance, MATCH, WRAP, 6);
        ui.addBelow(total, ui.text("Includes bank, cash, receivables and payables.", 13, appearance.muted, false),
                MATCH, WRAP, 6);
        screen.addView(total, new LinearLayout.LayoutParams(MATCH, WRAP));

        for (Ledger.Account account : ledger.accounts) {
            LinearLayout panel = ui.card();
            LinearLayout header = ui.row();
            header.addView(ui.tile(account.icon, appearance.categoryInk(account.color), ui.mutedTile(account.color), 38, 11),
                    new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
            TextView title = ui.text(account.label, 17, appearance.ink, true);
            ui.markHeading(title);
            ui.addSpaced(header, title, WRAP, WRAP, 10);
            panel.addView(header);

            ui.addBelow(panel, ui.text(ui.money(ledger.balance(account, today)), 26, appearance.ink, true), MATCH, WRAP, 10);
            Button transactions = ui.button("View transactions", appearance.action, appearance.raised, 44);
            transactions.setOnClickListener(view -> showTransactions(account));
            ui.addBelow(panel, transactions, MATCH, WRAP, 10);
            if (account.kind != Ledger.AccountKind.CASH) {
                boolean receivable = account.kind == Ledger.AccountKind.RECEIVABLE;
                Button record = ui.button(receivable ? "Record receivable" : "Record payable",
                        appearance.action, appearance.raised, 48);
                record.setOnClickListener(view -> editTransaction(null, receivable, account));
                ui.addBelow(panel, record, MATCH, WRAP, 6);
                Button settle = ui.button(receivable ? "Collect payment" : "Pay balance",
                        appearance.action, appearance.raised, 48);
                settle.setOnClickListener(view -> transfer(null, receivable ? account : null, receivable ? null : account));
                ui.addBelow(panel, settle, MATCH, WRAP, 6);
            }
            ui.addBelow(screen, panel, MATCH, WRAP, 12);
        }
        Button transfer = ui.button("Transfer between accounts", appearance.action, appearance.surface, 48);
        transfer.setOnClickListener(view -> transfer(null, null, null));
        ui.addBelow(screen, transfer, MATCH, WRAP, 10);
        Button add = ui.button("Add account", appearance.onAccent, appearance.accent, 48);
        add.setOnClickListener(view -> addAccount());
        ui.addBelow(screen, add, MATCH, WRAP, 8);
    }

    private void showSettings() {
        hideKeyboard();
        LinearLayout content = ui.column();
        Panels.Surface sheet = new Panels.Surface(ui, "Settings", content, true);

        content.addView(ui.sectionHeader("Appearance"));
        Button theme = ui.button("Theme · " + appearance.label, appearance.ink, appearance.raised, 48);
        theme.setOnClickListener(view -> ThemePicker.show(ui, pictures,
                (selected, origin, picker) -> selectTheme(selected, origin, sheet, picker)));
        ui.addBelow(content, theme, MATCH, WRAP, 8);

        ui.addBelow(content, ui.sectionHeader("Ledger"), MATCH, WRAP, 16);
        Button currency = Panels.choiceField(ui, "Currency", Arrays.asList(Ledger.Currency.values()), ledger.currency, selected -> {
            if (selected != ledger.currency && save(current -> current.withCurrency(selected))) {
                receipts.changeMonitoring();
                render();
            }
            sheet.dismissNow();
            showSettings();
        });
        currency.setEnabled(!ledger.hasAmounts() && storageReadable);
        ui.addBelow(content, ui.labeled("Currency", currency), MATCH, WRAP, 7);
        String currencyHelp = ledger.hasAmounts() ? "Currency is locked because this ledger has saved amounts."
                : "Choose the currency you’ll record amounts in.";
        ui.addBelow(content, ui.text(currencyHelp, 13, appearance.muted, false), MATCH, WRAP, 5);

        ui.addBelow(content, ui.sectionHeader("Receipts"), MATCH, WRAP, 16);
        Button receiptSettings = ui.button("JazzCash receipts", appearance.ink, appearance.raised, 48);
        receiptSettings.setOnClickListener(view -> receipts.show());
        ui.addBelow(content, receiptSettings, MATCH, WRAP, 7);

        ui.addBelow(content, ui.sectionHeader("Local backup"), MATCH, WRAP, 16);
        ui.addBelow(content, ui.text("Save a file you can restore into an empty Finaxce ledger.",
                13, appearance.muted, false), MATCH, WRAP, 5);
        Button export = ui.button("Export backup", appearance.action, appearance.raised, 48);
        export.setEnabled(storageReadable);
        export.setOnClickListener(view -> {
            sheet.dismissNow();
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, "Finaxce-backup-" + LocalDate.now() + ".json");
            startActivityForResult(intent, LedgerBackup.EXPORT);
        });
        ui.addBelow(content, export, MATCH, WRAP, 7);
        Button restore = ui.button("Restore backup", appearance.action, appearance.raised, 48);
        restore.setEnabled(storageReadable && ledger.entries.isEmpty() && ledger.limits.isEmpty()
                && ledger.accounts.size() == Ledger.Account.DEFAULTS.size()
                && ledger.categories.size() == Ledger.Category.DEFAULTS.size());
        restore.setOnClickListener(view -> {
            sheet.dismissNow();
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json");
            startActivityForResult(intent, LedgerBackup.IMPORT);
        });
        ui.addBelow(content, restore, MATCH, WRAP, 6);
        sheet.show();
    }

    private void addAccount() {
        LinearLayout form = ui.column();
        EditText name = ui.input("e.g. JazzCash", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        form.addView(ui.labeled("Account name", name));
        Ledger.AccountKind[] kind = {Ledger.AccountKind.CASH};
        Button type = Panels.choiceField(ui, "Account type", Arrays.asList(Ledger.AccountKind.values()), kind[0],
                selected -> kind[0] = selected);
        ui.addBelow(form, ui.labeled("Account type", type), MATCH, WRAP, 11);
        Panels.Surface sheet = new Panels.Surface(ui, "Add account", form, true);
        sheet.action("Cancel", false, false, sheet::dismiss);
        sheet.action("Create", true, false, () -> {
            String label = name.getText().toString().trim();
            if (label.isEmpty()) {
                ui.error(name, "Enter an account name");
                return;
            }
            if (save(current -> current.withAccount(label, kind[0]))) {
                sheet.dismiss();
                render();
            }
        });
        sheet.show();
    }

    private void newBudget() {
        YearMonth selected = month;
        LinearLayout form = ui.column();
        form.addView(ui.text(selected.format(Ledger.MONTH), 14, appearance.muted, false));
        List<Ledger.Category> options = ledger.categories(false);
        options.removeIf(category -> ledger.limit(selected, category) > 0);
        Ledger.Category custom = Ledger.Category.custom("", "New category…");
        options.add(custom);
        Ledger.Category[] choice = {options.get(0)};
        EditText name = ui.input("e.g. Health", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        LinearLayout categoryName = ui.labeled("Category name", name);
        categoryName.setVisibility(choice[0] == custom ? View.VISIBLE : View.GONE);
        Button category = Panels.choiceField(ui, "Budget category", options, choice[0], value -> {
            choice[0] = value;
            categoryName.setVisibility(choice[0] == custom ? View.VISIBLE : View.GONE);
        });
        ui.addBelow(form, ui.labeled("Category", category), MATCH, WRAP, 9);
        ui.addBelow(form, categoryName, MATCH, WRAP, 9);
        EditText amount = ui.input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        ui.addBelow(form, ui.labeled("Monthly limit (" + ui.currency.name() + ")", amount), MATCH, WRAP, 11);
        Panels.Surface sheet = new Panels.Surface(ui, "New budget", form, true);
        sheet.action("Cancel", false, false, sheet::dismiss);
        sheet.action("Create", true, false, () -> {
            Long cents = ui.readAmount(amount, false);
            if (cents == null) return;
            String categoryLabel = choice[0] == custom ? name.getText().toString().trim() : choice[0].label;
            if (categoryLabel.isEmpty()) {
                ui.error(name, "Enter a category name");
                return;
            }
            if (save(current -> {
                if (choice[0] == custom) return current.withBudgetCategory(selected, categoryLabel, cents);
                for (Ledger.Category option : current.categories(false)) {
                    if (option.id.equals(choice[0].id) && current.limit(selected, option) == 0) {
                        return current.withLimit(selected, option, cents);
                    }
                }
                throw new Ledger.Invalid("This category already has a budget for the month.");
            })) {
                sheet.dismiss();
                render();
            }
        });
        sheet.show();
    }

    private void transfer(Ledger.Entry previous, Ledger.Account from, Ledger.Account to) {
        if (transactionEditor != null && transactionEditor.isShowing()) return;
        trackEditor(TransferEditor.show(ui, ledger, previous, from, to, entry -> {
            if (!save(current -> current.withEntry(entry))) return false;
            render();
            toast(previous == null ? "Transfer recorded" : "Transfer updated");
            return true;
        }, this::confirmDelete));
    }

    private void editTransaction(Ledger.Entry previous) {
        editTransaction(previous, false);
    }

    private void editTransaction(Ledger.Entry previous, boolean startWithIncome) {
        editTransaction(previous, startWithIncome, null);
    }

    private void editTransaction(Ledger.Entry previous, boolean startWithIncome, Ledger.Account preset) {
        if (previous != null && previous.isTransfer()) {
            transfer(previous, previous.account, previous.destination);
            return;
        }
        if (transactionEditor != null && transactionEditor.isShowing()) return;
        if (previous != null && previous.id.startsWith(ReceiptInbox.ENTRY_PREFIX)) {
            String key = previous.id.substring(ReceiptInbox.ENTRY_PREFIX.length());
            ReceiptInbox.Item item = receiptItem(key);
            if (item != null && item.status == ReceiptInbox.Status.POSTED) {
                openReceipt(key);
                return;
            }
        }
        trackEditor(TransactionEditor.show(ui, ledger, previous, LocalDate.now(), startWithIncome, preset, entry -> {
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
        if (ledger.currency != Ledger.Currency.PKR) {
            toast("Set the ledger currency to PKR to open JazzCash receipts.");
            return;
        }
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
        trackEditor(TransactionEditor.receipt(ui, ledger, item, entry, changed -> finishReceipt(key, changed, false),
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
        ui.addBelow(layout, ui.labeled("Monthly limit (" + ui.currency.name() + ")", amount), MATCH, WRAP, 12);
        ui.addBelow(layout, ui.text("Set the limit to zero to remove it for this month.",
                13, appearance.muted, false), MATCH, WRAP, 6);
        Panels.Surface dialog = new Panels.Surface(ui, category.label + " budget", layout, true);
        dialog.action("Remove", false, true, () -> {
            if (save(current -> current.withLimit(selected, category, 0))) {
                dialog.dismiss();
                render();
                toast("Budget removed for " + selected.format(Ledger.MONTH));
            }
        });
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
        } catch (Ledger.Invalid exception) {
            toast(exception.getMessage());
            return false;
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
