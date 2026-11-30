package app.finaxce;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

final class ReceiptRows {
    private static final Pattern CURRENCY = Pattern.compile("(?i)(?:PKR|Rs\\.?|₨)");
    private static final Pattern WHOLE_AMOUNT = Pattern.compile("(?i)(?:" + CURRENCY.pattern()
            + "\\s*)?[0-9]+(?:\\s*,\\s*[0-9]{3})*");
    private static final Pattern FRACTION = Pattern.compile("[.·]?\\s*([0-9⁰¹²³⁴⁵⁶⁷⁸⁹]{2})");

    private ReceiptRows() {}

    static final class Line {
        final String text;
        final int left;
        final int top;
        final int right;
        final int bottom;

        Line(String text, int left, int top, int right, int bottom) {
            this.text = text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        int height() {
            return bottom - top;
        }

        int middle() {
            return top + height() / 2;
        }
    }

    static String read(List<Line> lines) {
        List<Line> ordered = new ArrayList<>(lines);
        ordered.sort(Comparator.comparingInt(Line::middle).thenComparingInt(line -> line.left));
        StringBuilder text = new StringBuilder();
        List<Line> row = new ArrayList<>();
        Line anchor = null;
        for (Line line : ordered) {
            if (anchor != null && !sameRow(anchor, line)) {
                appendRow(text, row);
                row.clear();
                anchor = null;
            }
            row.add(line);
            if (anchor == null || line.height() > anchor.height()) anchor = line;
        }
        appendRow(text, row);
        return text.toString();
    }

    private static boolean sameRow(Line first, Line second) {
        int overlap = Math.min(first.bottom, second.bottom) - Math.max(first.top, second.top);
        return overlap > 0 && overlap * 2 >= Math.min(first.height(), second.height());
    }

    private static void appendRow(StringBuilder text, List<Line> row) {
        if (row.isEmpty()) return;
        if (text.length() > 0) text.append('\n');
        row.sort(Comparator.comparingInt(line -> line.left));
        StringBuilder words = new StringBuilder();
        Line previous = null;
        for (Line line : row) {
            String piece = line.text.trim();
            if (piece.isEmpty()) continue;
            String prefix = words.toString();
            String cents = previous == null ? null : raisedCents(prefix, previous, line);
            if (cents != null) {
                words.append('.').append(cents);
            } else {
                if (words.length() > 0) words.append(' ');
                words.append(piece);
            }
            previous = line;
        }
        text.append(words);
    }

    private static String raisedCents(String prefix, Line amount, Line fraction) {
        // The large amount on some receipts prints paisa as a smaller, raised fragment.
        if (fraction.height() * 4 >= amount.height() * 3 || fraction.middle() >= amount.middle()
                || fraction.left < amount.right - amount.height() / 5
                || fraction.left - amount.right > amount.height()
                || !CURRENCY.matcher(prefix).find() || !WHOLE_AMOUNT.matcher(prefix).matches()) return null;
        java.util.regex.Matcher match = FRACTION.matcher(fraction.text.trim());
        return match.matches() ? match.group(1) : null;
    }
}
