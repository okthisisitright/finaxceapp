package app.finaxce;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
    static final String CURRENCY_CODE = "PKR";
    static final String RUPEE_MARK = "Rs\u00a0";
    private static final NumberFormat RUPEE_NUMBER = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-PK"));

    static {
        RUPEE_NUMBER.setMinimumFractionDigits(2);
        RUPEE_NUMBER.setMaximumFractionDigits(2);
    }

    enum Category {
        HOUSING("Housing & bills", 0xffd7f88b, 170000, false, "home"),
        FOOD("Food & groceries", 0xff83cfaa, 65000, false, "basket"),
        SHOPPING("Shopping", 0xff609a82, 40000, false, "bag"),
        TRANSPORT("Transport", 0xffb0a9e6, 26000, false, "transport"),
        SUBSCRIPTIONS("Subscriptions", 0xffe9bb88, 12000, false, "play"),
        OTHER("Other", 0xffadbda7, 15000, false, "dots"),
        SALARY("Salary", 0xffb8ea96, 0, true, "work"),
        FREELANCE("Freelance", 0xff83cfaa, 0, true, "work"),
        OTHER_INCOME("Other income", 0xffa8c5aa, 0, true, "in");

        final String label;
        final int color;
        final long demoLimit;
        final boolean income;
        final String icon;

        Category(String label, int color, long demoLimit, boolean income, String icon) {
            this.label = label;
            this.color = color;
            this.demoLimit = demoLimit;
            this.income = income;
            this.icon = icon;
        }

        @Override public String toString() { return label; }
    }

    enum Account {
        CHECKING("Everyday checking", 0xffd7f88b, 586523, "wallet"),
        SAVINGS("High-yield savings", 0xff83cfaa, 1048320, "bank"),
        CASH("Cash wallet", 0xffb0a9e6, 12000, "cash");

        final String label;
        final int color;
        final long demoOpening;
        final String icon;

        Account(String label, int color, long demoOpening, String icon) {
            this.label = label;
            this.color = color;
            this.demoOpening = demoOpening;
            this.icon = icon;
        }

        @Override public String toString() { return label; }
    }

    static final class Entry {
        final String id;
        final String description;
        final LocalDate date;
        final long cents;
        final Category category;
        final Account account;
        final boolean demo;

        Entry(String id, String description, LocalDate date, long cents, Category category, Account account, boolean demo) {
            this.id = id;
            this.description = description;
            this.date = date;
            this.cents = cents;
            this.category = category;
            this.account = account;
            this.demo = demo;
        }

        static Entry create(Entry previous, String description, LocalDate date, long cents, Category category, Account account) {
            String id = previous == null ? UUID.randomUUID().toString() : previous.id;
            return new Entry(id, description, date, cents, category, account, previous != null && previous.demo);
        }
    }

    static final class Totals {
        long income;
        long expenses;

        void add(Entry entry) {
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
    final boolean demo;

    Ledger(List<Entry> entries, Map<String, Long> limits, boolean demo) {
        this.entries = entries;
        this.limits = limits;
        this.demo = demo;
    }

    static String money(long cents) {
        return (cents < 0 ? "−" : "") + RUPEE_MARK + RUPEE_NUMBER.format(BigDecimal.valueOf(cents, 2).abs());
    }

    static long cents(String input) {
        String value = input.trim();
        if (!AMOUNT.matcher(value).matches()) throw new IllegalArgumentException("Use up to two decimal places.");
        return new BigDecimal(value).movePointRight(2).longValueExact();
    }

    static List<Category> categories(boolean income) {
        List<Category> result = new ArrayList<>();
        for (Category category : Category.values()) {
            if (category.income == income) result.add(category);
        }
        return result;
    }

    static String limitKey(YearMonth month, Category category) {
        return month + "/" + category.name();
    }

    Ledger withEntry(Entry entry) {
        List<Entry> result = new ArrayList<>(entries);
        result.removeIf(previous -> previous.id.equals(entry.id));
        result.add(0, entry);
        return new Ledger(result, limits, demo);
    }

    Ledger withoutEntry(String id) {
        List<Entry> result = new ArrayList<>(entries);
        result.removeIf(entry -> entry.id.equals(id));
        return new Ledger(result, limits, demo);
    }

    Ledger withLimit(YearMonth month, Category category, long cents) {
        Map<String, Long> updated = new HashMap<>(limits);
        updated.put(limitKey(month, category), cents);
        return new Ledger(entries, updated, demo);
    }

    Ledger withoutDemo() {
        List<Entry> result = new ArrayList<>(entries);
        result.removeIf(entry -> entry.demo);
        return new Ledger(result, limits, false);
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
        long cents = demo ? account.demoOpening : 0;
        for (Entry entry : entries) {
            if (entry.account == account && !entry.date.isAfter(through)) {
                cents += entry.category.income ? entry.cents : -entry.cents;
            }
        }
        return cents;
    }

    long balance(LocalDate through) {
        long cents = 0;
        for (Account account : Account.values()) cents += balance(account, through);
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
            if (entry.category == category && YearMonth.from(entry.date).equals(month)) result += entry.cents;
        }
        return result;
    }

    long limit(YearMonth month, Category category) {
        return limits.getOrDefault(limitKey(month, category), demo ? category.demoLimit : 0L);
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
        for (Category category : Category.values()) {
            if (!category.income) limit += limit(month, category);
        }
        return new Budget(totals(month.atDay(1), month.atEndOfMonth()).expenses, limit);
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

    static Ledger sample(LocalDate today) {
        YearMonth active = YearMonth.from(today);
        List<Entry> entries = new ArrayList<>();
        for (int offset = -3; offset <= 0; offset++) {
            YearMonth month = active.plusMonths(offset);
            addDemo(entries, today, month, 1, "Monthly rent", Category.HOUSING, 129500);
            addDemo(entries, today, month, 2, "Studio North payroll", Category.SALARY, 245000);
            addDemo(entries, today, month, 5, "City Market", Category.FOOD, 12756 + offset * 400);
            addDemo(entries, today, month, 7, "Internet & utilities", Category.HOUSING, 14285);
            addDemo(entries, today, month, 9, "Transit pass", Category.TRANSPORT, 6750);
            addDemo(entries, today, month, 11, "Studio project", Category.FREELANCE, 68000);
            addDemo(entries, today, month, 13, "Patagonia", Category.SHOPPING, 12900 + offset * 500);
            addDemo(entries, today, month, 16, "Studio North payroll", Category.SALARY, 245000);
            addDemo(entries, today, month, 18, "Corner Café", Category.FOOD, 2375);
            addDemo(entries, today, month, 21, "City Market", Category.FOOD, 11960);
            addDemo(entries, today, month, 22, "Spotify Premium", Category.SUBSCRIPTIONS, 1199);
            addDemo(entries, today, month, 23, "Lyft ride", Category.TRANSPORT, 2460);
            addDemo(entries, today, month, 24, "Freelance payout", Category.FREELANCE, 42000);
            addDemo(entries, today, month, 25, "Neighborhood Market", Category.FOOD, 7184);
            addDemo(entries, today, month, 26, "Muji", Category.SHOPPING, 5200);
            addDemo(entries, today, month, 27, "Weekend dinner", Category.FOOD, 6850);
        }
        return new Ledger(entries, new HashMap<>(), true);
    }

    private static void addDemo(List<Entry> entries, LocalDate today, YearMonth month, int day,
                                String description, Category category, long amount) {
        LocalDate date = month.atDay(day);
        if (date.isAfter(today)) return;
        Account account = category == Category.FREELANCE ? Account.SAVINGS : Account.CHECKING;
        entries.add(new Entry("demo-" + date, description, date, amount, category, account, true));
    }
}
