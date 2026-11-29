package app.finaxce;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.util.LruCache;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;

final class ThemeGallery {
    enum Scene { HERO, ACTIVITY, BUDGETS, ACCOUNTS, ENSEMBLE }

    private static final String[][] MYSTERY_SUBJECTS = {
        {"neon", "silver"}, {"portrait", "blazer"}, {"braid", "crimson"},
        {"violet", "garden"}, {"ensemble"}
    };
    private static final String[][] GRID_SUBJECTS = {
        {"helmet", "track-car"}, {"podium", "motorcycle"}, {"overhead-car", "helmet"},
        {"track-car", "podium"}, {"motorcycle", "overhead-car"}
    };

    private final LruCache<String, Bitmap> subjects = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };

    static boolean hasArtwork(Appearance theme) {
        return theme == Appearance.MYSTERY || theme == Appearance.GRID_LEGENDS;
    }

    static GradientDrawable backdrop(Appearance theme, float radius) {
        GradientDrawable backdrop = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {theme.heroBase, theme == Appearance.MYSTERY ? 0xff60355c : 0xff633331});
        backdrop.setCornerRadius(radius);
        return backdrop;
    }

    void draw(Context context, Canvas canvas, Appearance theme, Scene scene, float width, float height) {
        boolean mystery = theme == Appearance.MYSTERY;
        boolean hero = scene == Scene.HERO;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int far = mystery ? 0xff4b315f : 0xff522425;
        paint.setShader(new LinearGradient(0, height, width, 0, theme.heroBase, far, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        int light = mystery ? 0x98c36fa8 : 0x9be27b44;
        paint.setShader(new RadialGradient(width * .82f, height * .39f, Math.max(width, height) * .74f,
                light, Appearance.alpha(light, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);

        if (mystery) drawGlints(canvas, paint, width, height);
        else drawTrack(canvas, paint, width, height);

        String[] names = (mystery ? MYSTERY_SUBJECTS : GRID_SUBJECTS)[scene.ordinal()];
        if (hero) {
            if (mystery) {
                place(canvas, paint, subject(context, names[1]), width * .61f, height * .60f, width * .45f, height * .62f);
                place(canvas, paint, subject(context, names[0]), width * .84f, height * .49f, width * .73f, height * .66f);
            } else {
                place(canvas, paint, subject(context, names[0]), width * .81f, height * .48f, width * .65f, height * .69f);
                place(canvas, paint, subject(context, names[1]), width * .72f, height * .73f, width * .83f, height * .39f);
            }
            paint.setShader(new LinearGradient(0, 0, width, 0,
                    new int[] {theme.heroBase, Appearance.alpha(theme.heroBase, 224), Appearance.alpha(theme.heroBase, 10)},
                    new float[] {0, .35f, .83f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
            paint.setShader(new LinearGradient(0, 0, 0, height,
                    new int[] {Appearance.alpha(theme.heroBase, 145), Color.TRANSPARENT, theme.heroBase},
                    new float[] {0, .37f, 1}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
        } else {
            for (int i = 0; i < names.length; i++) {
                float x = names.length == 1 ? width * .5f : width * (.20f + .60f * i / (names.length - 1f));
                Bitmap bitmap = subject(context, names[i]);
                place(canvas, paint, bitmap, x, height * (scene == Scene.ENSEMBLE ? .62f : .91f),
                        width * (names.length == 1 ? .95f : .62f), height * (mystery ? 1.55f : 1.35f));
            }
        }
    }

    private Bitmap subject(Context context, String name) {
        Bitmap cached = subjects.get(name);
        if (cached != null) return cached;
        try (InputStream stream = context.getAssets().open("collections/" + name + ".webp")) {
            Bitmap decoded = BitmapFactory.decodeStream(stream);
            if (decoded != null) subjects.put(name, decoded);
            return decoded;
        } catch (IOException exception) {
            return null;
        }
    }

    private static void place(Canvas canvas, Paint paint, Bitmap art, float x, float y, float width, float height) {
        if (art == null) return;
        float scale = Math.min(width / art.getWidth(), height / art.getHeight());
        float halfWidth = scale * art.getWidth() * .5f;
        float halfHeight = scale * art.getHeight() * .5f;
        canvas.drawBitmap(art, null, new RectF(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight), paint);
    }

    private static void drawGlints(Canvas canvas, Paint paint, float width, float height) {
        paint.setColor(0x95ffdcf1);
        Path star = new Path();
        for (int i = 0; i < 13; i++) {
            float x = width * (.08f + (i * 31 % 89) / 100f);
            float y = height * (.08f + (i * 53 % 81) / 100f);
            float size = Math.min(width, height) * (i % 3 == 0 ? .027f : .012f);
            star.rewind();
            star.moveTo(x, y - size);
            star.lineTo(x + size * .65f, y);
            star.lineTo(x, y + size);
            star.lineTo(x - size * .65f, y);
            star.close();
            canvas.drawPath(star, paint);
        }
        paint.setColor(Color.WHITE);
    }

    private static void drawTrack(Canvas canvas, Paint paint, float width, float height) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, height * .008f));
        Path stripe = new Path();
        for (int i = 0; i < 8; i++) {
            float offset = i * height * .15f;
            paint.setColor(i == 2 ? 0x75ff9f5b : 0x44ffe3d0);
            stripe.rewind();
            stripe.moveTo(0, height * .9f + offset);
            stripe.cubicTo(width * .56f, height * .8f + offset, width * .54f, offset, width, offset - height * .26f);
            canvas.drawPath(stripe, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
    }

    static final class Band extends View {
        private final Appearance theme;
        private final ThemeGallery gallery;
        private final Scene slot;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Rect bounds = new Rect();
        private Bitmap art;

        Band(UiKit ui, ThemeGallery gallery, Scene slot) {
            super(ui.context);
            theme = ui.theme;
            this.gallery = gallery;
            this.slot = slot;
            setBackground(ui.block(theme.heroBase, 17));
            setClipToOutline(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (width <= 0 || height <= 0) return;
            bounds.set(0, 0, width, height);
            float scale = Math.min(1f, 850f / width);
            art = Bitmap.createBitmap(Math.max(1, (int)(width * scale)), Math.max(1, (int)(height * scale)),
                    Bitmap.Config.ARGB_8888);
            art.setHasAlpha(false);
            gallery.draw(getContext(), new Canvas(art), theme, slot, art.getWidth(), art.getHeight());
        }

        @Override protected void onDraw(Canvas canvas) {
            if (art != null) canvas.drawBitmap(art, null, bounds, paint);
        }
    }
}
