package app.finaxce;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.LruCache;

final class WidgetArtwork {
    private static final int HEIGHT = 224;
    private static final HeroArt.Pictures PICTURES = new HeroArt.Pictures();
    private static final LruCache<String, Bitmap> CARDS = new LruCache<>(6);

    private WidgetArtwork() {}

    static Bitmap card(Context context, Appearance theme, boolean budget, float aspect) {
        boolean illustrated = ThemeGallery.hasArtwork(theme);
        int width = Math.round(Math.max(1.45f, Math.min(3.5f, aspect)) * HEIGHT / 16) * 16;
        String key = theme.name() + (illustrated && budget ? "/budget/" : "/") + width;
        Bitmap cached = CARDS.get(key);
        if (cached != null) return cached;

        Bitmap picture = illustrated ? ThemeGallery.widget(context, theme, budget)
                : HeroArt.render(context, theme, PICTURES, width, HEIGHT);
        Bitmap card = Bitmap.createBitmap(width, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(card);
        Path outline = new Path();
        outline.addRoundRect(0, 0, width, HEIGHT, 29, 29, Path.Direction.CW);
        canvas.clipPath(outline);
        canvas.drawColor(theme.heroBase);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (picture != null) {
            float scale = (float) HEIGHT / picture.getHeight();
            Matrix placement = new Matrix();
            placement.setScale(scale, scale);
            placement.postTranslate(width - picture.getWidth() * scale, 0);
            BitmapShader art = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            art.setLocalMatrix(placement);
            paint.setShader(art);
            canvas.drawRect(0, 0, width, HEIGHT, paint);
        }

        if (!illustrated) {
            int base = theme == Appearance.DAYBREAK ? 0xfff2faae : theme.heroBase;
            paint.setShader(new LinearGradient(0, 0, width, 0,
                    new int[]{Appearance.alpha(base, 242), Appearance.alpha(base, 155), Color.TRANSPARENT},
                    new float[]{0, .47f, .76f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, HEIGHT, paint);
        }
        CARDS.put(key, card);
        return card;
    }
}
