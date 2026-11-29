package app.finaxce;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.PathInterpolator;


final class ThemeScenes {
    private ThemeScenes() {}

    static final class Backdrop extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Rect bounds = new Rect();
        private Appearance theme;
        private Bitmap shade;

        Backdrop(Context context, Appearance theme) {
            super(context);
            this.theme = theme;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void apply(Appearance selected) {
            if (theme == selected) return;
            theme = selected;
            shape(getWidth(), getHeight());
            invalidate();
        }

        @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
            shape(w, h);
        }

        private void shape(int width, int height) {
            if (width == 0 || height == 0) return;
            bounds.set(0, 0, width, height);
            float scale = Math.min(1f, 560f / Math.max(width, height));
            width = Math.max(1, Math.round(width * scale));
            height = Math.max(1, Math.round(height * scale));
            int high;
            int low;
            int foot;
            switch (theme) {
                case DAYBREAK:
                    high = 0xa7a6d6c6;
                    low = 0xc3eff0bc;
                    foot = 0xffcbe2d3;
                    break;
                case AFTERHOURS:
                    high = 0x765d436d;
                    low = 0x626a3e51;
                    foot = 0xff25172e;
                    break;
                case COBALT:
                    high = 0x6eaac3e7;
                    low = 0x878fafe3;
                    foot = 0xffceddf1;
                    break;
                case MYSTERY:
                    high = 0xa367365e;
                    low = 0x84513672;
                    foot = 0xff291b3d;
                    break;
                case GRID_LEGENDS:
                    high = 0x8b69372b;
                    low = 0x744e2729;
                    foot = 0xff29201e;
                    break;
                default:
                    high = 0x75395342;
                    low = 0x68788b42;
                    foot = 0xff1c3226;
            }
            shade = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            shade.setHasAlpha(false);
            Canvas scene = new Canvas(shade);
            layer(scene, new LinearGradient(0, 0, width * .23f, height,
                    new int[] {theme.background, theme.background, foot},
                    new float[] {0, .44f, 1}, Shader.TileMode.CLAMP), width, height);
            layer(scene, new RadialGradient(width * .84f, height * .045f, width * 1.05f,
                    high, Appearance.alpha(high, 0), Shader.TileMode.CLAMP), width, height);
            layer(scene, new RadialGradient(width * .15f, height * .85f, width * 1.32f,
                    low, Appearance.alpha(low, 0), Shader.TileMode.CLAMP), width, height);
            paint.setShader(null);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (shade == null) canvas.drawColor(theme.background);
            else canvas.drawBitmap(shade, null, bounds, paint);
        }

