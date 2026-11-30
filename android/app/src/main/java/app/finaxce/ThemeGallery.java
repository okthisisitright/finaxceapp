package app.finaxce;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Log;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

final class ThemeGallery {
    enum Scene { HERO, ACTIVITY, BUDGETS, ACCOUNTS, FEATURE, CLOSING, BUDGET_END, ACCOUNTS_END, WIDGET_QUICK, WIDGET_BUDGET }

    private static final Executor DECODER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Finaxce theme art");
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // Only the main thread publishes images, subscribes views, and updates the cache.
    private final LruCache<String, Bitmap> ready = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };
    private final Map<String, List<WeakReference<Plate>>> loading = new HashMap<>();

    static boolean hasArtwork(Appearance theme) {
        return theme == Appearance.MYSTERY || theme == Appearance.GRID_LEGENDS;
    }

    static GradientDrawable backdrop(Appearance theme, float radius) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {theme.heroBase, theme == Appearance.MYSTERY ? 0xff673663 : 0xff573030});
        drawable.setCornerRadius(radius);
        return drawable;
    }

    static Bitmap widget(Context context, Appearance appearance, boolean budget) {
        return decode(context, path(appearance, budget ? Scene.WIDGET_BUDGET : Scene.WIDGET_QUICK), false);
    }

    private static String path(Appearance appearance, Scene scene) {
        String folder = appearance == Appearance.MYSTERY ? "mystery" : "grid";
        return "theme-art/" + folder + "/" + scene.name().toLowerCase(Locale.ROOT) + ".webp";
    }

    private void load(Plate view) {
        String key = view.path + (view.preview ? "#preview" : "");
        Bitmap cached = ready.get(key);
        if (cached != null) {
            view.display(cached);
            return;
        }

        WeakReference<Plate> subscriber = new WeakReference<>(view);
        List<WeakReference<Plate>> subscribers = loading.get(key);
        if (subscribers != null) {
            subscribers.add(subscriber);
            return;
        }
        List<WeakReference<Plate>> waiting = new ArrayList<>();
        waiting.add(subscriber);
        loading.put(key, waiting);
        Context context = view.getContext().getApplicationContext();
        String path = view.path;
        boolean preview = view.preview;
        DECODER.execute(() -> {
            Bitmap image = decode(context, path, preview);
            MAIN.post(() -> {
                List<WeakReference<Plate>> targets = loading.remove(key);
                if (image == null) return;
                ready.put(key, image);
                for (WeakReference<Plate> target : targets) {
                    Plate plate = target.get();
                    if (plate != null) plate.display(image);
                }
            });
        });
    }

    private static Bitmap decode(Context context, String path, boolean preview) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = preview ? 2 : 1;
        try (InputStream stream = context.getAssets().open(path)) {
            Bitmap bitmap = BitmapFactory.decodeStream(stream, null, options);
            if (bitmap != null) bitmap.prepareToDraw();
            return bitmap;
        } catch (IOException exception) {
            Log.w("Finaxce", "Cannot load theme artwork " + path, exception);
            return null;
        }
    }

    View plate(Context context, Appearance appearance, Scene scene) {
        return new Plate(context, appearance, scene, false);
    }

    View preview(Context context, Appearance appearance) {
        return new Plate(context, appearance, Scene.HERO, true);
    }

    private final class Plate extends View {
        private final String path;
        private final boolean preview;
        private final Scene scene;
        private final boolean fullBleed;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF target = new RectF();
        private Bitmap bitmap;
        private boolean requested;

        Plate(Context context, Appearance appearance, Scene scene, boolean preview) {
            super(context);
            path = path(appearance, scene);
            this.scene = scene;
            this.preview = preview;
            fullBleed = appearance == Appearance.MYSTERY || scene == Scene.HERO
                    || scene == Scene.FEATURE || scene == Scene.CLOSING;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (scene == Scene.HERO) setBackgroundColor(appearance.heroBase);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (requested) return;
            requested = true;
            load(this);
        }

        private void display(Bitmap image) {
            bitmap = image;
            align(getWidth(), getHeight());
            invalidate();
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            align(width, height);
        }

        private void align(int width, int height) {
            if (bitmap == null || width == 0 || height == 0) return;
            float scaleX = (float) width / bitmap.getWidth();
            float scaleY = (float) height / bitmap.getHeight();
            float scale = fullBleed ? Math.max(scaleX, scaleY) : Math.min(scaleX, scaleY);
            float imageWidth = bitmap.getWidth() * scale;
            float imageHeight = bitmap.getHeight() * scale;
            float left = (width - imageWidth) * (scene == Scene.HERO || !fullBleed ? 1f : .5f);
            float top = (height - imageHeight) * .5f;
            target.set(left, top, left + imageWidth, top + imageHeight);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (bitmap != null) canvas.drawBitmap(bitmap, null, target, paint);
        }
    }
}
