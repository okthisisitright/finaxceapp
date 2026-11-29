package app.finaxce;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class Panels {
    private static final PathInterpolator ENTER = new PathInterpolator(.23f, 1f, .32f, 1f);
    private static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("MMM", Locale.US);
    private static final DateTimeFormatter FULL_DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL);

    private Panels() {}

    static final class Surface extends Dialog {
        private final UiKit ui;
        private final boolean bottom;
        private final FrameLayout frame;
        private final LinearLayout panel;
        private final LinearLayout footer;
        private boolean closing;

        Surface(UiKit ui, String title, View content, boolean bottom) {
            super(ui.context);
            this.ui = ui;
            this.bottom = bottom;
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            setCanceledOnTouchOutside(true);
            panel = ui.column();
            panel.setBackground(ui.block(ui.theme.surface, ui.theme.line, 29));
            panel.setPadding(ui.dp(17), ui.dp(10), ui.dp(17), ui.dp(15));
            panel.setFocusableInTouchMode(true);

            if (bottom) {
                View handle = new View(ui.context);
                handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                handle.setBackground(ui.block(ui.theme.line, ui.theme.line, 4));
                LinearLayout.LayoutParams grip = new LinearLayout.LayoutParams(ui.dp(30), ui.dp(3));
                grip.gravity = Gravity.CENTER_HORIZONTAL;
                grip.bottomMargin = ui.dp(7);
                panel.addView(handle, grip);
            }

            LinearLayout heading = ui.sectionHeader(title);
            FrameLayout close = ui.tile("close", ui.theme.ink, ui.theme.raised, 48, 16);
            close.setBackground(ui.touch(ui.theme.raised, ui.theme.line, 16));
            close.setContentDescription("Close " + title);
            close.setFocusable(true);
            close.setOnClickListener(view -> dismiss());
            Motion.press(close);
            heading.addView(close, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            panel.addView(heading, new LinearLayout.LayoutParams(MATCH, WRAP));

            ScrollView scroll = new ScrollView(ui.context) {
                @Override protected void onMeasure(int width, int height) {
                    int cap = Math.round(getResources().getDisplayMetrics().heightPixels * .63f);
                    if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) cap = Math.min(cap, MeasureSpec.getSize(height));
                    super.onMeasure(width, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST));
                }
            };
            scroll.setClipToPadding(false);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setPadding(ui.dp(1), ui.dp(3), ui.dp(1), ui.dp(4));
            scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
            LinearLayout.LayoutParams scrollSpace = new LinearLayout.LayoutParams(MATCH, WRAP, 1);
            scrollSpace.topMargin = ui.dp(7);
            panel.addView(scroll, scrollSpace);

            footer = ui.row();
            footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            footer.setVisibility(View.GONE);
            ui.addBelow(panel, footer, MATCH, WRAP, 10);

            frame = new FrameLayout(ui.context);
            frame.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(10));
            frame.addView(panel, new FrameLayout.LayoutParams(MATCH, WRAP));
            setContentView(frame);
            Window window = getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.setGravity(bottom ? Gravity.BOTTOM : Gravity.CENTER);
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(.43f);
                window.setWindowAnimations(0);
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            }
        }

        Button action(String label, boolean primary, boolean danger, Runnable callback) {
            int fill = danger ? ui.theme.danger : primary ? ui.theme.accent : ui.theme.raised;
            int foreground = danger ? (ui.theme.light ? Color.WHITE : 0xff31171c)
                    : primary ? ui.theme.onAccent : ui.theme.ink;
            Button button = ui.button(label, foreground, fill, primary || danger ? fill : ui.theme.line, 48);
            button.setOnClickListener(view -> callback.run());
            footer.addView(button, ui.weighted(footer.getChildCount() == 0 ? 0 : 8));
            footer.setVisibility(View.VISIBLE);
            return button;
        }

        @Override public void show() {
            super.show();
            Window window = getWindow();
            if (window != null) window.setLayout(Math.min(ui.dp(560), frame.getResources().getDisplayMetrics().widthPixels), WRAP);
            panel.requestFocus();
            if (ValueAnimator.areAnimatorsEnabled()) {
                panel.setAlpha(0);
                if (bottom) panel.setTranslationY(ui.dp(22));
                else {
                    panel.setScaleX(.96f);
                    panel.setScaleY(.96f);
                }
                panel.animate().alpha(1f).translationY(0).scaleX(1).scaleY(1)
                        .setDuration(bottom ? 240 : 190).setInterpolator(ENTER).start();
            }
        }

        @Override public void dismiss() {
            if (closing) return;
            if (!isShowing() || !panel.isAttachedToWindow() || !ValueAnimator.areAnimatorsEnabled()) {
                dismissNow();
                return;
            }
            closing = true;
            panel.animate().cancel();
            panel.animate().alpha(0f).translationY(bottom ? ui.dp(18) : 0)
                    .scaleX(bottom ? 1 : .97f).scaleY(bottom ? 1 : .97f)
                    .setDuration(165).setInterpolator(ENTER).withEndAction(this::dismissNow).start();
        }

        void dismissNow() {
            panel.animate().cancel();
            super.dismiss();
        }
    }

    static void confirm(UiKit ui, String title, String message, String action, BooleanSupplier accept) {
        TextView text = ui.text(message, 15, ui.theme.muted, false);
        text.setLineSpacing(ui.dp(3), 1f);
        Surface sheet = new Surface(ui, title, text, false);
        sheet.action("Cancel", false, false, sheet::dismiss);
        sheet.action(action, false, true, () -> {
            if (accept.getAsBoolean()) sheet.dismiss();
        });
        sheet.show();
    }

    static <T> Button choiceField(UiKit ui, String title, List<T> options, T selected, Consumer<T> changed) {
        Button button = ui.button("", ui.theme.ink, ui.theme.raised, ui.theme.line, 48);
        button.setCompoundDrawablesRelative(null, null, chevron(ui), null);
        button.setCompoundDrawablePadding(ui.dp(5));
        button.setTextSize(13);
        button.setMaxLines(2);
        styleField(button, title, selected.toString());
        button.setOnClickListener(view -> choose(ui, title, options, button.getTag(), value -> {
            styleField(button, title, value.toString());
            button.setTag(value);
            changed.accept(value);
        }));
        button.setTag(selected);
        return button;
    }

    private static void styleField(Button button, String label, String value) {
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setText(value);
        button.setContentDescription(label + ", " + value);
    }

    private static Drawable chevron(UiKit ui) {
        Drawable arrow = new Drawable() {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path path = new Path();

            @Override public void draw(Canvas canvas) {
                float x = getBounds().exactCenterX();
                float y = getBounds().exactCenterY();
                paint.setColor(ui.theme.muted);
                paint.setStrokeWidth(ui.dp(1.5f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStyle(Paint.Style.STROKE);
                path.rewind();
                path.moveTo(x - ui.dp(4), y - ui.dp(2));
                path.lineTo(x, y + ui.dp(2));
                path.lineTo(x + ui.dp(4), y - ui.dp(2));
                canvas.drawPath(path, paint);
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter filter) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
        arrow.setBounds(0, 0, ui.dp(12), ui.dp(12));
        return arrow;
    }

    private static <T> void choose(UiKit ui, String title, List<T> options, Object selected, Consumer<T> select) {
        LinearLayout list = ui.column();
        Surface sheet = new Surface(ui, title, list, true);
        for (T option : options) {
            boolean active = option.equals(selected);
            Button row = ui.button(option.toString(), ui.theme.ink, ui.theme.raised, ui.theme.line, 48);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            ui.styleChoice(row, active);
            row.setContentDescription(option.toString());
            row.setOnClickListener(view -> {
                select.accept(option);
                sheet.dismiss();
            });
            ui.addBelow(list, row, MATCH, WRAP, 5);
        }
        sheet.show();
    }

    static void month(UiKit ui, Iterable<YearMonth> options, YearMonth selected, Consumer<YearMonth> choose) {
        LinearLayout months = ui.column();
        Surface sheet = new Surface(ui, "Reporting month", months, true);
        LinearLayout row = null;
        int year = Integer.MIN_VALUE;
        int column = 0;
        for (YearMonth option : options) {
            if (year != option.getYear()) {
                balanceRow(ui, row, column);
                year = option.getYear();
                column = 0;
                row = null;
                ui.addBelow(months, ui.text(Integer.toString(year), 14, ui.theme.muted, true), MATCH, WRAP, 9);
            }
            if (column == 0) {
                row = ui.row();
                ui.addBelow(months, row, MATCH, WRAP, 6);
            }
            Button button = ui.button(option.format(SHORT_MONTH), ui.theme.ink, ui.theme.raised, ui.theme.line, 48);
            ui.styleChoice(button, option.equals(selected));
            button.setContentDescription(option.format(Ledger.MONTH));
            button.setOnClickListener(view -> {
                choose.accept(option);
                sheet.dismiss();
            });
            row.addView(button, ui.weighted(column == 0 ? 0 : 5));
            column = (column + 1) % 3;
        }
        balanceRow(ui, row, column);
        sheet.show();
    }

    private static void balanceRow(UiKit ui, LinearLayout row, int count) {
        if (row == null || count == 0) return;
        for (int index = count; index < 3; index++) row.addView(new View(ui.context), ui.weighted(5));
    }

    static void date(UiKit ui, LocalDate selected, LocalDate today, Consumer<LocalDate> choose) {
        LinearLayout calendar = ui.column();
        Surface sheet = new Surface(ui, "Transaction date", calendar, true);
        new Calendar(ui, calendar, sheet, selected, today, choose).render(YearMonth.from(selected));
        sheet.show();
    }

    private static final class Calendar {
        private final UiKit ui;
        private final LinearLayout grid;
        private final Surface sheet;
        private final LocalDate selected;
        private final LocalDate today;
        private final Consumer<LocalDate> choose;

        Calendar(UiKit ui, LinearLayout grid, Surface sheet, LocalDate selected, LocalDate today,
                 Consumer<LocalDate> choose) {
            this.ui = ui;
            this.grid = grid;
            this.sheet = sheet;
            this.selected = selected;
            this.today = today;
            this.choose = choose;
        }

        void render(YearMonth month) {
            grid.removeAllViews();
            LinearLayout header = ui.row();
            Button previous = arrow("‹", "Previous month", () -> render(month.minusMonths(1)));
            header.addView(previous, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            Button title = ui.button(month.format(Ledger.MONTH), ui.theme.ink, ui.theme.raised, ui.theme.line, 48);
            title.setContentDescription("Jump to month, " + month.format(Ledger.MONTH));
            title.setOnClickListener(view -> jump(month));
            header.addView(title, ui.weighted(5));
            Button next = arrow("›", "Next month", () -> render(month.plusMonths(1)));
            next.setEnabled(month.isBefore(YearMonth.from(today)));
            ui.addSpaced(header, next, ui.dp(48), ui.dp(48), 5);
            grid.addView(header);
            LinearLayout weekdays = ui.row();
            for (String label : new String[] {"S", "M", "T", "W", "T", "F", "S"}) {
                TextView day = ui.text(label, 12, ui.theme.muted, true);
                day.setGravity(Gravity.CENTER);
                weekdays.addView(day, ui.weighted(0));
            }
            ui.addBelow(grid, weekdays, MATCH, WRAP, 12);
            int offset = month.atDay(1).getDayOfWeek().getValue() % 7;
            int weeks = (offset + month.lengthOfMonth() + 6) / 7;
            for (int week = 0; week < weeks; week++) {
                LinearLayout row = ui.row();
                for (int slot = 0; slot < 7; slot++) {
                    int day = week * 7 + slot - offset + 1;
                    View cell = day < 1 || day > month.lengthOfMonth()
                            ? new View(ui.context) : dayButton(month.atDay(day));
                    row.addView(cell, ui.weighted(0));
                }
                ui.addBelow(grid, row, MATCH, WRAP, 2);
            }
        }

        private Button arrow(String label, String description, Runnable change) {
            Button button = ui.button(label, ui.theme.ink, ui.theme.raised, ui.theme.line, 48);
            button.setTextSize(22);
            button.setContentDescription(description);
            button.setOnClickListener(view -> change.run());
            return button;
        }

        private Button dayButton(LocalDate date) {
            Button cell = ui.button(Integer.toString(date.getDayOfMonth()), ui.theme.ink, ui.theme.surface, ui.theme.surface, 48);
            cell.setPadding(0, 0, 0, 0);
            cell.setContentDescription(date.format(FULL_DATE));
            if (date.equals(selected)) ui.styleChoice(cell, true);
            if (date.equals(today)) cell.setTextColor(date.equals(selected) ? ui.theme.onAccent : ui.theme.action);
            if (date.isAfter(today)) {
                cell.setEnabled(false);
                cell.setAlpha(.42f);
            }
            cell.setOnClickListener(view -> {
                choose.accept(date);
                sheet.dismiss();
            });
            return cell;
        }

        private void jump(YearMonth current) {
            List<Integer> years = new ArrayList<>();
            int earliest = Math.min(1900, Math.min(selected.getYear(), current.getYear()));
            for (int year = today.getYear(); year >= earliest; year--) years.add(year);
            choose(ui, "Year", years, current.getYear(), year -> {
                List<YearMonth> options = new ArrayList<>();
                int lastMonth = year == today.getYear() ? today.getMonthValue() : 12;
                for (int index = 1; index <= lastMonth; index++) options.add(YearMonth.of(year, index));
                month(ui, options, current, this::render);
            });
        }
    }
}
