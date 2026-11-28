package app.finaxce;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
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
    private static final int BG = 0xff101711;
    private static final int PANEL = 0xff18221a;
    private static final int LINE = 0xff2e3c2f;
    private static final int INK = 0xfff3f6ee;
    private static final int MUTED = 0xffabb8a8;
    private static final int LIME = 0xffd7f88b;
    private static final int MINT = 0xff83cfaa;
    private static final int DANGER = 0xfff2a498;
    private static final int DARK = 0xff192513;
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
    private LinearLayout root;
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

        root = column();
        root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
                return insets;
            });
        }
        setContentView(root);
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
        root.removeAllViews();
        root.addView(buildHeader(), new LinearLayout.LayoutParams(MATCH, WRAP));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout screen = column();
        screen.setPadding(dp(16), dp(5), dp(16), dp(18));

        switch (page) {
            case OVERVIEW: buildOverview(screen); break;
            case TRANSACTIONS: buildTransactions(screen); break;
            case BUDGETS: buildBudgets(screen); break;
            case ACCOUNTS: buildAccounts(screen); break;
        }

        FrameLayout centered = new FrameLayout(this);
        int width = getResources().getDisplayMetrics().widthPixels;
        centered.addView(screen, new FrameLayout.LayoutParams(Math.min(width, dp(680)), WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scroll.addView(centered, new ScrollView.LayoutParams(MATCH, WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        root.addView(buildNavigation(), new LinearLayout.LayoutParams(MATCH, WRAP));
        root.requestFocus();
    }

    private LinearLayout buildHeader() {
        LinearLayout header = column();
        header.setPadding(dp(16), dp(12), dp(16), dp(9));

        LinearLayout brandRow = row();
        FrameLayout badge = tile("brand", DARK, LIME, 28, 9);
        brandRow.addView(badge, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView brand = text("finaxce.", 21, INK, true);
        brand.setLetterSpacing(-.055f);
        addSpaced(brandRow, brand, WRAP, WRAP, 8);
        brandRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (ledger.demo && storageReadable) {
            Button demo = button("Demo data", MUTED, 0xff1c2a1e, LINE, 40);
            demo.setOnClickListener(view -> confirmRemoveDemo());
            brandRow.addView(demo, new LinearLayout.LayoutParams(WRAP, dp(40)));
        } else {
            brandRow.addView(text("On this device", 12, MUTED, false));
        }
        header.addView(brandRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout titleRow = row();
        LinearLayout titleColumn = column();
        titleColumn.addView(text(today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)), 13, MUTED, false));
        TextView title = text(page.label, 31, INK, true);
        markHeading(title);
        title.setLetterSpacing(-.058f);
        titleColumn.addView(title);
        titleRow.addView(titleColumn, new LinearLayout.LayoutParams(0, WRAP, 1f));

        Button add = button("+  Add", DARK, LIME, LIME, 44);
        add.setContentDescription("Add transaction");
        add.setOnClickListener(view -> editTransaction(null));
        addSpaced(titleRow, add, WRAP, dp(44), 8);
        addBelow(header, titleRow, MATCH, WRAP, 14);
        return header;
    }

    private LinearLayout buildNavigation() {
        LinearLayout nav = row();
        nav.setPadding(dp(9), dp(5), dp(9), dp(6));
        nav.setBackgroundColor(0xff131d15);
        for (Page item : Page.values()) {
            boolean selected = item == page;
            int color = selected ? LIME : MUTED;
            LinearLayout action = column();
            action.setGravity(Gravity.CENTER);
            action.setPadding(dp(3), dp(6), dp(3), dp(5));
            action.setMinimumHeight(dp(53));
            action.setBackground(touch(selected ? 0xff283826 : 0xff131d15, selected ? 0xff3c5236 : 0xff131d15, 11));
            action.addView(new Art.Icon(this, item.icon, color), new LinearLayout.LayoutParams(dp(21), dp(21)));
            TextView label = text(item.label, 11, color, selected);
            label.setGravity(Gravity.CENTER);
            addBelow(action, label, MATCH, WRAP, 3);
            action.setContentDescription(item.label);
            action.setSelected(selected);
            action.setOnClickListener(view -> navigate(item));
            nav.addView(action, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        return nav;
    }

    private void navigate(Page destination) {
        if (page == destination) return;
        hideKeyboard();
        page = destination;
        render();
    }

    private void buildOverview(LinearLayout screen) {
        addMonthPicker(screen);
        addBelow(screen, balanceCard(), MATCH, WRAP, 14);
        addBelow(screen, flowCard(), MATCH, WRAP, 13);

        LinearLayout recent = card();
        LinearLayout heading = sectionHeader("Recent transactions");
        Button seeAll = button("View all", LIME, PANEL, PANEL, 42);
        seeAll.setOnClickListener(view -> showTransactions(null));
        heading.addView(seeAll);
        recent.addView(heading);
        List<Ledger.Entry> entries = ledger.entriesIn(month);
        if (entries.isEmpty()) addBelow(recent, text("No transactions this month.", 15, MUTED, false), MATCH, WRAP, 13);
        for (int index = 0; index < Math.min(4, entries.size()); index++) {
            if (index > 0) recent.addView(divider());
            recent.addView(transactionRow(entries.get(index)));
        }
        addBelow(screen, recent, MATCH, WRAP, 13);
        addBelow(screen, spendingCard(), MATCH, WRAP, 13);
    }

    private void addMonthPicker(LinearLayout screen) {
        Button picker = button(month.format(Ledger.MONTH) + "  ▾", INK, PANEL, LINE, 44);
        picker.setContentDescription("Reporting month, " + month.format(Ledger.MONTH));
        picker.setOnClickListener(view -> {
            TreeSet<YearMonth> options = new TreeSet<>(Comparator.reverseOrder());
            YearMonth current = YearMonth.from(today);
            for (int offset = 0; offset < 12; offset++) options.add(current.minusMonths(offset));
            for (Ledger.Entry entry : ledger.entries) options.add(YearMonth.from(entry.date));
            for (String key : ledger.limits.keySet()) options.add(YearMonth.parse(key.split("/", 2)[0]));
            PopupMenu popup = new PopupMenu(this, picker);
            for (YearMonth option : options) {
                popup.getMenu().add(option.format(Ledger.MONTH)).setOnMenuItemClickListener(item -> {
                    month = option;
                    render();
                    return true;
                });
            }
            popup.show();
        });
        screen.addView(picker, new LinearLayout.LayoutParams(WRAP, dp(44)));
    }

    private View balanceCard() {
        FrameLayout card = new FrameLayout(this);
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[] {0xff2c432d, 0xff1c3023, 0xff324d30});
        backdrop.setCornerRadius(dp(23));
        backdrop.setStroke(dp(1), 0xff466444);
        card.setBackground(backdrop);
        card.setClipToOutline(true);
        card.addView(new Art.Orbit(this), new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout layer = column();
        layer.setPadding(dp(17), dp(11), dp(17), dp(17));
        LinearLayout balanceLabel = row();
        TextView label = text("Total balance", 15, 0xffe0ebdb, true);
        markHeading(label);
        balanceLabel.addView(label);
        FrameLayout eye = tile(showBalance ? "eye" : "eye-off", 0xffe0ebdb, Color.TRANSPARENT, 44, 10);
        eye.setContentDescription(showBalance ? "Hide balance" : "Show balance");
        eye.setBackground(touch(Color.TRANSPARENT, Color.TRANSPARENT, 10));
        eye.setOnClickListener(view -> {
            showBalance = !showBalance;
            render();
        });
        balanceLabel.addView(eye, new LinearLayout.LayoutParams(dp(44), dp(44)));
        layer.addView(balanceLabel);

        long balance = ledger.balance(month.atEndOfMonth());
        long previous = ledger.balance(month.minusMonths(1).atEndOfMonth());
        TextView amount = text(showBalance ? Ledger.money(balance) : "••••••", 42, INK, true);
        amount.setLetterSpacing(-.068f);
        amount.setMaxLines(1);
        amount.setAutoSizeTextTypeUniformWithConfiguration(24, 42, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        if (!showBalance) amount.setContentDescription("Balance hidden");
        layer.addView(amount, new LinearLayout.LayoutParams(MATCH, dp(52)));

        LinearLayout deltaRow = row();
        if (showBalance && previous != 0) {
            double delta = (balance - previous) * 100d / Math.abs(previous);
            String percentage = String.format(Locale.US, "%+.1f%%", delta);
            TextView deltaLabel = text(percentage, 13, delta < 0 ? DANGER : LIME, true);
            deltaLabel.setPadding(dp(8), dp(4), dp(8), dp(4));
            deltaLabel.setBackground(block(delta < 0 ? 0xff553f36 : 0xff3d532d,
                    delta < 0 ? 0xff8e6456 : 0xff64834d, 40));
            deltaRow.addView(deltaLabel);
            addSpaced(deltaRow, text("vs. last month", 13, 0xffd2dfcf, false), WRAP, WRAP, 8);
        }
        addBelow(layer, deltaRow, MATCH, dp(30), 2);

        Ledger.Totals totals = ledger.totals(month.atDay(1), month.atEndOfMonth());
        LinearLayout metrics = row();
        metrics.addView(metric("Income", totals.income, LIME, "in"), weighted(0));
        metrics.addView(metric("Expenses", totals.expenses, MINT, "out"), weighted(8));
        addBelow(layer, metrics, MATCH, WRAP, 16);
        card.addView(layer, new FrameLayout.LayoutParams(MATCH, WRAP));
        return card;
    }

    private View metric(String label, long cents, int color, String icon) {
        LinearLayout metric = row();
        metric.setPadding(dp(8), dp(8), dp(8), dp(8));
        metric.setBackground(block(0xef243a29, 0xff526f51, 12));
        metric.addView(tile(icon, color, 0xff38543a, 31, 9), new LinearLayout.LayoutParams(dp(31), dp(31)));
        LinearLayout values = column();
        values.addView(text(label, 12, 0xffc7d7c4, false));
        TextView money = text(showBalance ? Ledger.money(cents) : "••••", 15, INK, true);
        money.setMaxLines(1);
        money.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        values.addView(money, new LinearLayout.LayoutParams(MATCH, dp(22)));
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, WRAP, 1f);
        space.setMarginStart(dp(6));
        metric.addView(values, space);
        return metric;
    }

    private View flowCard() {
        LinearLayout box = card();
        LinearLayout heading = sectionHeader("Cash flow");
        LinearLayout selector = row();
        selector.setPadding(dp(3), dp(3), dp(3), dp(3));
        selector.setBackground(block(0xff141d16, LINE, 11));
        for (String period : new String[] {"7D", "1M", "3M"}) {
            boolean selected = period.equals(range);
            Button chip = button(period, selected ? LIME : MUTED, selected ? 0xff34452d : 0xff141d16,
                    selected ? 0xff34452d : 0xff141d16, 38);
            chip.setSelected(selected);
            chip.setPadding(0, 0, 0, 0);
            chip.setMinWidth(0);
            chip.setMinimumWidth(0);
            chip.setOnClickListener(view -> {
                range = period;
                FrameLayout plot = box.findViewWithTag("cash-flow-plot");
                plot.removeAllViews();
                plot.addView(flowView(), new FrameLayout.LayoutParams(MATCH, dp(146)));
                for (int index = 0; index < selector.getChildCount(); index++) {
                    Button child = (Button) selector.getChildAt(index);
                    boolean isSelected = child.getText().toString().equals(range);
                    int fill = isSelected ? 0xff34452d : 0xff141d16;
                    child.setTextColor(isSelected ? LIME : MUTED);
                    child.setBackground(touch(fill, fill, 10));
                    child.setSelected(isSelected);
                }
            });
            selector.addView(chip, new LinearLayout.LayoutParams(dp(36), dp(38)));
        }
        heading.addView(selector);
        box.addView(heading);

        LinearLayout legend = row();
        legend.addView(legendItem("Income", LIME));
        addSpaced(legend, legendItem("Expenses", MINT), WRAP, WRAP, 14);
        addBelow(box, legend, MATCH, WRAP, 7);
        FrameLayout plot = new FrameLayout(this);
        plot.setTag("cash-flow-plot");
        plot.addView(flowView(), new FrameLayout.LayoutParams(MATCH, dp(146)));
        addBelow(box, plot, MATCH, dp(146), 7);
        return box;
    }

    private View flowView() {
        return new Art.Flow(this, ledger.flow(month, range, today));
    }

    private View spendingCard() {
        LinearLayout box = card();
        box.addView(sectionHeader("Spending breakdown"));
        List<Ledger.Category> categories = Ledger.categories(false);
        categories.sort(Comparator.comparingLong((Ledger.Category category) -> ledger.spent(month, category)).reversed());
        categories.removeIf(category -> ledger.spent(month, category) == 0);
        if (categories.isEmpty()) {
            addBelow(box, text("No expenses this month.", 15, MUTED, false), MATCH, WRAP, 13);
            return box;
        }

        long[] values = new long[categories.size()];
        int[] colors = new int[categories.size()];
        long total = 0;
        for (int index = 0; index < categories.size(); index++) {
            Ledger.Category category = categories.get(index);
            values[index] = ledger.spent(month, category);
            colors[index] = category.color;
            total += values[index];
        }

        FrameLayout ring = new FrameLayout(this);
        ring.addView(new Art.Ring(this, values, colors, total), new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout center = column();
        center.setGravity(Gravity.CENTER);
        center.addView(text("Total spent", 12, MUTED, false));
        TextView amount = text(Ledger.money(total), 18, INK, true);
        amount.setLetterSpacing(-.04f);
        addBelow(center, amount, WRAP, WRAP, 2);
        ring.addView(center, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout.LayoutParams ringParams = new LinearLayout.LayoutParams(dp(139), dp(139));
        ringParams.gravity = Gravity.CENTER_HORIZONTAL;
        ringParams.topMargin = dp(13);
        ringParams.bottomMargin = dp(12);
        box.addView(ring, ringParams);

        for (int index = 0; index < categories.size(); index++) {
            Ledger.Category category = categories.get(index);
            LinearLayout key = row();
            key.addView(legendItem(category.label, category.color), new LinearLayout.LayoutParams(0, WRAP, 1f));
            key.addView(text(Ledger.money(values[index]), 14, INK, true));
            addBelow(box, key, MATCH, WRAP, 9);
        }
        return box;
    }

    private void buildTransactions(LinearLayout screen) {
        EditText input = input("Search transactions", InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setText(search);
        screen.addView(input, new LinearLayout.LayoutParams(MATCH, dp(50)));

        List<String> accounts = new ArrayList<>();
        accounts.add("All accounts");
        for (Ledger.Account account : Ledger.Account.values()) accounts.add(account.label);

        LinearLayout filters = row();
        Spinner type = spinner(Arrays.asList("All types", "Expenses", "Income"), transactionType, "Transaction type");
        Spinner account = spinner(accounts, transactionAccount == null ? 0 : transactionAccount.ordinal() + 1, "Account");
        filters.addView(type, weighted(0));
        filters.addView(account, weighted(8));
        addBelow(screen, filters, MATCH, WRAP, 8);

        LinearLayout results = card();
        addBelow(screen, results, MATCH, WRAP, 12);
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

        onSelection(type, index -> {
            if (transactionType == index) return;
            transactionType = index;
            transactionLimit = 40;
            renderTransactionResults(results);
        });
        onSelection(account, index -> {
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
            results.addView(text("No matching transactions.", 15, MUTED, false));
            return;
        }

        String count = entries.size() + (entries.size() == 1 ? " transaction" : " transactions");
        TextView countLabel = text(count, 13, MUTED, false);
        countLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        results.addView(countLabel);
        for (int index = 0; index < Math.min(entries.size(), transactionLimit); index++) {
            if (index > 0) results.addView(divider());
            results.addView(transactionRow(entries.get(index)));
        }

        if (entries.size() > transactionLimit) {
            Button more = button("Show more", LIME, PANEL, LINE, 44);
            more.setOnClickListener(view -> {
                transactionLimit += 40;
                renderTransactionResults(results);
            });
            addBelow(results, more, MATCH, dp(44), 8);
        }
    }

    private View transactionRow(Ledger.Entry entry) {
        LinearLayout item = row();
        item.setMinimumHeight(dp(64));
        item.setPadding(dp(1), dp(7), dp(1), dp(7));
        item.setBackground(touch(PANEL, PANEL, 10));
        item.addView(tile(entry.category.icon, entry.category.color, mutedTile(entry.category.color), 38, 12),
                new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout description = column();
        TextView title = text(entry.description, 14, INK, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        description.addView(title);
        String subtitle = entry.category.label;
        if (page == Page.TRANSACTIONS) subtitle += " · " + entry.account.label;
        addBelow(description, text(subtitle, 12, MUTED, false), MATCH, WRAP, 2);
        LinearLayout.LayoutParams body = new LinearLayout.LayoutParams(0, WRAP, 1f);
        body.setMarginStart(dp(9));
        body.setMarginEnd(dp(8));
        item.addView(description, body);

        LinearLayout details = column();
        details.setGravity(Gravity.END);
        String formatted = Ledger.money(entry.cents);
        String amount = (entry.category.income ? "+" : "−") + formatted;
        details.addView(text(amount, 14, entry.category.income ? MINT : INK, true));
        String date = entry.date.format(Ledger.DAY);
        if (entry.date.getYear() != today.getYear()) date += ", " + entry.date.getYear();
        addBelow(details, text(date, 12, MUTED, false), WRAP, WRAP, 3);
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

        LinearLayout summary = card();
        summary.addView(sectionHeader("Month at a glance"));
        LinearLayout figures = row();
        figures.addView(figure("Budgeted", limitTotal, INK), weighted(0));
        figures.addView(figure("Spent", spentTotal, INK), weighted(8));
        String status = available >= 0 ? "Remaining" : limitTotal == 0 ? "Unbudgeted" : "Over budget";
        figures.addView(figure(status, Math.abs(available), available >= 0 ? MINT : DANGER), weighted(8));
        addBelow(summary, figures, MATCH, WRAP, 14);
        addBelow(screen, summary, MATCH, WRAP, 14);

        for (Ledger.Category category : categories) {
            long limit = ledger.limit(month, category);
            long spent = ledger.spent(month, category);
            long remaining = limit - spent;
            LinearLayout panel = card();
            LinearLayout heading = row();
            heading.addView(tile(category.icon, category.color, mutedTile(category.color), 38, 11),
                    new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView title = text(category.label, 16, INK, true);
            markHeading(title);
            LinearLayout.LayoutParams titleSpace = new LinearLayout.LayoutParams(0, WRAP, 1f);
            titleSpace.setMarginStart(dp(9));
            heading.addView(title, titleSpace);

            Button edit = button(limit == 0 ? "Set limit" : "Edit", LIME, 0xff202e22, LINE, 44);
            edit.setContentDescription("Edit " + category.label + " budget");
            edit.setOnClickListener(view -> editBudget(category));
            heading.addView(edit);
            panel.addView(heading);

            String ratio = Ledger.money(spent) + (limit == 0 ? " spent" : " of " + Ledger.money(limit));
            addBelow(panel, text(ratio, 19, INK, true), MATCH, WRAP, 11);
            if (limit > 0) {
                ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                progress.setMax(100);
                progress.setProgress((int) Math.min(100, Math.round(spent * 100d / limit)));
                progress.setProgressTintList(ColorStateList.valueOf(remaining < 0 ? DANGER : category.color));
                progress.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));
                progress.setContentDescription(category.label + " budget, " + ratio);
                addBelow(panel, progress, MATCH, dp(9), 7);
            }
            String detail = limit == 0 ? "No limit set"
                    : Ledger.money(Math.abs(remaining)) + (remaining >= 0 ? " left" : " over budget");
            addBelow(panel, text(detail, 13, limit > 0 && remaining < 0 ? DANGER : MUTED, false), MATCH, WRAP, 6);
            addBelow(screen, panel, MATCH, WRAP, 11);
        }
    }

    private View figure(String label, long cents, int color) {
        LinearLayout layout = column();
        layout.addView(text(label, 12, MUTED, false));
        TextView amount = text(Ledger.money(cents), 18, color, true);
        amount.setMaxLines(1);
        amount.setAutoSizeTextTypeUniformWithConfiguration(10, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        addBelow(layout, amount, MATCH, dp(27), 3);
        return layout;
    }

    private void buildAccounts(LinearLayout screen) {
        LinearLayout total = card();
        total.setBackground(block(0xff263c2a, 0xff476548, 20));
        total.addView(sectionHeader("Combined balance"));
        TextView balance = text(Ledger.money(ledger.balance(today)), 38, INK, true);
        balance.setLetterSpacing(-.064f);
        addBelow(total, balance, MATCH, WRAP, 6);
        screen.addView(total, new LinearLayout.LayoutParams(MATCH, WRAP));

        for (Ledger.Account account : Ledger.Account.values()) {
            LinearLayout panel = card();
            LinearLayout header = row();
            header.addView(tile(account.icon, account.color, mutedTile(account.color), 38, 11),
                    new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView title = text(account.label, 17, INK, true);
            markHeading(title);
            addSpaced(header, title, WRAP, WRAP, 10);
            panel.addView(header);

            addBelow(panel, text(Ledger.money(ledger.balance(account, today)), 26, INK, true), MATCH, WRAP, 10);
            Button transactions = button("View transactions", LIME, 0xff202e22, LINE, 44);
            transactions.setOnClickListener(view -> showTransactions(account));
            addBelow(panel, transactions, WRAP, dp(44), 12);
            addBelow(screen, panel, MATCH, WRAP, 12);
        }
    }

    private void editTransaction(Ledger.Entry previous) {
        LinearLayout layout = editorLayout();
        EditText description = input("e.g. Groceries", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        description.setSingleLine(true);
        description.setFilters(new InputFilter[] {new InputFilter.LengthFilter(90)});
        if (previous != null) description.setText(previous.description);
        layout.addView(labeled("Description", description));

        EditText amount = input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (previous != null) amount.setText(BigDecimal.valueOf(previous.cents, 2).toPlainString());
        boolean income = previous != null && previous.category.income;
        Spinner type = spinner(Arrays.asList("Expense", "Income"), income ? 1 : 0, "Type");
        LinearLayout moneyAndType = row();
        moneyAndType.setGravity(Gravity.TOP);
        moneyAndType.addView(labeled("Amount (USD)", amount), weighted(0));
        moneyAndType.addView(labeled("Type", type), weighted(9));
        addBelow(layout, moneyAndType, MATCH, WRAP, 10);

        List<Ledger.Category> startingCategories = Ledger.categories(income);
        int initialCategory = previous == null ? startingCategories.indexOf(Ledger.Category.FOOD)
                : startingCategories.indexOf(previous.category);
        Spinner category = spinner(startingCategories, initialCategory, "Category");
        onSelection(type, index -> {
            boolean selectedIncome = index == 1;
            if (category.getSelectedItem() instanceof Ledger.Category
                    && ((Ledger.Category) category.getSelectedItem()).income == selectedIncome) return;
            attachOptions(category, Ledger.categories(selectedIncome), 0);
        });
        addBelow(layout, labeled("Category", category), MATCH, WRAP, 10);

        Spinner account = spinner(Arrays.asList(Ledger.Account.values()),
                previous == null ? 0 : previous.account.ordinal(), "Account");
        addBelow(layout, labeled("Account", account), MATCH, WRAP, 10);

        LocalDate initialDate = previous == null
                ? (page == Page.OVERVIEW || page == Page.BUDGETS) && !month.equals(YearMonth.from(today))
                    ? month.atEndOfMonth() : today
                : previous.date;
        LocalDate[] selectedDate = {initialDate};
        Button date = button(initialDate.toString(), INK, 0xff141e16, 0xff415642, 47);
        date.setContentDescription("Change date, " + initialDate);
        date.setOnClickListener(view -> {
            LocalDate initial = selectedDate[0];
            DatePickerDialog picker = new DatePickerDialog(this, (ignored, year, monthIndex, day) -> {
                selectedDate[0] = LocalDate.of(year, monthIndex + 1, day);
                date.setText(selectedDate[0].toString());
                date.setContentDescription("Change date, " + selectedDate[0]);
            }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
        addBelow(layout, labeled("Date", date), MATCH, WRAP, 10);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(previous == null ? "Add transaction" : "Edit transaction")
                .setView(editorScroll(layout))
                .setNegativeButton("Cancel", null)
                .setPositiveButton(previous == null ? "Add" : "Save", null);
        if (previous != null) builder.setNeutralButton("Delete", (dialog, which) -> confirmDelete(previous));
        AlertDialog dialog = builder.create();
        layout.setFocusableInTouchMode(true);
        layout.requestFocus();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = description.getText().toString().trim();
            if (name.isEmpty()) {
                description.setError("Enter a description");
                description.requestFocus();
                return;
            }
            Long cents = readAmount(amount, false);
            if (cents == null) return;
            if (selectedDate[0].isAfter(LocalDate.now())) {
                toast("Choose today or an earlier date.");
                return;
            }
            Ledger.Entry entry = Ledger.Entry.create(previous, name, selectedDate[0], cents,
                    (Ledger.Category) category.getSelectedItem(), (Ledger.Account) account.getSelectedItem());
            if (save(ledger.withEntry(entry))) {
                dialog.dismiss();
                render();
                toast(previous == null ? "Transaction added" : "Transaction updated");
            }
        });
    }

    private void confirmDelete(Ledger.Entry entry) {
        new AlertDialog.Builder(this)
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
        LinearLayout layout = editorLayout();
        layout.addView(text(selected.format(Ledger.MONTH), 14, MUTED, false));
        EditText amount = input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        long limit = ledger.limit(selected, category);
        if (limit != 0) amount.setText(BigDecimal.valueOf(limit, 2).toPlainString());
        addBelow(layout, labeled("Monthly limit (USD)", amount), MATCH, WRAP, 12);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(category.label + " budget")
                .setView(editorScroll(layout))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            Long cents = readAmount(amount, true);
            if (cents != null && save(ledger.withLimit(selected, category, cents))) {
                dialog.dismiss();
                render();
                toast("Budget updated");
            }
        });
    }

    private Long readAmount(EditText field, boolean allowZero) {
        try {
            long cents = Ledger.cents(field.getText().toString().replace(',', '.'));
            if (cents > 0 || allowZero) return cents;
            field.setError("Enter an amount greater than zero");
        } catch (IllegalArgumentException exception) {
            field.setError("Enter a USD amount with up to two decimal places");
        }
        field.requestFocus();
        return null;
    }

    private void confirmRemoveDemo() {
        new AlertDialog.Builder(this)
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

    private LinearLayout editorLayout() {
        LinearLayout layout = column();
        layout.setPadding(dp(21), dp(9), dp(21), dp(8));
        return layout;
    }

    private ScrollView editorScroll(LinearLayout layout) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout, new ScrollView.LayoutParams(MATCH, WRAP));
        return scroll;
    }

    private LinearLayout labeled(String label, View field) {
        if (field.getId() == View.NO_ID) field.setId(View.generateViewId());
        LinearLayout column = column();
        TextView caption = text(label, 13, INK, true);
        caption.setLabelFor(field.getId());
        column.addView(caption);
        addBelow(column, field, MATCH, dp(47), 5);
        return column;
    }

    private EditText input(String placeholder, int inputType) {
        EditText input = new EditText(this);
        input.setTextColor(INK);
        input.setHintTextColor(MUTED);
        input.setTextSize(15);
        input.setHint(placeholder);
        input.setInputType(inputType);
        input.setPadding(dp(11), dp(8), dp(11), dp(8));
        input.setBackground(block(0xff141e16, 0xff415642, 10));
        return input;
    }

    private Spinner spinner(List<?> options, int selected, String description) {
        Spinner spinner = new Spinner(this, Spinner.MODE_DROPDOWN);
        spinner.setContentDescription(description);
        spinner.setMinimumHeight(dp(46));
        attachOptions(spinner, options, selected);
        return spinner;
    }

    private void attachOptions(Spinner spinner, List<?> options, int selected) {
        List<String> labels = new ArrayList<>();
        for (Object option : options) labels.add(option.toString());
        ArrayAdapter<Object> adapter = new ArrayAdapter<Object>(this, android.R.layout.simple_spinner_item, new ArrayList<>(options)) {
            @Override public View getView(int position, View convert, android.view.ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convert, parent);
                view.setText(labels.get(position));
                view.setTextSize(14);
                view.setTextColor(INK);
                view.setMaxLines(1);
                view.setEllipsize(android.text.TextUtils.TruncateAt.END);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0, selected));
    }

    private void onSelection(Spinner spinner, java.util.function.IntConsumer action) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                action.accept(index);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private LinearLayout sectionHeader(String name) {
        LinearLayout header = row();
        TextView title = text(name, 18, INK, true);
        title.setLetterSpacing(-.019f);
        markHeading(title);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return header;
    }

    private LinearLayout legendItem(String label, int color) {
        LinearLayout key = row();
        View dot = new View(this);
        dot.setBackground(block(color, color, 100));
        key.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        addSpaced(key, text(label, 13, MUTED, false), WRAP, WRAP, 6);
        return key;
    }

    private void markHeading(TextView heading) {
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
    }

    private TextView text(String value, float size, int color, boolean stronger) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create(stronger ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private Button button(String value, int color, int fill, int border, int height) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextColor(color);
        button.setTextSize(13);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setMinimumHeight(dp(height));
        button.setMinHeight(dp(height));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setPadding(dp(11), 0, dp(11), 0);
        button.setStateListAnimator(null);
        button.setBackground(touch(fill, border, 10));
        return button;
    }

    private LinearLayout card() {
        LinearLayout card = column();
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(block(PANEL, LINE, 20));
        return card;
    }

    private FrameLayout tile(String icon, int color, int fill, int size, int radius) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(block(fill, fill, radius));
        int glyph = Math.min(size - 8, 21);
        tile.addView(new Art.Icon(this, icon, color), new FrameLayout.LayoutParams(dp(glyph), dp(glyph), Gravity.CENTER));
        return tile;
    }

    private int mutedTile(int color) {
        return Color.rgb((Color.red(color) + 0x1f * 4) / 5, (Color.green(color) + 0x2d * 4) / 5,
                (Color.blue(color) + 0x22 * 4) / 5);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private View divider() {
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        divider.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(1)));
        return divider;
    }

    private GradientDrawable block(int fill, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (fill != border) shape.setStroke(dp(1), border);
        return shape;
    }

    private RippleDrawable touch(int fill, int border, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x33d7f88b), block(fill, border, radius),
                block(Color.WHITE, Color.WHITE, radius));
    }

    private LinearLayout.LayoutParams weighted(int left) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1f);
        params.setMarginStart(dp(left));
        return params;
    }

    private void addBelow(LinearLayout parent, View view, int width, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = dp(margin);
        parent.addView(view, params);
    }

    private void addSpaced(LinearLayout parent, View view, int width, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMarginStart(dp(margin));
        parent.addView(view, params);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
