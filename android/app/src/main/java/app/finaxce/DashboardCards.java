package app.finaxce;

import android.animation.ValueAnimator;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class DashboardCards {
    private final UiKit ui;
    private final Appearance theme;
    private final HeroArt.Pictures pictures;
    private final Ledger ledger;
    private final YearMonth month;
    private final LocalDate today;
    private final boolean showBalance;

    DashboardCards(UiKit ui, HeroArt.Pictures pictures, Ledger ledger, YearMonth month, LocalDate today, boolean showBalance) {
        this.ui = ui;
        this.theme = ui.theme;
        this.pictures = pictures;
        this.ledger = ledger;
        this.month = month;
        this.today = today;
        this.showBalance = showBalance;
    }

    View balance(View brand, int minHeight, Runnable toggleBalance) {
        FrameLayout card = new FrameLayout(ui.context);
        card.setBackground(ui.block(theme.heroBase, theme.heroBase, 29));
        card.setClipToOutline(true);
        card.addView(new HeroArt(ui.context, theme, pictures), new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout layer = ui.column();
        layer.setPadding(ui.dp(19), ui.dp(12), ui.dp(19), ui.dp(17));
        layer.setMinimumHeight(minHeight);
        layer.addView(brand, new LinearLayout.LayoutParams(MATCH, WRAP));

        if (!month.equals(YearMonth.from(today))) {
            TextView period = ui.text(month.format(Ledger.MONTH), 13, theme.heroMuted, true);
            period.setPadding(ui.dp(9), ui.dp(6), ui.dp(9), ui.dp(6));
            period.setBackground(ui.block(Appearance.alpha(theme.heroBase, 224), Appearance.alpha(theme.heroMuted, 63), 20));
            ui.addBelow(layer, period, WRAP, WRAP, 13);
        }
        layer.addView(new View(ui.context), new LinearLayout.LayoutParams(1, ui.dp(12), 1f));
        LinearLayout balanceLabel = ui.row();
        TextView label = ui.text("Total balance", 15, theme.heroInk, true);
        ui.markHeading(label);
        balanceLabel.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        int heroControl = Appearance.alpha(theme.heroBase, theme == Appearance.DAYBREAK ? 200 : 208);
        FrameLayout eye = ui.tile(showBalance ? "eye" : "eye-off", theme.heroInk, heroControl, 48, 16);
        eye.setContentDescription(showBalance ? "Hide balance" : "Show balance");
        eye.setBackground(ui.touch(heroControl, heroControl, 16));
        eye.setFocusable(true);
        eye.setOnClickListener(view -> toggleBalance.run());
        Motion.press(eye);
        balanceLabel.addView(eye, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        layer.addView(balanceLabel);

        long balance = ledger.balance(month.atEndOfMonth());
        long previous = ledger.balance(month.minusMonths(1).atEndOfMonth());
        TextView amount = ui.text("", theme.serifBalance ? 66 : 55, theme.heroInk, false);
        if (theme.serifBalance) amount.setTypeface(ui.type.display);
        amount.setLetterSpacing(theme.serifBalance ? -.026f : -.06f);
        amount.setMaxLines(1);
        amount.setAutoSizeTextTypeUniformWithConfiguration(18, theme.serifBalance ? 66 : 55, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        if (showBalance) {
            String formatted = Ledger.money(balance);
            SpannableString largeValue = new SpannableString(formatted);
            int fraction = formatted.lastIndexOf('.');
            if (fraction >= 0) largeValue.setSpan(new RelativeSizeSpan(.71f), fraction, formatted.length(),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            amount.setText(largeValue);
        } else {
            amount.setText("••••••");
            amount.setContentDescription("Balance hidden");
        }
        ui.addBelow(layer, amount, MATCH, Math.max(ui.dp(70), Math.round(ui.sp(66) * 1.05f)), 1);

        LinearLayout context = ui.row();
        if (showBalance && previous != 0) {
            double change = (balance - previous) * 100d / Math.abs(previous);
            int status = change < 0
                    ? (theme == Appearance.DAYBREAK ? theme.danger : 0xffffafa6)
                    : theme.heroAccent;
            TextView comparison = ui.text(String.format(Locale.US, "%+.1f%%", change), 13, status, true);
            comparison.setPadding(ui.dp(8), ui.dp(5), ui.dp(8), ui.dp(5));
            int fill = Appearance.mix(theme.heroBase, status, theme == Appearance.DAYBREAK ? .08f : .18f);
            comparison.setBackground(ui.block(fill, fill, 40));
            context.addView(comparison);
            ui.addSpaced(context, ui.text("vs. last month", 13, theme.heroMuted, false), WRAP, WRAP, 7);
        } else if (showBalance) {
            context.addView(ui.text("USD", 13, theme.heroMuted, true));
        }
        ui.addBelow(layer, context, MATCH, WRAP, 3);
        layer.addView(new View(ui.context), new LinearLayout.LayoutParams(1, ui.dp(12), 1f));

        Ledger.Totals amounts = ledger.totals(month.atDay(1), month.atEndOfMonth());
        View income = metric("Income", amounts.income, theme.heroAccent, "in");
        View expenses = metric("Expenses", amounts.expenses, theme.heroPositive, "out");
        LinearLayout metrics;
        if (largeText()) {
            metrics = ui.column();
            metrics.addView(income, new LinearLayout.LayoutParams(MATCH, WRAP));
            ui.addBelow(metrics, expenses, MATCH, WRAP, 8);
        } else {
            metrics = ui.row();
            metrics.addView(income, ui.weighted(0));
            metrics.addView(expenses, ui.weighted(9));
        }
        ui.addBelow(layer, metrics, MATCH, WRAP, 7);
        card.addView(layer, new FrameLayout.LayoutParams(MATCH, WRAP));
        return card;
    }

    private boolean largeText() {
        return ui.context.getResources().getConfiguration().fontScale >= 1.35f;
    }

    private View metric(String label, long cents, int color, String icon) {
        int base = theme == Appearance.DAYBREAK ? 0xfffafed9 : theme.heroBase;
        int fill = Appearance.alpha(base, theme == Appearance.DAYBREAK ? 224 : 218);
        int stroke = Appearance.mix(base, theme.heroMuted, .22f);
        LinearLayout metric = ui.row();
        metric.setPadding(ui.dp(8), ui.dp(9), ui.dp(8), ui.dp(9));
        metric.setBackground(ui.block(fill, stroke, 15));
        int tint = Appearance.mix(base, color, .22f);
        metric.addView(ui.tile(icon, color, tint, 31, 10), new LinearLayout.LayoutParams(ui.dp(31), ui.dp(31)));
        LinearLayout values = ui.column();
        values.addView(ui.text(label, 12, theme.heroMuted, false));
        TextView money = ui.text(showBalance ? Ledger.money(cents) : "••••", 16, theme.heroInk, true);
        money.setMaxLines(1);
        money.setAutoSizeTextTypeUniformWithConfiguration(10, 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        ui.addBelow(values, money, MATCH, Math.max(ui.dp(23), Math.round(ui.sp(17) * 1.22f)), 2);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, WRAP, 1f);
        space.setMarginStart(ui.dp(7));
        metric.addView(values, space);
        return metric;
    }

    View cashFlow(String range, Consumer<String> selectRange) {
        LinearLayout card = ui.card();
        LinearLayout heading = ui.sectionHeader("Cash flow");
        FrameLayout plot = new FrameLayout(ui.context);
        plot.addView(flowView(range), plotLayout());

        LinearLayout selector = ui.row();
        selector.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        selector.setBackground(ui.block(theme.background, theme.line, 14));
        for (String period : new String[] {"7D", "1M", "3M"}) {
            Button chip = ui.button(period, theme.muted, theme.background, theme.background, 48);
            styleRange(chip, period.equals(range));
            chip.setTextSize(12);
            chip.setPadding(0, 0, 0, 0);
            chip.setOnClickListener(view -> {
                if (chip.isSelected()) return;
                selectRange.accept(period);
                for (int index = 0; index < selector.getChildCount(); index++) {
                    Button child = (Button) selector.getChildAt(index);
                    styleRange(child, child == chip);
                }
                swapPlot(plot, period);
            });
            selector.addView(chip, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        }
        if (largeText()) {
            card.addView(heading, new LinearLayout.LayoutParams(MATCH, WRAP));
            ui.addBelow(card, selector, WRAP, WRAP, 8);
        } else {
            heading.addView(selector);
            card.addView(heading, new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        LinearLayout legend = ui.row();
        legend.addView(ui.legendItem("Income", theme.action));
        ui.addSpaced(legend, ui.legendItem("Expenses", theme.expenseLine()), WRAP, WRAP, 15);
        ui.addBelow(card, legend, MATCH, WRAP, 10);
        ui.addBelow(card, plot, MATCH, ui.dp(151), 9);
        return card;
    }

    private void styleRange(Button chip, boolean selected) {
        int fill = selected ? theme.raised : theme.background;
        chip.setSelected(selected);
        chip.setTextColor(selected ? theme.action : theme.muted);
        chip.setBackground(ui.touch(fill, fill, 10));
    }

    private View flowView(String range) {
        return new Art.Flow(ui.context, ledger.flow(month, range, today), theme, ui.type.regular);
    }

    private FrameLayout.LayoutParams plotLayout() {
        return new FrameLayout.LayoutParams(MATCH, ui.dp(151));
    }

    private void swapPlot(FrameLayout plot, String range) {
        while (plot.getChildCount() > 1) {
            View obsolete = plot.getChildAt(0);
            obsolete.animate().cancel();
            plot.removeView(obsolete);
        }
        View outgoing = plot.getChildAt(0);
        View incoming = flowView(range);
        if (!ValueAnimator.areAnimatorsEnabled()) {
            plot.removeAllViews();
            plot.addView(incoming, plotLayout());
        } else {
            outgoing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            plot.addView(incoming, plotLayout());
            Motion.chart(outgoing, incoming);
        }
    }

    View spending() {
        LinearLayout box = ui.card();
        box.addView(ui.sectionHeader("Spending breakdown"));
        List<Ledger.Category> categories = Ledger.categories(false);
        categories.sort(Comparator.comparingLong((Ledger.Category category) -> ledger.spent(month, category)).reversed());
        categories.removeIf(category -> ledger.spent(month, category) == 0);
        if (categories.isEmpty()) {
            ui.addBelow(box, ui.text("No expenses this month.", 15, theme.muted, false), MATCH, WRAP, 13);
            return box;
        }

        long[] values = new long[categories.size()];
        int[] colors = new int[categories.size()];
        long total = 0;
        for (int index = 0; index < categories.size(); index++) {
            Ledger.Category category = categories.get(index);
            values[index] = ledger.spent(month, category);
            colors[index] = theme.swatch(category.color);
            total += values[index];
        }

        FrameLayout ring = new FrameLayout(ui.context);
        ring.addView(new Art.Ring(ui.context, values, colors, total), new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout center = ui.column();
        center.setGravity(Gravity.CENTER);
        center.addView(ui.text("Total spent", 12, theme.muted, false), new LinearLayout.LayoutParams(WRAP, WRAP));
        TextView amount = ui.text(Ledger.money(total), 20, theme.ink, true);
        amount.setLetterSpacing(-.04f);
        ui.addBelow(center, amount, WRAP, WRAP, 3);
        ring.addView(center, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout.LayoutParams ringParams = new LinearLayout.LayoutParams(ui.dp(151), ui.dp(151));
        ringParams.gravity = Gravity.CENTER_HORIZONTAL;
        ringParams.topMargin = ui.dp(16);
        ringParams.bottomMargin = ui.dp(14);
        box.addView(ring, ringParams);

        for (int index = 0; index < categories.size(); index++) {
            LinearLayout key = ui.row();
            key.addView(ui.legendItem(categories.get(index).label, colors[index]), new LinearLayout.LayoutParams(0, WRAP, 1f));
            key.addView(ui.text(Ledger.money(values[index]), 14, theme.ink, true));
            ui.addBelow(box, key, MATCH, WRAP, 10);
        }
        return box;
    }
}
