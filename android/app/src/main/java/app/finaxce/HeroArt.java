package app.finaxce;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.LruCache;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;

final class HeroArt extends View {
    static final class Pictures {
        final ThemeGallery gallery = new ThemeGallery();
        private final EnumMap<Appearance, Bitmap> images = new EnumMap<>(Appearance.class);
        private final LruCache<String, Bitmap> scenes = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
            @Override protected int sizeOf(String key, Bitmap value) {
                return value.getAllocationByteCount();
            }
        };

        synchronized Bitmap get(Context context, Appearance appearance) {
            String path;
            if (appearance == Appearance.COBALT) path = "hero/cobalt.webp";
            else if (appearance == Appearance.AFTERHOURS) path = "hero/afterhours.webp";
            else return null;

            if (!images.containsKey(appearance)) {
                try (InputStream stream = context.getAssets().open(path)) {
                    images.put(appearance, BitmapFactory.decodeStream(stream));
                } catch (IOException exception) {
                    images.put(appearance, null);
                }
            }
            return images.get(appearance);
        }
    }

    private static final Bitmap GRAIN = makeGrain();

    private final Appearance appearance;
    private final Pictures pictures;
    private final RectF bounds = new RectF();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap scene;

    HeroArt(Context context, Appearance appearance, Pictures pictures) {
        super(context);
        this.appearance = appearance;
        this.pictures = pictures;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (width == 0 || height == 0) return;
        bounds.set(0, 0, width, height);
        scene = render(getContext(), appearance, pictures, width, height);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (scene != null) canvas.drawBitmap(scene, null, bounds, paint);
    }

    static Bitmap render(Context context, Appearance appearance, Pictures pictures, int width, int height) {
        String key = appearance.name() + "/" + width + "x" + height;
        Bitmap cached = pictures.scenes.get(key);
        if (cached != null) return cached;

        float scale = Math.min(1f, 1050f / Math.max(width, height));
        Bitmap scene = Bitmap.createBitmap(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)),
                Bitmap.Config.ARGB_8888);
        scene.setHasAlpha(false);
        Canvas recording = new Canvas(scene);
        recording.scale((float) scene.getWidth() / width, (float) scene.getHeight() / height);
        Illustration art = new Illustration(appearance, pictures.get(context, appearance),
                context.getResources().getDisplayMetrics().density);
        art.bounds.set(0, 0, width, height);
        art.prepareScene(width, height);
        art.drawScene(recording);
        pictures.scenes.put(key, scene);
        return scene;
    }

    private static final class Illustration {
        private final Appearance appearance;
        private final Bitmap picture;
        private final float density;
        private final RectF bounds = new RectF();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final BitmapShader texture = new BitmapShader(GRAIN, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        private final List<Path> contours = new ArrayList<>();
        private final RectF crop = new RectF();
        private Shader background;
        private Shader bloom;
        private Shader highlights;
        private Shader shading;
        private Shader photoScrim;

        Illustration(Appearance appearance, Bitmap picture, float density) {
            this.appearance = appearance;
            this.picture = picture;
            this.density = density;
        }

        private void prepareScene(int w, int h) {
            switch (appearance) {
                case DAYBREAK:
                    background = horizontal(w, new int[] {0xfff3ffad, 0xfff0fcad, 0xffdbf3b9, 0xffa5d9c9},
                            new float[] {0f, .37f, .64f, 1f});
                    bloom = bloom(w, h, 0xb4fbffdb, 0x00f8ffd7);
                    highlights = horizontal(w, new int[] {0x004da38b, 0x2f4da38b, 0x9afffff3, 0x414c9d7d},
                            new float[] {.32f, .53f, .75f, 1f});
                    makeRibbons(w, h);
                    break;
                case AFTERHOURS:
                    background = horizontal(w, new int[] {0xff22172c, 0xff372748, 0xff632f46}, null);
                    bloom = bloom(w, h, 0xaffe9b73, 0x00fa9b73);
                    highlights = horizontal(w, new int[] {0x006b5291, 0x60b5a4e9, 0x66ffd1aa}, null);
                    if (picture == null) makeOrbits(w, h);
                    break;
                case COBALT:
                    background = horizontal(w, new int[] {0xff07152e, 0xff102b61, 0xff1757b3}, null);
                    bloom = bloom(w, h, 0xa36fa9fc, 0x006fa9fc);
                    highlights = horizontal(w, new int[] {0x003d7ada, 0x407bb4ff, 0xa9afcafa}, null);
                    if (picture == null) makeRibbons(w, h);
                    break;
                default:
                    background = horizontal(w, new int[] {0xff182f25, 0xff234534, 0xff446639}, null);
                    bloom = bloom(w, h, 0xb28caa55, 0x008caa55);
                    highlights = horizontal(w, new int[] {0x00b3ef70, 0x20a4dc71, 0xaad5f180, 0x3084cb7c},
                            new float[] {.22f, .45f, .77f, 1f});
                    makeOrbits(w, h);
            }

            if (picture != null) {
                float scale = Math.max((float) w / picture.getWidth(), (float) h / picture.getHeight());
                float width = picture.getWidth() * scale;
                float height = picture.getHeight() * scale;
                crop.set(w - width, (h - height) / 2, w, (h + height) / 2);
                photoScrim = horizontal(w, new int[] {
                    Appearance.alpha(appearance.heroBase, 206),
                    Appearance.alpha(appearance.heroBase, 113),
                    Appearance.alpha(appearance.heroBase, 0)
                }, new float[] {0f, .39f, .76f});
            }
            int mask = appearance == Appearance.DAYBREAK ? 0x05f2ffcf : Appearance.alpha(appearance.heroBase, 13);
            int footer = appearance == Appearance.DAYBREAK ? 0x49e4f4a2 : Appearance.alpha(appearance.heroBase, picture == null ? 169 : 232);
            shading = new LinearGradient(0, 0, 0, h, new int[] {Color.TRANSPARENT, mask, footer},
                    new float[] {0f, .55f, 1f}, Shader.TileMode.CLAMP);
        }

        private void drawScene(Canvas canvas) {
            if (picture == null) {
                fill(canvas, background);
                fill(canvas, bloom);
                paint.setShader(highlights);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(density * (appearance == Appearance.DAYBREAK ? .9f : .7f));
                for (Path path : contours) canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
            } else {
                paint.setShader(null);
                canvas.drawBitmap(picture, null, crop, paint);
                fill(canvas, photoScrim);
            }
            fill(canvas, shading);
            fill(canvas, texture);
            paint.setShader(null);
        }

        private void fill(Canvas canvas, Shader shader) {
            paint.setShader(shader);
            canvas.drawRect(bounds, paint);
        }

        private LinearGradient horizontal(float width, int[] colors, float[] stops) {
            return new LinearGradient(0, 0, width, 0, colors, stops, Shader.TileMode.CLAMP);
        }

        private RadialGradient bloom(float width, float height, int middle, int edge) {
            return new RadialGradient(width * .88f, height * .14f, width * .72f, middle, edge, Shader.TileMode.CLAMP);
        }

        private void makeOrbits(float width, float height) {
            float radius = Math.min(width * .43f, height * .71f);
            for (int ring = 0; ring < 35; ring++) {
                float fraction = ring / 34f;
                Path path = new Path();
                for (int step = 0; step <= 155; step++) {
                    double angle = step * Math.PI * 2 / 155;
                    float distance = radius * (.25f + fraction * .8f);
                    double ripple = 1 + .17 * Math.sin(angle * 3 + fraction * 2.3);
                    float x = (float) (width * .77f + Math.cos(angle) * distance * ripple + fraction * width * .11f);
                    float y = (float) (height * .54f + Math.sin(angle) * distance * ripple * .69 - Math.cos(angle) * distance * .27);
                    if (step == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                contours.add(path);
            }
        }

        private void makeRibbons(float width, float height) {
            for (int number = 0; number < 32; number++) {
                float offset = number * height / 49;
                Path path = new Path();
                path.moveTo(width * .40f, height + offset);
                path.cubicTo(width * .64f, height - offset * .26f, width * .54f, height * .34f - offset,
                        width * .87f, height * .42f - offset * .5f);
                path.cubicTo(width, height * .46f - offset * .6f, width * .89f, height * .84f - offset,
                        width * 1.15f, height * .8f - offset * .58f);
                contours.add(path);
            }
        }
    }

    private static Bitmap makeGrain() {
        int size = 128;
        int[] pixels = new int[size * size];
        Random random = new Random(2517);
        for (int i = 0; i < pixels.length; i++) {
            int value = random.nextBoolean() ? 0xffffff : 0x000000;
            int alpha = random.nextInt(32);
            pixels[i] = (alpha << 24) | value;
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
    }
}
