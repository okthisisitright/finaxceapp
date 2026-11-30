package app.finaxce;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.widget.RemoteViews;

import org.json.JSONException;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;

public final class FinaxceWidgets {
    static final String EXPENSE = "app.finaxce.widget.EXPENSE";
    static final String INCOME = "app.finaxce.widget.INCOME";
    static final String BUDGET = "app.finaxce.widget.BUDGET";

    private FinaxceWidgets() {}

    public static final class QuickAdd extends AppWidgetProvider {
        @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
            manager.updateAppWidget(ids, quickAdd(context, theme(context)));
        }
    }

    public static final class BudgetPulse extends AppWidgetProvider {
        @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
            LocalDate today = LocalDate.now();
            Ledger ledger;
            try {
                ledger = new LedgerStore(context).load(today);
            } catch (JSONException | IllegalArgumentException | java.time.DateTimeException exception) {
                ledger = null;
            }
            manager.updateAppWidget(ids, budget(context, theme(context), ledger, YearMonth.from(today)));
        }
    }

    static void refresh(Context context, Ledger ledger) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] quickIds = manager.getAppWidgetIds(new ComponentName(context, QuickAdd.class));
        int[] budgetIds = manager.getAppWidgetIds(new ComponentName(context, BudgetPulse.class));
        Appearance theme = theme(context);
        if (quickIds.length > 0) manager.updateAppWidget(quickIds, quickAdd(context, theme));
        if (budgetIds.length > 0) manager.updateAppWidget(budgetIds, budget(context, theme, ledger, YearMonth.now()));
    }

    private static Appearance theme(Context context) {
        return Appearance.fromPreference(context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                .getString("theme", null));
    }

    private static RemoteViews quickAdd(Context context, Appearance theme) {
        RemoteViews widget = base(context, theme, R.layout.widget_quick_add);
        int subdued = Appearance.mix(theme.heroBase, theme.heroMuted, .23f);
        widget.setImageViewBitmap(R.id.widget_expense_fill, swatch(subdued));
        widget.setImageViewBitmap(R.id.widget_income_fill, swatch(theme.accent));
        widget.setTextColor(R.id.widget_expense, theme.heroInk);
        widget.setTextColor(R.id.widget_income, theme.onAccent);
        widget.setContentDescription(R.id.widget_expense, context.getString(R.string.widget_expense_description));
        widget.setContentDescription(R.id.widget_income, context.getString(R.string.widget_income_description));
        widget.setOnClickPendingIntent(R.id.widget_expense, launch(context, EXPENSE));
        widget.setOnClickPendingIntent(R.id.widget_income, launch(context, INCOME));
        return widget;
    }

    private static RemoteViews budget(Context context, Appearance theme, Ledger ledger, YearMonth month) {
        RemoteViews widget = base(context, theme, R.layout.widget_budget);
        widget.setTextColor(R.id.widget_month, theme.heroMuted);
        widget.setTextColor(R.id.widget_status, theme.heroInk);
        widget.setTextViewText(R.id.widget_month, month.format(Ledger.SHORT_MONTH));
        Ledger.Budget totals = ledger == null ? null : ledger.monthlyBudget(month);
        boolean hasBudget = totals != null && totals.limit > 0;
        double fraction = hasBudget ? (double) totals.spent / totals.limit : 0;
        String status;
        if (totals == null) status = context.getString(R.string.widget_budget_unavailable);
        else if (!hasBudget) status = context.getString(R.string.widget_no_budget);
        else status = context.getString(R.string.widget_budget_percentage,
                    NumberFormat.getIntegerInstance().format(Math.round(100 * fraction)));
        widget.setTextViewText(R.id.widget_status, status);
        widget.setImageViewBitmap(R.id.widget_meter, meter(theme, (float) Math.min(1, fraction)));
        widget.setOnClickPendingIntent(R.id.widget_budget_body, launch(context, BUDGET));
        return widget;
    }

    private static RemoteViews base(Context context, Appearance theme, int layout) {
        RemoteViews widget = new RemoteViews(context.getPackageName(), layout);
        widget.setImageViewBitmap(R.id.widget_art, artwork(theme));
        widget.setTextColor(R.id.widget_title, theme.heroInk);
        return widget;
    }

    private static PendingIntent launch(Context context, String action) {
        Intent open = new Intent(context, MainActivity.class).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE);
    }

    private static Bitmap artwork(Appearance theme) {
        int width = 432;
        int height = 224;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Path silhouette = new Path();
        silhouette.addRoundRect(0, 0, width, height, 28, 28, Path.Direction.CW);
        canvas.clipPath(silhouette);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.drawColor(theme.heroBase);
        int flare = Appearance.alpha(theme.heroAccent, 99);
        paint.setShader(new RadialGradient(width * .90f, height * .05f, width * .65f,
                flare, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);
        paint.setColor(Appearance.alpha(theme.heroInk, 20));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        for (int line = 0; line < 12; line++) {
            float inset = line * 8f;
            canvas.drawOval(width * .54f + inset, -height * .9f + inset, width * 1.22f + inset,
                    height * .87f + inset, paint);
        }
        return bitmap;
    }

    private static Bitmap swatch(int color) {
        Bitmap bitmap = Bitmap.createBitmap(152, 50, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        new Canvas(bitmap).drawRoundRect(0, 0, 152, 50, 14, 14, paint);
        return bitmap;
    }

    private static Bitmap meter(Appearance theme, float fraction) {
        int width = 360;
        int height = 32;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float boundary = width * fraction;
        float gap = Math.min(4, Math.min(boundary, width - boundary) * .20f);
        float fill = boundary - gap;
        float rest = boundary + gap;

        if (rest < width) {
            paint.setColor(Appearance.mix(theme.heroBase, theme.heroMuted, .30f));
            canvas.drawRoundRect(rest, 0, width, height, 8, 8, paint);
            paint.setColor(Appearance.alpha(theme.heroInk, 105));
            for (int row = 0; row < 3; row++) {
                for (float x = rest + 7 + row % 2 * 4; x < width - 5; x += 9) {
                    canvas.drawCircle(x, 6 + row * 10, 1.5f, paint);
                }
            }
        }
        if (fill > 0) {
            paint.setColor(Color.WHITE);
            paint.setShader(new LinearGradient(0, 0, fill, height * .18f,
                    BudgetMeter.colors(theme), new float[] {0f, .24f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0, 0, fill, height, 8, 8, paint);
        }
        return bitmap;
    }
}
