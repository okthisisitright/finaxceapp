package app.finaxce;

import android.animation.ValueAnimator;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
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

    View balance(View brand, int minHeight, Consumer<Boolean> rememberVisibility) {
        boolean illustratedPortrait = theme == Appearance.MYSTERY;
        FrameLayout card = new FrameLayout(ui.context);
        card.setBackground(ui.block(theme.heroBase, illustratedPortrait ? 36 : 29));
        card.setClipToOutline(true);
        View artwork = ThemeGallery.hasArtwork(theme)
                ? pictures.gallery.plate(ui.context, theme, ThemeGallery.Scene.HERO)
                : new HeroArt(ui.context, theme, pictures);
        card.addView(artwork, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout layer = ui.column();
        layer.setPadding(ui.dp(19), ui.dp(12), ui.dp(19), ui.dp(17));
        layer.setMinimumHeight(minHeight);
        layer.addView(brand, new LinearLayout.LayoutParams(MATCH, WRAP));

        if (!month.equals(YearMonth.from(today))) {
            TextView period = ui.text(month.format(Ledger.MONTH), 13, theme.heroMuted, true);
            period.setPadding(ui.dp(9), ui.dp(6), ui.dp(9), ui.dp(6));
            period.setBackground(ui.block(Appearance.alpha(theme.heroBase, 224), 20));
            ui.addBelow(layer, period, WRAP, WRAP, 13);
        }
        layer.addView(new View(ui.context), new LinearLayout.LayoutParams(1, ui.dp(12), illustratedPortrait ? 1.4f : 1f));
        TextView label = ui.text("Total balance", 15, theme.heroInk, true);
        ui.markHeading(label);
        layer.addView(label, new LinearLayout.LayoutParams(MATCH, WRAP));

        Privacy privacy = new Privacy(showBalance);
        long balance = ledger.balance(month.atEndOfMonth());
        long previous = ledger.balance(month.minusMonths(1).atEndOfMonth());
        int largeSize = illustratedPortrait ? 72 : theme.serifBalance ? 66 : 55;
        TextView amount = balanceValue(largeSize);
        String formatted = Ledger.money(balance);
        SpannableString largeValue = new SpannableString(formatted);
        int prefix = formatted.indexOf('\u00a0');
        if (prefix >= 0) largeValue.setSpan(new RelativeSizeSpan(.54f), 0, prefix,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        int fraction = formatted.lastIndexOf('.');
        if (fraction >= 0) largeValue.setSpan(new RelativeSizeSpan(.71f), fraction, formatted.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        amount.setText(largeValue);
        TextView mask = balanceValue(largeSize);
        mask.setTypeface(ui.type.medium);
        mask.setTextSize(largeSize * .58f);
        mask.setAutoSizeTextTypeUniformWithConfiguration(18, Math.round(largeSize * .58f), 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        mask.setText("••••••");
        mask.setContentDescription("Balance hidden");
        ui.addBelow(layer, privacy.field(amount, mask), MATCH,
                Math.max(ui.dp(70), Math.round(ui.sp(illustratedPortrait ? 72 : 66) * 1.05f)), 5);

        LinearLayout context = ui.row();
        if (previous != 0) {
            double change = (balance - previous) * 100d / Math.abs(previous);
            int status = change < 0
                    ? (theme == Appearance.DAYBREAK ? theme.danger : 0xffffafa6)
                    : theme.heroAccent;
            TextView comparison = ui.text(String.format(Locale.US, "%+.1f%%", change), 13, status, true);
            comparison.setPadding(ui.dp(8), ui.dp(5), ui.dp(8), ui.dp(5));
            int fill = Appearance.mix(theme.heroBase, status, theme == Appearance.DAYBREAK ? .08f : .18f);
            comparison.setBackground(ui.block(fill, 40));
            context.addView(comparison);
            ui.addSpaced(context, ui.text("vs. last month", 13, theme.heroMuted, false), WRAP, WRAP, 7);
        } else {
            context.addView(ui.text(Ledger.CURRENCY_CODE, 13, theme.heroMuted, true));
        }
        ui.addBelow(layer, privacy.field(context, null), MATCH, WRAP, 3);
        layer.addView(new View(ui.context), new LinearLayout.LayoutParams(1, ui.dp(12), 1f));

        Ledger.Totals amounts = ledger.totals(month.atDay(1), month.atEndOfMonth());
        View income = metric("Income", amounts.income, theme.heroAccent, "in", privacy);
        View expenses = metric("Expenses", amounts.expenses, theme.heroPositive, "out", privacy);
        int fill = tileFill();
        FrameLayout eye = new FrameLayout(ui.context);
        eye.setMinimumHeight(ui.dp(49));
        eye.setBackground(ui.touch(fill, 15));
        Art.Icon visible = new Art.Icon(ui.context, "eye", theme.heroInk);
        Art.Icon hidden = new Art.Icon(ui.context, "eye-off", theme.heroInk);
        eye.addView(privacy.field(visible, hidden), new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
        eye.setContentDescription(privacy.action());
        eye.setFocusable(true);
        eye.setOnClickListener(view -> {
            privacy.toggle();
            eye.setContentDescription(privacy.action());
            rememberVisibility.accept(privacy.revealed);
        });
        Motion.press(eye);

        LinearLayout metrics;
        if (largeText()) {
            metrics = ui.column();
            metrics.addView(income, new LinearLayout.LayoutParams(MATCH, WRAP));
            ui.addBelow(metrics, expenses, MATCH, WRAP, 8);
            ui.addBelow(metrics, eye, MATCH, ui.dp(49), 8);
        } else {
            metrics = ui.row();
            metrics.addView(income, ui.weighted(0));
            metrics.addView(expenses, ui.weighted(7));
            ui.addSpaced(metrics, eye, ui.dp(52), MATCH, 7);
        }
        if (illustratedPortrait) {
            metrics.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5));
            metrics.setBackground(ui.block(Appearance.alpha(0xff512745, 188), 21));
        }
        ui.addBelow(layer, metrics, MATCH, WRAP, 7);
        card.addView(layer, new FrameLayout.LayoutParams(MATCH, WRAP));
        return card;
    }

    private TextView balanceValue(int size) {
        TextView value = ui.text("", size, theme.heroInk, false);
        if (theme.serifBalance) value.setTypeface(ui.type.display);
        value.setLetterSpacing(theme.serifBalance ? -.026f : -.06f);
        value.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        value.setMaxLines(1);
        value.setAutoSizeTextTypeUniformWithConfiguration(18, size, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return value;
    }

    private boolean largeText() {
        return ui.context.getResources().getConfiguration().fontScale >= 1.35f;
    }

    private int tileFill() {
        if (theme == Appearance.MYSTERY) return Appearance.alpha(0xff26112e, 184);
        return Appearance.alpha(theme == Appearance.DAYBREAK ? 0xfffafed9 : theme.heroBase,
                theme == Appearance.DAYBREAK ? 224 : 218);
    }

    private View metric(String label, long cents, int color, String icon, Privacy privacy) {
        LinearLayout metric = ui.column();
        metric.setPadding(ui.dp(8), ui.dp(9), ui.dp(8), ui.dp(9));
        metric.setBackground(ui.block(tileFill(), 15));
        LinearLayout heading = ui.row();
        heading.addView(new Art.Icon(ui.context, icon, color), new LinearLayout.LayoutParams(ui.dp(17), ui.dp(17)));
        ui.addSpaced(heading, ui.text(label, 12, theme.heroMuted, false), WRAP, WRAP, 4);
        metric.addView(heading);
        TextView amount = metricValue(Ledger.money(cents));
        TextView mask = metricValue("••••");
        mask.setContentDescription(label + " hidden");
        ui.addBelow(metric, privacy.field(amount, mask), MATCH, Math.max(ui.dp(23), Math.round(ui.sp(17) * 1.22f)), 4);
        return metric;
    }

    private TextView metricValue(String value) {
        TextView view = ui.text(value, 16, theme.heroInk, true);
        view.setMaxLines(1);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        view.setAutoSizeTextTypeUniformWithConfiguration(10, 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return view;
    }

    private final class Privacy {
        private final List<View[]> fields = new ArrayList<>();
        private boolean revealed;

        Privacy(boolean revealed) {
            this.revealed = revealed;
        }

        FrameLayout field(View amount, View mask) {
            FrameLayout slot = new FrameLayout(ui.context);
            slot.addView(amount, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_VERTICAL));
            if (mask != null) slot.addView(mask, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_VERTICAL));
            fields.add(new View[] {amount, mask});
            display(amount, revealed, false);
            display(mask, !revealed, false);
            return slot;
        }

        String action() {
            return revealed ? "Hide balance" : "Show balance";
        }

        void toggle() {
            revealed = !revealed;
            boolean animate = ValueAnimator.areAnimatorsEnabled();
            for (View[] field : fields) {
                display(field[0], revealed, animate);
                display(field[1], !revealed, animate);
            }
        }

        private void display(View view, boolean show, boolean animate) {
            if (view == null) return;
            view.animate().cancel();
            view.setImportantForAccessibility(show ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            if (!animate) {
                view.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
                view.setAlpha(show ? 1 : 0);
                view.setTranslationY(0);
                return;
            }
            if (show && view.getVisibility() == View.INVISIBLE) {
                view.setTranslationY(ui.dp(3));
                view.setVisibility(View.VISIBLE);
            }
            view.animate().alpha(show ? 1f : 0f).translationY(show ? 0 : -ui.dp(3))
                    .setDuration(170).setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        if (!show) view.setVisibility(View.INVISIBLE);
                    }).start();
        }
    }

    View cashFlow(String range, Consumer<String> selectRange) {
        LinearLayout card = ui.card();
        LinearLayout heading = ui.sectionHeader("Cash flow");
        FrameLayout plot = new FrameLayout(ui.context);
        plot.addView(flowView(range), plotLayout());

        LinearLayout selector = ui.row();
        selector.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        selector.setBackground(ui.block(theme.background, 14));
        for (String period : new String[] {"7D", "1M", "3M"}) {
            Button chip = ui.button(period, theme.muted, theme.background, 48);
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
        ui.addSpaced(legend, ui.legendItem("Expenses", theme.expenseLine()), WRAP, WRAP, 12);
        TextView currency = ui.text(Ledger.CURRENCY_CODE, 12, theme.muted, true);
        ui.addSpaced(legend, currency, WRAP, WRAP, 12);
        ui.addBelow(card, legend, MATCH, WRAP, 10);
        ui.addBelow(card, plot, MATCH, ui.dp(151), 9);
        return card;
    }

    private void styleRange(Button chip, boolean selected) {
        int fill = selected ? theme.raised : theme.background;
        chip.setSelected(selected);
        chip.setTextColor(selected ? theme.action : theme.muted);
        chip.setBackground(ui.touch(fill, 10));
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