        private void layer(Canvas canvas, Shader shader, int width, int height) {
            paint.setShader(shader);
            canvas.drawRect(0, 0, width, height, paint);
        }
    }

    static Bitmap capture(View view) {
        float scale = Math.min(.72f, 1080f / Math.max(view.getWidth(), view.getHeight()));
        Bitmap picture = Bitmap.createBitmap(Math.max(1, Math.round(view.getWidth() * scale)),
                Math.max(1, Math.round(view.getHeight() * scale)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.scale((float) picture.getWidth() / view.getWidth(), (float) picture.getHeight() / view.getHeight());
        view.draw(canvas);
        return picture;
    }

    static final class Reveal extends View {
        private static final int COLUMNS = 12;
        private static final int ROWS = 21;
        private final Bitmap picture;
        private final Appearance destination;
        private final int[] origin;
        private final float[] pixelOrder;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path opening = new Path();
        private final Rect bounds = new Rect();
        private ValueAnimator motion;
        private float progress;
        private float originX;
        private float originY;
        private float radius;
        private float cobaltTilt;

        Reveal(Context context, Bitmap picture, Appearance destination, int[] origin) {
            super(context);
            this.picture = picture;
            this.destination = destination;
            this.origin = origin;
            pixelOrder = destination == Appearance.AFTERHOURS ? new float[COLUMNS * ROWS] : null;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            bounds.set(0, 0, width, height);
            originX = Math.max(0, Math.min(width, origin[0]));
            originY = Math.max(0, Math.min(height, origin[1]));
            radius = (float) Math.hypot(Math.max(originX, width - originX), Math.max(originY, height - originY)) + 2;
            cobaltTilt = Math.min(width * .33f, height * .19f);
            if (pixelOrder != null) {
                for (int i = 0; i < pixelOrder.length; i++) {
                    float x = (i % COLUMNS + .5f) * width / COLUMNS;
                    float y = (i / COLUMNS + .5f) * height / ROWS;
                    pixelOrder[i] = (float) Math.hypot(x - originX, y - originY) / radius * .88f
                            + ((i * 31) % 13) / 160f;
                }
            }
        }

        void start(Runnable end) {
            motion = ValueAnimator.ofFloat(0, 1);
            motion.setDuration(destination == Appearance.CANOPY ? 440
                    : destination == Appearance.DAYBREAK ? 470 : 520);
            motion.setInterpolator(new PathInterpolator(.3f, .05f, .2f, 1f));
            motion.addUpdateListener(value -> {
                progress = (float) value.getAnimatedValue();
                invalidate();
            });
            motion.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animator) {
                    end.run();
                }
            });
            motion.start();
        }

        void stop() {
            if (motion != null) motion.cancel();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (progress >= 1f) return;
            float width = getWidth();
            float height = getHeight();
            opening.rewind();
            float edge = 0;
            float cobaltTop = 0;
            float cobaltBottom = 0;
            switch (destination) {
                case CANOPY:
                    opening.addCircle(originX, originY, radius * progress, Path.Direction.CW);
                    break;
                case DAYBREAK:
                    edge = (width + height * .42f) * progress - height * .42f;
                    opening.moveTo(0, 0);
                    opening.lineTo(edge + height * .42f, 0);
                    opening.lineTo(edge, height);
                    opening.lineTo(0, height);
                    opening.close();
                    break;
                case AFTERHOURS:
                    for (int i = 0; i < pixelOrder.length; i++) {
                        if (progress <= pixelOrder[i]) continue;
                        float left = (i % COLUMNS) * width / COLUMNS;
                        float top = (i / COLUMNS) * height / ROWS;
                        opening.addRect(left, top, left + width / COLUMNS + .65f,
                                top + height / ROWS + .65f, Path.Direction.CW);
                    }
                    break;
                case COBALT:
                    // Two angled glass edges peel away from the picker.
                    float pivot = Math.max(height * .23f, Math.min(height * .77f, originY));
                    float travel = (Math.max(pivot, height - pivot) + cobaltTilt) * progress;
                    cobaltTop = pivot - travel + cobaltTilt;
                    cobaltBottom = pivot + travel + cobaltTilt;
                    opening.moveTo(0, cobaltTop);
                    opening.lineTo(width, cobaltTop - 2 * cobaltTilt);
                    opening.lineTo(width, cobaltBottom - 2 * cobaltTilt);
                    opening.lineTo(0, cobaltBottom);
                    opening.close();
                    break;
                case MYSTERY:
                    float petal = radius * progress;
                    opening.moveTo(originX - petal, originY);
                    opening.cubicTo(originX - petal * .55f, originY - petal * 1.22f,
                            originX + petal * .55f, originY - petal * 1.22f, originX + petal, originY);
                    opening.cubicTo(originX + petal * .55f, originY + petal * 1.22f,
                            originX - petal * .55f, originY + petal * 1.22f, originX - petal, originY);
                    opening.close();
                    opening.addCircle(originX, originY, petal * progress, Path.Direction.CW);
                    break;
                case GRID_LEGENDS:
                    float row = height / 6;
                    for (int stripe = 0; stripe < 6; stripe++) {
                        float top = stripe * row;
                        float sweep = Math.max(0, Math.min(1,
                                (progress - stripe * .045f) / (1 - stripe * .045f)));
                        float reach = (width + row * .76f) * sweep - row * .76f;
                        opening.moveTo(0, top);
                        opening.lineTo(reach + row * .76f, top);
                        opening.lineTo(reach, top + row + 1);
                        opening.lineTo(0, top + row + 1);
                        opening.close();
                    }
                    break;
            }
            int saved = canvas.save();
            canvas.clipOutPath(opening);
            paint.setColor(Color.WHITE);
            canvas.drawBitmap(picture, null, bounds, paint);
            canvas.restoreToCount(saved);
            if (destination == Appearance.COBALT) {
                float density = getResources().getDisplayMetrics().density;
                int light = (int) (104 * Math.sin(Math.PI * progress));
                drawCobaltEdges(canvas, width, cobaltTop, cobaltBottom, density * 11,
                        Appearance.alpha(0xff459bff, light / 3));
                drawCobaltEdges(canvas, width, cobaltTop, cobaltBottom, density * 1.5f,
                        Appearance.alpha(0xffd9edff, light));
            } else if (destination == Appearance.DAYBREAK) {
                paint.setColor(Appearance.alpha(destination.accent, (int) (85 * Math.sin(Math.PI * progress))));
                paint.setStrokeWidth(getResources().getDisplayMetrics().density * 8f);
                canvas.drawLine(edge + height * .42f, 0, edge, height, paint);
            }
        }

        private void drawCobaltEdges(Canvas canvas, float width, float top, float bottom, float stroke, int color) {
            paint.setColor(color);
            paint.setStrokeWidth(stroke);
            canvas.drawLine(0, top, width, top - 2 * cobaltTilt, paint);
            canvas.drawLine(0, bottom, width, bottom - 2 * cobaltTilt, paint);
        }
    }
}
