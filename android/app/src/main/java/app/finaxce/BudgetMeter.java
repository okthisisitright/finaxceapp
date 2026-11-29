package app.finaxce;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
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
    private final float density;
    private Shader spentGradient;
    private Shader remainingPattern;
    private float filledEnd;
    private float remainingStart;

    BudgetMeter(UiKit ui, String title, long spent, long limit) {
        super(ui.context);
        theme = ui.theme;
        density = getResources().getDisplayMetrics().density;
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
        mask.addRoundRect(track, h * .28f, h * .28f, Path.Direction.CW);
        float boundary = w * fraction;
        float seam = Math.min(2f * density, Math.min(boundary, w - boundary) / 3);
        filledEnd = boundary - seam;
        remainingStart = boundary + seam;
        if (filledEnd > 0) {
            spentGradient = new LinearGradient(0, 0, Math.max(1, filledEnd), h * .18f,
                    colors(), new float[] {0f, .24f, 1f}, Shader.TileMode.CLAMP);
        }

        if (remainingStart < w) {
            int step = Math.max(2, Math.round(6.4f * density));
            Bitmap tile = Bitmap.createBitmap(step, 2 * step, Bitmap.Config.ARGB_8888);
            Canvas pattern = new Canvas(tile);
            paint.setColor(Appearance.mix(theme.raised, theme.muted, theme.light ? .54f : .48f));
            pattern.drawCircle(step * .25f, step * .5f, density * 1.15f, paint);
            pattern.drawCircle(step * .75f, step * 1.5f, density * 1.15f, paint);
            remainingPattern = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            Matrix offset = new Matrix();
            offset.setTranslate(remainingStart + step * .25f, (h % step) * .5f);
            remainingPattern.setLocalMatrix(offset);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (track.isEmpty()) return;
        int state = canvas.save();
        canvas.clipPath(mask);
        paint.setColor(theme.raised);
        canvas.drawRect(track, paint);
        if (remainingStart < track.right) {
            paint.setShader(remainingPattern);
            canvas.drawRect(remainingStart, 0, track.right, track.bottom, paint);
        }
        if (filledEnd > 0) {
            paint.setShader(spentGradient);
            canvas.drawRect(0, 0, filledEnd, track.bottom, paint);
        }
        paint.setShader(null);
        canvas.restoreToCount(state);
    }

    private int[] colors() {
        switch (theme) {
            case DAYBREAK: return new int[] {0xffffbe72, 0xffd5ed72, 0xff64c4ab};
            case AFTERHOURS: return new int[] {0xffffad77, 0xffeb7eb3, 0xff9a78f5};
            case COBALT: return new int[] {0xfff387b5, 0xffac7bf5, 0xff7188fc};
            default: return new int[] {0xffe2ff91, 0xff97db73, 0xff4b9b74};
        }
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
