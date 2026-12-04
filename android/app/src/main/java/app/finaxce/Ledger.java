package app.finaxce;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

final class Ledger {
    static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);
    static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("MMM", Locale.US);
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final Pattern AMOUNT = Pattern.compile("(?:[0-9]{1,7}(?:\\.[0-9]{1,2})?|\\.[0-9]{1,2})");
    private static final ThreadLocal<NumberFormat> CURRENCY_NUMBER = ThreadLocal.withInitial(() -> {
        NumberFormat number = NumberFormat.getNumberInstance(Locale.US);
        number.setMinimumFractionDigits(2);
        number.setMaximumFractionDigits(2);
        return number;
    });

    enum Currency {
        PKR("Pakistani rupee", "Rs"), USD("US dollar", "US$"), EUR("Euro", "€"),
        GBP("British pound", "£"), AED("UAE dirham", "AED"), SAR("Saudi riyal", "SAR");

        final String label;
        final String symbol;

        Currency(String label, String symbol) {
            this.label = label;
            this.symbol = symbol;
        }

        String money(long cents) {
            return (cents < 0 ? "−" : "") + symbol + "\u00a0"
                    + CURRENCY_NUMBER.get().format(BigDecimal.valueOf(cents, 2).abs());
        }

        @Override public String toString() { return name() + " · " + label; }
    }

    static final class Category {
        static final Category HOUSING = new Category("HOUSING", "Housing & bills", 0xffd7f88b, false, "home", 170000);
        static final Category FOOD = new Category("FOOD", "Food & groceries", 0xff83cfaa, false, "basket", 65000);
        static final Category SHOPPING = new Category("SHOPPING", "Shopping", 0xff609a82, false, "bag", 40000);
        static final Category TRANSPORT = new Category("TRANSPORT", "Transport", 0xffb0a9e6, false, "transport", 26000);
        static final Category SUBSCRIPTIONS = new Category("SUBSCRIPTIONS", "Subscriptions", 0xffe9bb88, false, "play", 12000);
        static final Category OTHER = new Category("OTHER", "Other", 0xffadbda7, false, "dots", 15000);
        static final Category SALARY = new Category("SALARY", "Salary", 0xffb8ea96, true, "work", 0);
        static final Category FREELANCE = new Category("FREELANCE", "Freelance", 0xff83cfaa, true, "work", 0);
        static final Category OTHER_INCOME = new Category("OTHER_INCOME", "Other income", 0xffa8c5aa, true, "in", 0);
        static final List<Category> DEFAULTS = Collections.unmodifiableList(Arrays.asList(
                HOUSING, FOOD, SHOPPING, TRANSPORT, SUBSCRIPTIONS, OTHER, SALARY, FREELANCE, OTHER_INCOME));

        final String id;
        final String label;
        final int color;
        final boolean income;
        final String icon;

        final long starterPkrLimit;

        Category(String id, String label, int color, boolean income, String icon, long starterPkrLimit) {
            this.id = id;
            this.label = label;
            this.color = color;
            this.income = income;
            this.icon = icon;
            this.starterPkrLimit = starterPkrLimit;
        }

        static Category custom(String id, String label) {
            return new Category(id, label, 0xffb0a9e6, false, "dots", 0);
        }

        @Override public String toString() { return label; }
    }

    enum AccountKind {
        CASH("Bank or cash", "wallet", 0xffd7f88b),
        RECEIVABLE("Receivable", "in", 0xff83cfaa),
        PAYABLE("Payable", "out", 0xffe9bb88);

        final String label;
        final String icon;
        final int color;

        AccountKind(String label, String icon, int color) {
            this.label = label;
            this.icon = icon;
            this.color = color;
        }

        @Override public String toString() { return label; }
    }

    static final class Account {
        static final Account CHECKING = new Account("CHECKING", "Everyday checking", AccountKind.CASH, "wallet", 0xffd7f88b);
        static final Account SAVINGS = new Account("SAVINGS", "Savings", AccountKind.CASH, "bank", 0xff83cfaa);
        static final Account CASH = new Account("CASH", "Cash wallet", AccountKind.CASH, "cash", 0xffb0a9e6);
        static final Account RECEIVABLE = custom("RECEIVABLE", "Receivables", AccountKind.RECEIVABLE);
        static final Account PAYABLE = custom("PAYABLE", "Payables", AccountKind.PAYABLE);
        static final List<Account> DEFAULTS = Collections.unmodifiableList(Arrays.asList(CHECKING, SAVINGS, CASH, RECEIVABLE, PAYABLE));

        final String id;
        final String label;
        final AccountKind kind;
        final int color;
        final String icon;

        Account(String id, String label, AccountKind kind, String icon, int color) {
            this.id = id;
            this.label = label;
            this.kind = kind;
            this.icon = icon;
            this.color = color;
        }

        static Account custom(String id, String label, AccountKind kind) {
            return new Account(id, label, kind, kind.icon, kind.color);
        }

        @Override public String toString() { return label; }
    }

    static final class Invalid extends IllegalArgumentException {
        Invalid(String message) { super(message); }
    }

    static final class Entry {
        final String id;
        final String description;
        final LocalDate date;
        final long cents;
        final Category category;
        final Account account;
        final Account destination;

        Entry(String id, String description, LocalDate date, long cents, Category category, Account account, Account destination) {
            this.id = id;
            this.description = description;
            this.date = date;
            this.cents = cents;
            this.category = category;
            this.account = account;
            this.destination = destination;
        }

        static Entry create(Entry previous, String description, LocalDate date, long cents, Category category, Account account) {
            return new Entry(entryId(previous), description, date, cents, category, account, null);
        }

        static Entry transfer(Entry previous, String description, LocalDate date, long cents, Account from, Account to) {
            return new Entry(entryId(previous), description, date, cents, null, from, to);
        }

        private static String entryId(Entry previous) {
            return previous == null ? UUID.randomUUID().toString() : previous.id;
        }

        boolean isTransfer() { return destination != null; }

        boolean inAccount(Account target) {
            return target.id.equals(account.id) || destination != null && target.id.equals(destination.id);
        }

        long change(Account target) {
            if (destination != null && target.id.equals(destination.id)) return cents;
            if (!target.id.equals(account.id)) return 0;
            return category != null && category.income ? cents : -cents;
        }
    }

    static final class Totals {
        long income;
        long expenses;

        void add(Entry entry) {
            if (entry.isTransfer()) return;
            if (entry.category.income) income += entry.cents;
            else expenses += entry.cents;
        }
    }

    static final class FlowPoint {
        final String label;
        final Totals totals;

        FlowPoint(String label, Totals totals) {
            this.label = label;
            this.totals = totals;
        }
    }

    final List<Entry> entries;
    final Map<String, Long> limits;
    final List<Category> categories;
    final List<Account> accounts;
    final Currency currency;

    Ledger(List<Entry> entries, Map<String, Long> limits, List<Category> categories,
           List<Account> accounts, Currency currency) {
        this.entries = Collections.unmodifiableList(entries);
        this.limits = Collections.unmodifiableMap(limits);
        this.categories = Collections.unmodifiableList(categories);
        this.accounts = Collections.unmodifiableList(accounts);
        this.currency = currency;
    }

    static Ledger empty() {
        return new Ledger(Collections.emptyList(), Collections.emptyMap(), Category.DEFAULTS, Account.DEFAULTS, Currency.PKR);
    }

    boolean hasAmounts() {
        return !entries.isEmpty() || limits.values().stream().anyMatch(amount -> amount > 0);
    }

    Ledger withCurrency(Currency selected) {
        if (currency != selected && hasAmounts()) throw new Invalid("Currency is locked once you have saved amounts.");
        return new Ledger(entries, limits, categories, accounts, selected);
    }

    Account account(String id) {
        for (Account account : accounts) if (account.id.equals(id)) return account;
        return null;
    }

    List<Account> cashAccounts() {
        List<Account> result = new ArrayList<>();
        for (Account account : accounts) if (account.kind == AccountKind.CASH) result.add(account);
        return result;
    }

    Ledger withAccount(String label, AccountKind kind) {
        for (Account account : accounts) {
            if (account.label.equalsIgnoreCase(label)) throw new Invalid("An account already uses this name.");
        }
        List<Account> updated = new ArrayList<>(accounts);
        updated.add(Account.custom(UUID.randomUUID().toString(), label, kind));
        return new Ledger(entries, limits, categories, updated, currency);
    }

    Ledger withBudgetCategory(YearMonth month, String label, long amount) {
        for (Category category : categories) {
            if (category.label.equalsIgnoreCase(label)) throw new Invalid("A category already uses this name.");
        }
        List<Category> updated = new ArrayList<>(categories);
        Category category = Category.custom(UUID.randomUUID().toString(), label);
        updated.add(category);
        return new Ledger(entries, limits, updated, accounts, currency).withLimit(month, category, amount);
    }

    static long cents(String input) {
        String value = input.trim();
        if (!AMOUNT.matcher(value).matches()) throw new IllegalArgumentException("Use up to two decimal places.");
        return new BigDecimal(value).movePointRight(2).longValueExact();
    }

    List<Category> categories(boolean income) {
        List<Category> result = new ArrayList<>();
        for (Category category : categories) {
            if (category.income == income) result.add(category);
        }
        return result;
    }

    static String limitKey(YearMonth month, Category category) {
        return month + "/" + category.id;
    }

    Ledger withEntry(Entry entry) {
        if (entry.cents <= 0 || account(entry.account.id) == null) throw new Invalid("Choose a valid account and amount.");
        if (entry.isTransfer()) {
            if (account(entry.destination.id) == null || !canTransfer(entry.account, entry.destination)) {
                throw new Invalid("Choose two compatible accounts.");
            }
        } else if (entry.category == null
                || entry.account.kind == AccountKind.RECEIVABLE && !entry.category.income
                || entry.account.kind == AccountKind.PAYABLE && entry.category.income) {
            throw new Invalid("Choose a transaction type that matches this account.");
        }
        List<Entry> result = new ArrayList<>(entries);
        result.removeIf(previous -> previous.id.equals(entry.id));
        result.add(0, entry);
        return checkedEntries(result);
    }

    static boolean canTransfer(Account from, Account to) {
        if (from.id.equals(to.id)) return false;
        return from.kind == AccountKind.CASH && to.kind != AccountKind.RECEIVABLE
                || from.kind == AccountKind.RECEIVABLE && to.kind == AccountKind.CASH;
    }

    Ledger withoutEntry(String id) {
        List<Entry> result = new ArrayList<>(entries);
        result.removeIf(entry -> entry.id.equals(id));
        return checkedEntries(result);
    }

    Ledger validated() { return checkedEntries(entries); }

    private Ledger checkedEntries(List<Entry> result) {
        // Sum by day so an obligation and its settlement can be recorded on the same date.
        Map<String, Map<LocalDate, Long>> changes = new HashMap<>();
        for (Entry entry : result) {
            if (entry.account.kind != AccountKind.CASH) addChange(changes, entry.account, entry);
            if (entry.destination != null && entry.destination.kind != AccountKind.CASH) {
                addChange(changes, entry.destination, entry);
            }
        }
        for (Account account : accounts) {
            Map<LocalDate, Long> amounts = changes.get(account.id);
            if (amounts == null) continue;
            long open = 0;
            for (long change : amounts.values()) {
                open += change;
                if (account.kind == AccountKind.RECEIVABLE && open < 0 || account.kind == AccountKind.PAYABLE && open > 0) {
                    throw new Invalid("Settlements exceed the open balance in " + account.label + ".");
                }
            }
        }
        return new Ledger(result, limits, categories, accounts, currency);
    }

    private static void addChange(Map<String, Map<LocalDate, Long>> changes, Account account, Entry entry) {
        changes.computeIfAbsent(account.id, ignored -> new java.util.TreeMap<>())
                .merge(entry.date, entry.change(account), Long::sum);
    }

    Ledger withLimit(YearMonth month, Category category, long cents) {
        Map<String, Long> updated = new HashMap<>(limits);
        if (cents > 0 || starterLimit(category) > 0) updated.put(limitKey(month, category), cents);
        else updated.remove(limitKey(month, category));
        return new Ledger(entries, updated, categories, accounts, currency);
    }

    List<Entry> sorted() {
        List<Entry> result = new ArrayList<>(entries);
        result.sort(Comparator.comparing((Entry entry) -> entry.date).reversed());
        return result;
    }

    List<Entry> entriesIn(YearMonth month) {
        List<Entry> result = sorted();
        result.removeIf(entry -> !YearMonth.from(entry.date).equals(month));
        return result;
    }

    long balance(Account account, LocalDate through) {
        long cents = 0;
        for (Entry entry : entries) if (!entry.date.isAfter(through)) cents += entry.change(account);
        return cents;
    }

    long balance(LocalDate through) {
        long cents = 0;
        for (Account account : accounts) cents += balance(account, through);
        return cents;
    }

    Totals totals(LocalDate from, LocalDate through) {
        Totals totals = new Totals();
        for (Entry entry : entries) {
            if (!entry.date.isBefore(from) && !entry.date.isAfter(through)) totals.add(entry);
        }
        return totals;
    }

    long spent(YearMonth month, Category category) {
        long result = 0;
        for (Entry entry : entries) {
            if (entry.category != null && entry.category.id.equals(category.id) && YearMonth.from(entry.date).equals(month)) result += entry.cents;
        }
        return result;
    }

    long limit(YearMonth month, Category category) {
        return limits.getOrDefault(limitKey(month, category), starterLimit(category));
    }

    private long starterLimit(Category category) {
        return currency == Currency.PKR ? category.starterPkrLimit : 0;
    }

    static final class Budget {
        final long spent;
        final long limit;

        Budget(long spent, long limit) {
            this.spent = spent;
            this.limit = limit;
        }
    }

    Budget monthlyBudget(YearMonth month) {
        long limit = 0;
        long spent = 0;
        for (Category category : categories) {
            long cap = limit(month, category);
            if (cap <= 0) continue;
            limit += cap;
            spent += spent(month, category);
        }
        return new Budget(spent, limit);
    }

    List<FlowPoint> flow(YearMonth month, String range, LocalDate today) {
        List<FlowPoint> points = new ArrayList<>();
        if (range.equals("3M")) {
            for (int offset = -2; offset <= 0; offset++) {
                YearMonth bucket = month.plusMonths(offset);
                points.add(new FlowPoint(bucket.format(SHORT_MONTH), totals(bucket.atDay(1), bucket.atEndOfMonth())));
            }
        } else if (range.equals("7D")) {
            LocalDate end = month.equals(YearMonth.from(today)) ? today : month.atEndOfMonth();
            LocalDate start = end.minusDays(6);
            if (!YearMonth.from(start).equals(month)) start = month.atDay(1);
            for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
                points.add(new FlowPoint(date.format(DAY), totals(date, date)));
            }
        } else {
            for (int day : new int[] {1, 8, 15, 22}) {
                LocalDate start = month.atDay(day);
                LocalDate end = day == 22 ? month.atEndOfMonth() : month.atDay(day + 6);
                points.add(new FlowPoint(start.format(DAY), totals(start, end)));
            }
        }
        return points;
    }

}
