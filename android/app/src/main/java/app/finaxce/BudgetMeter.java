package app.finaxce;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

final class BudgetMeter extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF spentTrack = new RectF();
    private final RectF remainingTrack = new RectF();
    private final float fraction;
    private final Appearance theme;
    private final boolean hasLimit;
    private final float density;
    private Shader spentGradient;
    private Shader remainingPattern;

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

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (width == 0 || height == 0) return;
        float boundary = width * fraction;
        float seam = Math.min(3.5f * density, Math.min(boundary, width - boundary) * .20f);
        spentTrack.set(0, 0, boundary - seam, height);
        remainingTrack.set(boundary + seam, 0, width, height);

        if (!spentTrack.isEmpty()) {
            spentGradient = new LinearGradient(0, 0, spentTrack.right, height * .18f,
                    colors(theme), new float[] {0f, .24f, 1f}, Shader.TileMode.CLAMP);
        }
        if (!remainingTrack.isEmpty()) {
            remainingPattern = pattern((int) Math.ceil(remainingTrack.width()), height);
        }
    }

    private Shader pattern(int width, int height) {
        Bitmap tile = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas dots = new Canvas(tile);
        dots.drawColor(theme.raised);
        paint.setColor(Appearance.mix(theme.raised, theme.muted, theme.light ? .58f : .56f));
        float step = 7f * density;
        Path diamond = new Path();
        for (int row = 0; row * step * .5f < height; row++) {
            float y = row * step * .5f;
            for (float x = step * (.25f + (row % 2) * .5f); x < width; x += step) {
                float fraction = x / width;
                float radius = density * (2.5f - 1.35f * fraction);
                diamond.rewind();
                diamond.moveTo(x - radius, y);
                diamond.lineTo(x, y - radius);
                diamond.lineTo(x + radius, y);
                diamond.lineTo(x, y + radius);
                diamond.close();
                dots.drawPath(diamond, paint);
            }
        }
        BitmapShader shader = new BitmapShader(tile, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        android.graphics.Matrix offset = new android.graphics.Matrix();
        offset.setTranslate(remainingTrack.left, 0);
        shader.setLocalMatrix(offset);
        return shader;
    }

    @Override protected void onDraw(Canvas canvas) {
        segment(canvas, spentTrack, spentGradient);
        segment(canvas, remainingTrack, remainingPattern);
        paint.setShader(null);
    }

    private void segment(Canvas canvas, RectF bounds, Shader shader) {
        if (bounds.isEmpty()) return;
        float corner = Math.min(bounds.width() * .5f, bounds.height() * .25f);
        paint.setShader(shader);
        canvas.drawRoundRect(bounds, corner, corner, paint);
    }

    static int[] colors(Appearance theme) {
        switch (theme) {
            case DAYBREAK: return new int[] {0xffffbe72, 0xffd5ed72, 0xff64c4ab};
            case AFTERHOURS: return new int[] {0xffffad77, 0xffeb7eb3, 0xff9a78f5};
            case COBALT: return new int[] {0xfff387b5, 0xffac7bf5, 0xff7188fc};
            case MYSTERY: return new int[] {0xffffb7dc, 0xffed78ac, 0xff947cf1};
            case GRID_LEGENDS: return new int[] {0xffffcf71, 0xffff7859, 0xffc42839};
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
