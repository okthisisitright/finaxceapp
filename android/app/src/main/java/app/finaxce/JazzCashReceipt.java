package app.finaxce;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class JazzCashReceipt {
    enum Direction { SENT, RECEIVED }

    private static final Pattern BRAND = Pattern.compile("jazz[\\s-]*cash", Pattern.CASE_INSENSITIVE);
    private static final Pattern REJECTED = Pattern.compile(
            "\\b(?:failed|unsuccessful|declined|reversed|refunded|cancelled|canceled|pending|unsuccessfully)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CONFIRMED = Pattern.compile(
            "\\b(?:success(?:ful|fully)?|completed|you (?:have )?(?:received|sent)|payment received|money received|money sent)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SUCCESS_HEADING = receiptLine("transaction successful");
    private static final Pattern PACKAGE_HEADING = receiptLine("package purchased");
    private static final Pattern JAZZ = receiptLine("jazz");
    private static final Pattern FOOTER = receiptLine("securely sent via\\b[^\\n]*");
    private static final Pattern FEE = receiptLine("transaction fee\\b[^\\n]*");
    private static final Pattern TRANSFER_CUE = Pattern.compile("(?i)^(?:transferred to|received from)\\b.*$");
    private static final Pattern TID = Pattern.compile(
            "(?im)^[ \\t]*(?:tid|transaction[ \\t]+(?:id|reference(?:[ \\t]+(?:no\\.?|number))?)|reference[ \\t]+(?:no\\.?|number))"
                    + "[ \\t:#-]*(?:\\n[ \\t]*)?([0-9][0-9 \\t-]{6,30}[0-9])[ \\t]*$");
    private static final Pattern AMOUNT = Pattern.compile(
            "(?i)^(?:(?:transfer|transaction|payment)\\s+)?amount(?:\\s+(?:sent|paid|received|transferred))?\\s*[:=-]?\\s*(.*)$");
    private static final String CURRENCY = "(?:PKR|Rs\\.?|₨)";
    private static final String WHOLE = "(?:[0-9]{1,7}|[0-9]{1,3}(?:\\s*,\\s*[0-9]{3}){1,2}"
            + "|[0-9]{1,2}(?:\\s*,\\s*[0-9]{2})+\\s*,\\s*[0-9]{3})";
    private static final Pattern NUMBER = Pattern.compile("(?i)^(?:" + CURRENCY + "\\s*)?(" + WHOLE
            + "(?:\\s*[.·]\\s*[0-9]{1,2})?)(?:\\s*" + CURRENCY + ")?$");
    private static final Pattern CURRENCY_NUMBER = Pattern.compile("(?i)^" + CURRENCY + "(?=\\s|[0-9])");
    private static final Pattern NUMERIC_DATE = Pattern.compile(
            "\\b(?:(20[0-9]{2})[-/.]([0-9]{1,2})[-/.]([0-9]{1,2})|([0-9]{1,2})[-/.]([0-9]{1,2})[-/.](20[0-9]{2}))\\b");
    private static final String MONTH = "(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|"
            + "Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)";
    private static final Pattern WORD_DATE = Pattern.compile("(?i)\\b(?:(\\d{1,2})[ -]+(" + MONTH
            + ")[, -]+(20[0-9]{2})|(" + MONTH + ")[ -]+(\\d{1,2})[, -]+(20[0-9]{2}))\\b");
    private static final DateTimeFormatter MONTH_NUMBER = new DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("MMM").toFormatter(Locale.ENGLISH);
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?92[ .-]*|0)[ .-]*3(?:[ .-]*[0-9]){9}(?![0-9])");
    private static final Pattern MASK = Pattern.compile("(?i)[x*•●][x*•● .-]{2,}([0-9]{4})(?![0-9])");

    final String reference;
    final Long cents;
    final LocalDate date;
    final Direction direction;
    final boolean confirmed;

    private JazzCashReceipt(String reference, Long cents, LocalDate date, Direction direction, boolean confirmed) {
        this.reference = reference;
        this.cents = cents;
        this.date = date;
        this.direction = direction;
        this.confirmed = confirmed;
    }

    boolean canPost() {
        return confirmed && reference != null && cents != null && date != null && direction != null;
    }

    static JazzCashReceipt parse(String text, String wallet, LocalDate today) {
        String normalized = normalize(text);
        if (REJECTED.matcher(normalized).find()) return null;
        boolean branded = BRAND.matcher(normalized).find();
        boolean packagePurchase = SUCCESS_HEADING.matcher(normalized).find() && PACKAGE_HEADING.matcher(normalized).find()
                && FEE.matcher(normalized).find() && (branded
                || JAZZ.matcher(normalized).find() && FOOTER.matcher(normalized).find());
        if (!branded && !packagePurchase) return null;
        Set<String> references = new HashSet<>();
        Matcher ids = TID.matcher(normalized);
        while (ids.find()) {
            String id = ids.group(1).replaceAll("[ \\t-]", "");
            if (id.length() >= 8 && id.length() <= 24) references.add(id);
        }

        String[] lines = normalized.split("\\n");
        Set<Long> amounts = new HashSet<>();
        boolean labelledAmount = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (i + 1 < lines.length && CURRENCY_NUMBER.matcher(line).find()
                    && TRANSFER_CUE.matcher(lines[i + 1].trim()).matches()) {
                Long headline = money(line);
                if (headline != null) amounts.add(headline);
            }
            Matcher label = AMOUNT.matcher(line);
            if (!label.matches()) continue;
            labelledAmount = true;
            String value = label.group(1).trim();
            if (!value.isEmpty()) {
                Long amount = money(value);
                if (amount != null) amounts.add(amount);
                continue;
            }
            Long next = i + 1 < lines.length ? money(lines[i + 1].trim()) : null;
            if (next != null) amounts.add(next);
            else if (i > 0 && CURRENCY_NUMBER.matcher(lines[i - 1]).find()) {
                Long above = money(lines[i - 1].trim());
                if (above != null) amounts.add(above);
            }
        }

        boolean confirmed = CONFIRMED.matcher(normalized).find();
        String reference = only(references);
        if (!branded && (!labelledAmount || reference == null)) return null;
        if (reference == null && amounts.isEmpty()) return null;
        if (!confirmed && reference == null) return null;
        return new JazzCashReceipt(reference, only(amounts), date(normalized, today),
                direction(lines, wallet, packagePurchase), confirmed);
    }

    private static Long money(String text) {
        Matcher matcher = NUMBER.matcher(text);
        if (!matcher.matches()) return null;
        try {
            long result = Ledger.cents(matcher.group(1).replaceAll("[,\\s]", "").replace('·', '.'));
            return result > 0 ? result : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static LocalDate date(String text, LocalDate today) {
        Set<LocalDate> dates = new HashSet<>();
        Matcher numeric = NUMERIC_DATE.matcher(text);
        while (numeric.find()) {
            if (numeric.group(1) != null) {
                addDate(dates, numeric.group(1), Integer.parseInt(numeric.group(2)), numeric.group(3), today);
            } else {
                addDate(dates, numeric.group(6), Integer.parseInt(numeric.group(5)), numeric.group(4), today);
            }
        }
        Matcher written = WORD_DATE.matcher(text);
        while (written.find()) {
            boolean dayFirst = written.group(1) != null;
            String month = written.group(dayFirst ? 2 : 4).substring(0, 3);
            try {
                int number = MONTH_NUMBER.parse(month).get(java.time.temporal.ChronoField.MONTH_OF_YEAR);
                addDate(dates, written.group(dayFirst ? 3 : 6), number, written.group(dayFirst ? 1 : 5), today);
            } catch (DateTimeParseException ignored) {
                // A malformed OCR date can still be reviewed.
            }
        }
        return only(dates);
    }

    private static void addDate(Set<LocalDate> dates, String year, int month, String day, LocalDate today) {
        try {
            LocalDate value = LocalDate.of(Integer.parseInt(year), month, Integer.parseInt(day));
            if (!value.isAfter(today)) dates.add(value);
        } catch (java.time.DateTimeException ignored) {
            // Discard invalid calendar dates from OCR.
        }
    }

    private static Direction direction(String[] lines, String wallet, boolean packagePurchase) {
        boolean saidSent = false;
        boolean saidReceived = false;
        boolean ownsSender = false;
        boolean ownsRecipient = false;
        boolean mixedParties = false;
        Direction section = null;
        int sectionEnds = -1;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim().toLowerCase(Locale.ROOT);
            saidSent |= line.matches("(?:you (?:have )?sent|(?:money|payment|funds) sent)(?:\\b.*)?");
            saidReceived |= line.matches("(?:you (?:have )?received|(?:money|payment|funds) received)(?:\\b.*)?");
            if (line.matches(".*\\b(?:sender|from)\\b.*\\b(?:receiver|recipient|beneficiary|to)\\b.*")
                    || line.matches(".*\\b(?:receiver|recipient|beneficiary|to)\\b.*\\b(?:sender|from)\\b.*")) {
                mixedParties = true;
                section = null;
                continue;
            }
            if (line.matches("(?:(?:sender|from)(?:\\s+details|\\s*\\(from\\))*)(?:[ :].*|)")
                    || line.matches("received from(?:\\b.*)?")) {
                section = Direction.SENT;
                sectionEnds = i + 5;
            } else if (line.matches("(?:(?:receiver|recipient|beneficiary|to)(?:\\s+details|\\s*\\(to\\))*)(?:[ :].*|)")
                    || TRANSFER_CUE.matcher(line).matches()) {
                section = Direction.RECEIVED;
                sectionEnds = i + 5;
            } else if (line.matches("(?:tid|transaction fee|transaction amount|securely sent via)\\b.*")) {
                section = null;
            }
            if (wallet.isEmpty() || i > sectionEnds || !matchesWallet(line, wallet)) continue;
            ownsSender |= section == Direction.SENT;
            ownsRecipient |= section == Direction.RECEIVED;
        }
        if (packagePurchase) return saidReceived ? null : Direction.SENT;
        if (mixedParties) {
            ownsSender = false;
            ownsRecipient = false;
        }
        if (ownsSender && ownsRecipient || saidSent && saidReceived) return null;
        Direction explicit = saidSent ? Direction.SENT : saidReceived ? Direction.RECEIVED : null;
        Direction byWallet = ownsSender ? Direction.SENT : ownsRecipient ? Direction.RECEIVED : null;
        if (byWallet != null && explicit != null && byWallet != explicit) return null;
        return byWallet == null ? explicit : byWallet;
    }

    private static boolean matchesWallet(String line, String wallet) {
        Matcher phones = PHONE.matcher(line);
        while (phones.find()) {
            String found = walletNumber(phones.group());
            if (!found.isEmpty() && (wallet.length() == 4 ? found.endsWith(wallet) : found.equals(wallet))) return true;
        }
        Matcher masked = MASK.matcher(line);
        return masked.find() && wallet.endsWith(masked.group(1));
    }

    static String walletNumber(String input) {
        String digits = normalize(input).replaceAll("[^0-9]", "");
        if (digits.length() == 4) return digits;
        if (digits.matches("03[0-9]{9}")) return digits.substring(1);
        if (digits.matches("923[0-9]{9}")) return digits.substring(2);
        return digits.matches("3[0-9]{9}") ? digits : "";
    }

    private static String normalize(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int digit = Character.digit(ch, 10);
            if (digit < 0) digit = "⁰¹²³⁴⁵⁶⁷⁸⁹".indexOf(ch);
            if (digit >= 0) result.append((char) ('0' + digit));
            else if (ch != '\r') result.append(Character.isSpaceChar(ch) && ch != '\n' ? ' ' : ch);
        }
        return result.toString();
    }

    private static Pattern receiptLine(String pattern) {
        return Pattern.compile("(?im)^[ \\t]*" + pattern + "[ \\t]*$");
    }

    private static <T> T only(Set<T> values) {
        return values.size() == 1 ? values.iterator().next() : null;
    }
}
