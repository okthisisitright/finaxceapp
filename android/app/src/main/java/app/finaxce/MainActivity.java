package app.finaxce;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

public final class MainActivity extends Activity {
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private enum Page {
        OVERVIEW("Overview", "home"), TRANSACTIONS("Transactions", "transactions"),
        BUDGETS("Budgets", "pie"), ACCOUNTS("Accounts", "wallet");

        final String label;
        final String icon;

        Page(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private final LocalDate today = LocalDate.now();
    private Ledger ledger;
    private LedgerStore store;
    private final HeroArt.Pictures pictures = new HeroArt.Pictures();
    private SharedPreferences appearanceSettings;
    private Appearance appearance;
    private Typography typography;
    private UiKit ui;
    private FrameLayout shell;
    private ImageView themeOverlay;
    private LinearLayout root;
    private ScrollView pageScroll;
    private Page page = Page.OVERVIEW;
    private YearMonth month = YearMonth.from(today);
    private String range = "1M";
    private String search = "";
    private int transactionType = 0;
    private Ledger.Account transactionAccount;
    private boolean showBalance = true;
    private boolean storageReadable = true;
    private int transactionLimit = 40;

    @Override protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        store = new LedgerStore(this);
        try {
            ledger = store.load(today);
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
            showBalance = savedState.getBoolean("showBalance", true);
        }

        appearanceSettings = getSharedPreferences("appearance", MODE_PRIVATE);
        appearance = Appearance.fromPreference(appearanceSettings.getString("theme", null));
        typography = new Typography(this);
        ui = new UiKit(appearance.widgetContext(this), appearance, typography);

        shell = new FrameLayout(this);
        root = ui.column();
        root.setBackgroundColor(appearance.background);
        root.setFocusableInTouchMode(true);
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
        render();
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
    }

    private void render() {
        render(0, false);
    }

    private void render(int scrollY, boolean transition) {
        root.setBackgroundColor(appearance.background);
        updateSystemBars();
        root.removeAllViews();
        root.addView(center(buildHeader()), new LinearLayout.LayoutParams(MATCH, WRAP));

        pageScroll = new ScrollView(ui.context);
        pageScroll.setFillViewport(false);
        pageScroll.setClipToPadding(false);
        pageScroll.setVerticalScrollBarEnabled(false);
        LinearLayout screen = ui.column();
        screen.setPadding(ui.dp(18), ui.dp(5), ui.dp(18), ui.dp(22));

        switch (page) {
            case OVERVIEW: buildOverview(screen); break;
            case TRANSACTIONS: buildTransactions(screen); break;
            case BUDGETS: buildBudgets(screen); break;
            case ACCOUNTS: buildAccounts(screen); break;
        }

        pageScroll.addView(center(screen), new ScrollView.LayoutParams(MATCH, WRAP));
        root.addView(pageScroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        root.addView(center(buildNavigation()), new LinearLayout.LayoutParams(MATCH, WRAP));
        root.requestFocus();
        ScrollView activeScroll = pageScroll;
        if (scrollY > 0) screen.post(() -> activeScroll.scrollTo(0, scrollY));
        if (transition) Motion.screen(screen);
    }

    private FrameLayout center(View content) {
        FrameLayout frame = new FrameLayout(ui.context);
        int width = getResources().getDisplayMetrics().widthPixels > ui.dp(680) ? ui.dp(680) : MATCH;
        frame.addView(content, new FrameLayout.LayoutParams(width, WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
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

        LinearLayout brandRow = ui.row();
        FrameLayout badge = ui.tile("brand", appearance.onAccent, appearance.accent, 31, 11);
        brandRow.addView(badge, new LinearLayout.LayoutParams(ui.dp(31), ui.dp(31)));
        TextView brand = ui.text("finaxce.", 23, appearance.ink, true);
        brand.setTypeface(typography.bold);
        brand.setLetterSpacing(-.065f);
        ui.addSpaced(brandRow, brand, WRAP, WRAP, 8);
        brandRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (ledger.demo && storageReadable) {
            Button demo = ui.button("Demo data", appearance.muted, Color.TRANSPARENT, Color.TRANSPARENT, 48);
            demo.setOnClickListener(view -> confirmRemoveDemo());
            brandRow.addView(demo, new LinearLayout.LayoutParams(WRAP, ui.dp(48)));
        }

        FrameLayout palette = ui.tile("palette", appearance.ink, appearance.surface, 48, 16);
        palette.setContentDescription("Change theme. Current theme " + appearance.label);
        palette.setBackground(ui.touch(appearance.surface, appearance.line, 16));
        palette.setFocusable(true);
        palette.setOnClickListener(view -> {
            hideKeyboard();
            ThemePicker.show(ui, pictures, this::selectTheme);
        });
        Motion.press(palette);
        ui.addSpaced(brandRow, palette, ui.dp(48), ui.dp(48), 4);
        header.addView(brandRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView title = ui.text(page.label, 41, appearance.ink, true);
        title.setLetterSpacing(-.064f);
        ui.markHeading(title);
        ui.addBelow(header, title, MATCH, WRAP, 15);

        TextView date = ui.text(today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)),
                14, appearance.muted, false);
        date.setLetterSpacing(.015f);
        ui.addBelow(header, date, MATCH, WRAP, 5);
        return header;
    }

    private void selectTheme(Appearance selected) {
        if (selected == appearance) return;
        if (!appearanceSettings.edit().putString("theme", selected.name()).commit()) {
            toast("Could not save the theme.");
            return;
        }

        if (themeOverlay != null) {
            themeOverlay.animate().cancel();
            shell.removeView(themeOverlay);
            themeOverlay = null;
        }
        if (ValueAnimator.areAnimatorsEnabled() && root.getWidth() > 0 && root.getHeight() > 0) {
            Bitmap snapshot = Bitmap.createBitmap(Math.max(1, root.getWidth() / 2), Math.max(1, root.getHeight() / 2),
                    Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(snapshot);
            canvas.scale(.5f, .5f);
            root.draw(canvas);
            themeOverlay = new ImageView(this);
            themeOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            themeOverlay.setScaleType(ImageView.ScaleType.FIT_XY);
            themeOverlay.setImageBitmap(snapshot);
            shell.addView(themeOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        }

        int scrollY = pageScroll.getScrollY();
        appearance = selected;
        ui = new UiKit(appearance.widgetContext(this), appearance, typography);
        render(scrollY, false);
        if (themeOverlay != null) {
            ImageView overlay = themeOverlay;
            Motion.revealTheme(overlay, () -> {
                shell.removeView(overlay);
                if (themeOverlay == overlay) themeOverlay = null;
            });
        }
    }

    private View buildNavigation() {
        LinearLayout nav = ui.row();
        nav.setPadding(ui.dp(5), ui.dp(6), ui.dp(5), ui.dp(6));
        nav.setBackground(ui.block(appearance.surface, appearance.line, 26));
        nav.addView(tab(Page.OVERVIEW, "Overview"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        nav.addView(tab(Page.TRANSACTIONS, "Activity"), new LinearLayout.LayoutParams(0, WRAP, 1f));

        FrameLayout add = new FrameLayout(ui.context);
        add.addView(new Art.Icon(this, "add", appearance.onAccent),
                new FrameLayout.LayoutParams(ui.dp(33), ui.dp(33), Gravity.CENTER));
        add.setBackground(ui.touch(appearance.accent, appearance.accent, 20));
        add.setElevation(ui.dp(4));
        add.setContentDescription("Add transaction");
        add.setFocusable(true);
        add.setOnClickListener(view -> {
            hideKeyboard();
            editTransaction(null);
        });
        Motion.press(add);
        LinearLayout.LayoutParams plusSpace = new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56));
        plusSpace.setMarginStart(ui.dp(4));
        plusSpace.setMarginEnd(ui.dp(4));
        nav.addView(add, plusSpace);

        nav.addView(tab(Page.BUDGETS, "Budgets"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        nav.addView(tab(Page.ACCOUNTS, "Accounts"), new LinearLayout.LayoutParams(0, WRAP, 1f));

        FrameLayout dock = new FrameLayout(ui.context);
        dock.setPadding(ui.dp(12), ui.dp(5), ui.dp(12), ui.dp(8));
        dock.addView(nav, new FrameLayout.LayoutParams(MATCH, WRAP));
        return dock;
    }

    private View tab(Page destination, String label) {
        boolean selected = destination == page;
        int color = selected ? appearance.action : appearance.muted;
        int fill = selected ? appearance.raised : Color.TRANSPARENT;
        LinearLayout control = ui.column();
        control.setGravity(Gravity.CENTER);
        control.setMinimumHeight(ui.dp(54));
        control.setPadding(ui.dp(1), ui.dp(6), ui.dp(1), ui.dp(5));
        control.setBackground(ui.touch(fill, fill, 16));
        control.addView(new Art.Icon(this, destination.icon, color), new LinearLayout.LayoutParams(ui.dp(21), ui.dp(21)));
        TextView title = ui.text(label, 10.5f, color, selected);
        title.setGravity(Gravity.CENTER);
        ui.addBelow(control, title, MATCH, WRAP, 4);
        control.setContentDescription(destination.label);
        control.setSelected(selected);
        control.setFocusable(true);
        control.setOnClickListener(view -> navigate(destination));
        Motion.press(control);
        return control;
    }

    private void navigate(Page destination) {
        if (page == destination) return;
        hideKeyboard();
        page = destination;
        render(0, true);
    }

    private void buildOverview(LinearLayout screen) {
        addMonthPicker(screen);
        DashboardCards cards = new DashboardCards(ui, pictures, ledger, month, today, showBalance);
        ui.addBelow(screen, cards.balance(() -> {
            showBalance = !showBalance;
            render(pageScroll.getScrollY(), false);
        }), MATCH, WRAP, 12);
        ui.addBelow(screen, cards.cashFlow(range, selected -> range = selected), MATCH, WRAP, 15);

        LinearLayout recent = ui.card();
        LinearLayout heading = ui.sectionHeader("Recent transactions");
        Button seeAll = ui.button("View all", appearance.action, appearance.surface, appearance.surface, 42);
        seeAll.setOnClickListener(view -> showTransactions(null));
        heading.addView(seeAll);
        recent.addView(heading);
        List<Ledger.Entry> entries = ledger.entriesIn(month);
        if (entries.isEmpty()) ui.addBelow(recent, ui.text("No transactions this month.", 15, appearance.muted, false), MATCH, WRAP, 13);
        for (int index = 0; index < Math.min(4, entries.size()); index++) {
            if (index > 0) recent.addView(ui.divider());
            recent.addView(transactionRow(entries.get(index)));
        }
        ui.addBelow(screen, recent, MATCH, WRAP, 15);
        ui.addBelow(screen, cards.spending(), MATCH, WRAP, 15);
    }

    private void addMonthPicker(LinearLayout screen) {
        Button picker = ui.button(month.format(Ledger.MONTH) + "  ▾", appearance.ink, appearance.surface, appearance.line, 48);
        picker.setContentDescription("Reporting month, " + month.format(Ledger.MONTH));
        picker.setOnClickListener(view -> {
            TreeSet<YearMonth> options = new TreeSet<>(Comparator.reverseOrder());
            YearMonth current = YearMonth.from(today);
            for (int offset = 0; offset < 12; offset++) options.add(current.minusMonths(offset));
            for (Ledger.Entry entry : ledger.entries) options.add(YearMonth.from(entry.date));
            for (String key : ledger.limits.keySet()) options.add(YearMonth.parse(key.split("/", 2)[0]));
            PopupMenu popup = new PopupMenu(ui.context, picker);
            for (YearMonth option : options) {
                popup.getMenu().add(option.format(Ledger.MONTH)).setOnMenuItemClickListener(item -> {
                    month = option;
                    render();
                    return true;
                });
            }
            popup.show();
        });
        screen.addView(picker, new LinearLayout.LayoutParams(WRAP, ui.dp(48)));
    }

    private void buildTransactions(LinearLayout screen) {
        EditText input = ui.input("Search transactions", InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setText(search);
        screen.addView(input, new LinearLayout.LayoutParams(MATCH, ui.dp(50)));

        List<String> accounts = new ArrayList<>();
        accounts.add("All accounts");
        for (Ledger.Account account : Ledger.Account.values()) accounts.add(account.label);

        LinearLayout filters = ui.row();
        Spinner type = ui.spinner(Arrays.asList("All types", "Expenses", "Income"), transactionType, "Transaction type");
        Spinner account = ui.spinner(accounts, transactionAccount == null ? 0 : transactionAccount.ordinal() + 1, "Account");
        filters.addView(type, ui.weighted(0));
        filters.addView(account, ui.weighted(8));
        ui.addBelow(screen, filters, MATCH, WRAP, 8);

        LinearLayout results = ui.card();
        ui.addBelow(screen, results, MATCH, WRAP, 12);
        renderTransactionResults(results);

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                search = value.toString();
                transactionLimit = 40;
                renderTransactionResults(results);
            }
            @Override public void afterTextChanged(Editable value) {}
        });

        ui.onSelection(type, index -> {
            if (transactionType == index) return;
            transactionType = index;
            transactionLimit = 40;
            renderTransactionResults(results);
        });
        ui.onSelection(account, index -> {
            Ledger.Account selected = index == 0 ? null : Ledger.Account.values()[index - 1];
            if (transactionAccount == selected) return;
            transactionAccount = selected;
            transactionLimit = 40;
            renderTransactionResults(results);
        });
    }

    private void renderTransactionResults(LinearLayout results) {
        results.removeAllViews();
        String query = search.trim().toLowerCase(Locale.ROOT);
        List<Ledger.Entry> entries = ledger.sorted();
        entries.removeIf(entry -> (transactionType == 1 && entry.category.income)
                || (transactionType == 2 && !entry.category.income)
                || (transactionAccount != null && entry.account != transactionAccount)
                || (!entry.description.toLowerCase(Locale.ROOT).contains(query)
                    && !entry.category.label.toLowerCase(Locale.ROOT).contains(query)
                    && !entry.account.label.toLowerCase(Locale.ROOT).contains(query)));

        if (entries.isEmpty()) {
            results.addView(ui.text("No matching transactions.", 15, appearance.muted, false));
            return;
        }

        String count = entries.size() + (entries.size() == 1 ? " transaction" : " transactions");
        TextView countLabel = ui.text(count, 13, appearance.muted, false);
        countLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        results.addView(countLabel);
        for (int index = 0; index < Math.min(entries.size(), transactionLimit); index++) {
            if (index > 0) results.addView(ui.divider());
            results.addView(transactionRow(entries.get(index)));
        }

        if (entries.size() > transactionLimit) {
            Button more = ui.button("Show more", appearance.action, appearance.surface, appearance.line, 44);
            more.setOnClickListener(view -> {
                transactionLimit += 40;
                renderTransactionResults(results);
            });
            ui.addBelow(results, more, MATCH, ui.dp(44), 8);
        }
    }

    private View transactionRow(Ledger.Entry entry) {
        LinearLayout item = ui.row();
        item.setMinimumHeight(ui.dp(67));
        item.setPadding(ui.dp(1), ui.dp(7), ui.dp(1), ui.dp(7));
        item.setBackground(ui.touch(appearance.surface, appearance.surface, 10));
        item.addView(ui.tile(entry.category.icon, appearance.categoryInk(entry.category.color), ui.mutedTile(entry.category.color), 38, 12),
                new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));

        LinearLayout description = ui.column();
        TextView title = ui.text(entry.description, 15, appearance.ink, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        description.addView(title);
        String subtitle = entry.category.label;
        if (page == Page.TRANSACTIONS) subtitle += " · " + entry.account.label;
        ui.addBelow(description, ui.text(subtitle, 12, appearance.muted, false), MATCH, WRAP, 2);
        LinearLayout.LayoutParams body = new LinearLayout.LayoutParams(0, WRAP, 1f);
        body.setMarginStart(ui.dp(9));
        body.setMarginEnd(ui.dp(8));
        item.addView(description, body);

        LinearLayout details = ui.column();
        details.setGravity(Gravity.END);
        String formatted = Ledger.money(entry.cents);
        String amount = (entry.category.income ? "+" : "−") + formatted;
        TextView value = ui.text(amount, 15, entry.category.income ? appearance.positive : appearance.ink, true);
        value.setMaxLines(1);
        details.addView(value, new LinearLayout.LayoutParams(WRAP, WRAP));
        String date = entry.date.format(Ledger.DAY);
        if (entry.date.getYear() != today.getYear()) date += ", " + entry.date.getYear();
        ui.addBelow(details, ui.text(date, 12, appearance.muted, false), WRAP, WRAP, 3);
        item.addView(details, new LinearLayout.LayoutParams(WRAP, WRAP));

        item.setContentDescription(entry.description + ", " + subtitle + ", "
                + (entry.category.income ? "income " : "expense ") + formatted + ", " + date + ". Edit transaction");
        item.setOnClickListener(view -> editTransaction(entry));
        return item;
    }

    private void showTransactions(Ledger.Account account) {
        transactionAccount = account;
        transactionType = 0;
        transactionLimit = 40;
        search = "";
        navigate(Page.TRANSACTIONS);
    }

    private void buildBudgets(LinearLayout screen) {
        addMonthPicker(screen);
        List<Ledger.Category> categories = Ledger.categories(false);
        long limitTotal = 0;
        long spentTotal = 0;
        for (Ledger.Category category : categories) {
            limitTotal += ledger.limit(month, category);
            spentTotal += ledger.spent(month, category);
        }
        long available = limitTotal - spentTotal;

        LinearLayout summary = ui.card();
        summary.addView(ui.sectionHeader("Month at a glance"));
        LinearLayout figures = ui.row();
        figures.addView(figure("Budgeted", limitTotal, appearance.ink), ui.weighted(0));
        figures.addView(figure("Spent", spentTotal, appearance.ink), ui.weighted(8));
        String status = available >= 0 ? "Remaining" : limitTotal == 0 ? "Unbudgeted" : "Over budget";
        figures.addView(figure(status, Math.abs(available), available >= 0 ? appearance.positive : appearance.danger), ui.weighted(8));
        ui.addBelow(summary, figures, MATCH, WRAP, 14);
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

            Button edit = ui.button(limit == 0 ? "Set limit" : "Edit", appearance.action, appearance.raised, appearance.line, 44);
            edit.setContentDescription("Edit " + category.label + " budget");
            edit.setOnClickListener(view -> editBudget(category));
            heading.addView(edit);
            panel.addView(heading);

            String ratio = Ledger.money(spent) + (limit == 0 ? " spent" : " of " + Ledger.money(limit));
            ui.addBelow(panel, ui.text(ratio, 19, appearance.ink, true), MATCH, WRAP, 11);
            if (limit > 0) {
                ProgressBar progress = new ProgressBar(ui.context, null, android.R.attr.progressBarStyleHorizontal);
                progress.setMax(100);
                progress.setProgress((int) Math.min(100, Math.round(spent * 100d / limit)));
                progress.setProgressTintList(ColorStateList.valueOf(remaining < 0 ? appearance.danger : appearance.categoryInk(category.color)));
                progress.setProgressBackgroundTintList(ColorStateList.valueOf(appearance.line));
                progress.setContentDescription(category.label + " budget, " + ratio);
                ui.addBelow(panel, progress, MATCH, ui.dp(9), 7);
            }
            String detail = limit == 0 ? "No limit set"
                    : Ledger.money(Math.abs(remaining)) + (remaining >= 0 ? " left" : " over budget");
            ui.addBelow(panel, ui.text(detail, 13, limit > 0 && remaining < 0 ? appearance.danger : appearance.muted, false), MATCH, WRAP, 6);
            ui.addBelow(screen, panel, MATCH, WRAP, 11);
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
        total.setBackground(ui.block(appearance.raised, appearance.line, 25));
        total.addView(ui.sectionHeader("Combined balance"));
        TextView balance = ui.text(Ledger.money(ledger.balance(today)), 38, appearance.ink, true);
        balance.setLetterSpacing(-.064f);
        ui.addBelow(total, balance, MATCH, WRAP, 6);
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
            Button transactions = ui.button("View transactions", appearance.action, appearance.raised, appearance.line, 44);
            transactions.setOnClickListener(view -> showTransactions(account));
            ui.addBelow(panel, transactions, WRAP, ui.dp(44), 12);
            ui.addBelow(screen, panel, MATCH, WRAP, 12);
        }
    }

    private void editTransaction(Ledger.Entry previous) {
        TransactionEditor.show(ui, previous, today, entry -> {
            if (!save(ledger.withEntry(entry))) return false;
            render(pageScroll.getScrollY(), false);
            toast(previous == null ? "Transaction added" : "Transaction updated");
            return true;
        }, this::confirmDelete);
    }

    private void confirmDelete(Ledger.Entry entry) {
        new AlertDialog.Builder(ui.context)
                .setTitle("Delete transaction?")
                .setMessage("“" + entry.description + "” will be removed from the ledger.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    if (save(ledger.withoutEntry(entry.id))) {
                        render();
                        toast("Transaction deleted");
                    }
                })
                .show();
    }

    private void editBudget(Ledger.Category category) {
        YearMonth selected = month;
        LinearLayout layout = ui.editorLayout();
        layout.addView(ui.text(selected.format(Ledger.MONTH), 14, appearance.muted, false));
        EditText amount = ui.input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        long limit = ledger.limit(selected, category);
        if (limit != 0) amount.setText(BigDecimal.valueOf(limit, 2).toPlainString());
        ui.addBelow(layout, ui.labeled("Monthly limit (USD)", amount), MATCH, WRAP, 12);
        AlertDialog dialog = new AlertDialog.Builder(ui.context)
                .setTitle(category.label + " budget")
                .setView(ui.editorScroll(layout))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            Long cents = ui.readAmount(amount, true);
            if (cents != null && save(ledger.withLimit(selected, category, cents))) {
                dialog.dismiss();
                render();
                toast("Budget updated");
            }
        });
    }

    private void confirmRemoveDemo() {
        new AlertDialog.Builder(ui.context)
                .setTitle("Remove demo data?")
                .setMessage("Sample balances and transactions will be removed. Transactions and budget limits you added will stay.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove demo data", (dialog, which) -> {
                    if (save(ledger.withoutDemo())) {
                        render();
                        toast("Demo data removed");
                    }
                })
                .show();
    }

    private boolean save(Ledger updated) {
        if (!storageReadable || !store.save(updated)) {
            toast("Could not save to this device.");
            return false;
        }
        ledger = updated;
        return true;
    }

    private void hideKeyboard() {
        View focused = getCurrentFocus();
        if (focused != null) getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(focused.getWindowToken(), 0);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
