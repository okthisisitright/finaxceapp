package app.finaxce;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

final class BudgetMeter extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mask = new Path();
    private final RectF track = new RectF();
    private final float fraction;
    private final Appearance theme;
    private final boolean hasLimit;
    private Shader spentGradient;

    BudgetMeter(UiKit ui, String title, long spent, long limit) {
        super(ui.context);
        theme = ui.theme;
        hasLimit = limit > 0;
        fraction = hasLimit ? Math.min(1f, (float) ((double) spent / limit)) : 0f;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(title + ", " + Ledger.money(spent) + " spent"
                + (hasLimit ? " of " + Ledger.money(limit) : ", no limit set"));
    }

    @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        if (w == 0 || h == 0) return;
        track.set(0, 0, w, h);
        mask.rewind();
        mask.addRoundRect(track, h / 3f, h / 3f, Path.Direction.CW);
        spentGradient = new LinearGradient(0, 0, Math.max(1, fraction * w), h,
                new int[] {0xfff387b5, 0xffac7bf5, 0xff7188fc},
                new float[] {0, .53f, 1}, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (spentGradient == null) return;
        int state = canvas.save();
        canvas.clipPath(mask);
        paint.setColor(theme.raised);
        canvas.drawRect(track, paint);
        float boundary = track.width() * fraction;
        float density = getResources().getDisplayMetrics().density;
        paint.setColor(Appearance.mix(theme.raised, theme.muted, theme.light ? .5f : .42f));
        float step = 6.4f * density;
        for (int row = 0; (row + .5f) * step < track.height(); row++) {
            float y = (row + .5f) * step;
            for (float x = boundary + step * (.65f + (row % 2) * .5f); x < track.right; x += step) {
                canvas.drawCircle(x, y, 1.25f * density, paint);
            }
        }
        if (boundary > 0) {
            paint.setShader(spentGradient);
            canvas.drawRect(0, 0, boundary, track.bottom, paint);
            paint.setShader(null);
        }
        canvas.restoreToCount(state);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (hasLimit) {
            info.setClassName(android.widget.ProgressBar.class.getName());
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT, 0, 1, fraction));
        }
    }
}
