package app.finaxce;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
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
            updateQuickAdd(context, manager, ids, theme(context));
        }

        @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
            onUpdate(context, manager, new int[] {id});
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
            updateBudget(context, manager, ids, theme(context), ledger, YearMonth.from(today));
        }

        @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
            onUpdate(context, manager, new int[] {id});
        }
    }

    static void refresh(Context context, Ledger ledger) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] quickIds = manager.getAppWidgetIds(new ComponentName(context, QuickAdd.class));
        int[] budgetIds = manager.getAppWidgetIds(new ComponentName(context, BudgetPulse.class));
        Appearance theme = theme(context);
        updateQuickAdd(context, manager, quickIds, theme);
        updateBudget(context, manager, budgetIds, theme, ledger, YearMonth.now());
    }

    private static void updateQuickAdd(Context context, AppWidgetManager manager, int[] ids, Appearance theme) {
        for (int id : ids) {
            manager.updateAppWidget(id, quickAdd(context, theme, aspect(context, manager, id)));
        }
    }

    private static void updateBudget(Context context, AppWidgetManager manager, int[] ids,
                                     Appearance theme, Ledger ledger, YearMonth month) {
        for (int id : ids) {
            manager.updateAppWidget(id, budget(context, theme, ledger, month, aspect(context, manager, id)));
        }
    }

    private static float aspect(Context context, AppWidgetManager manager, int id) {
        Bundle bounds = manager.getAppWidgetOptions(id);
        boolean landscape = context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int width = bounds.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH));
        int height = bounds.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT));
        return width > 0 && height > 0 ? (float) width / height : 2f;
    }

    private static Appearance theme(Context context) {
        return Appearance.fromPreference(context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                .getString("theme", null));
    }

    private static RemoteViews quickAdd(Context context, Appearance theme, float aspect) {
        RemoteViews widget = base(context, theme, false, aspect);
        int subdued = Appearance.mix(theme.heroBase, theme.heroInk, .17f);
        widget.setImageViewBitmap(R.id.widget_expense_fill,
                swatch(Appearance.mix(subdued, theme.heroInk, .11f), subdued));
        widget.setImageViewBitmap(R.id.widget_income_fill,
                swatch(Appearance.mix(theme.accent, Color.WHITE, .17f), theme.accent));
        widget.setTextColor(R.id.widget_expense, theme.heroInk);
        widget.setTextColor(R.id.widget_income, theme.onAccent);
        widget.setContentDescription(R.id.widget_expense, context.getString(R.string.widget_expense_description));
        widget.setContentDescription(R.id.widget_income, context.getString(R.string.widget_income_description));
        widget.setOnClickPendingIntent(R.id.widget_expense, launch(context, EXPENSE));
        widget.setOnClickPendingIntent(R.id.widget_income, launch(context, INCOME));
        return widget;
    }

    private static RemoteViews budget(Context context, Appearance theme, Ledger ledger, YearMonth month, float aspect) {
        RemoteViews widget = base(context, theme, true, aspect);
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

    private static RemoteViews base(Context context, Appearance theme, boolean budget, float aspect) {
        RemoteViews widget = new RemoteViews(context.getPackageName(),
                budget ? R.layout.widget_budget : R.layout.widget_quick_add);
        widget.setImageViewBitmap(R.id.widget_art, WidgetArtwork.card(context, theme, budget, aspect));
        widget.setTextColor(R.id.widget_title, theme.heroInk);
        return widget;
    }

    private static PendingIntent launch(Context context, String action) {
        Intent open = new Intent(context, MainActivity.class).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE);
    }

    private static Bitmap swatch(int light, int shade) {
        Bitmap bitmap = Bitmap.createBitmap(152, 50, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(6, 0, 133, 50, light, shade, Shader.TileMode.CLAMP));
        new Canvas(bitmap).drawRoundRect(0, 0, 152, 50, 17, 17, paint);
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
