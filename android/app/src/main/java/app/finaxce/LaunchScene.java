package app.finaxce;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class LaunchScene {
    private LaunchScene() {}

    static FrameLayout mark(UiKit ui) {
        FrameLayout frame = new FrameLayout(ui.context);
        frame.setBackgroundResource(R.drawable.finaxce_mark_background);
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        frame.addView(mascot(ui), new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
        return frame;
    }

    static void show(FrameLayout shell, UiKit ui) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        FrameLayout scene = new FrameLayout(ui.context);
        scene.setBackgroundColor(ui.context.getColor(R.color.launch_background));
        scene.setClickable(true);
        scene.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        View glow = new View(ui.context);
        GradientDrawable halo = new GradientDrawable();
        halo.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        halo.setGradientRadius(ui.dp(165));
        halo.setColors(new int[] {0x8c8455c8, 0x304b3970, Color.TRANSPARENT});
        glow.setBackground(halo);
        scene.addView(glow, centered(ui, 330));

        FrameLayout badge = new FrameLayout(ui.context);
        badge.setBackground(ui.block(0xff794ce5, 41));
        badge.setClipToOutline(true);
        View burst = new View(ui.context);
        burst.setBackgroundResource(R.drawable.finaxce_mark_background);
        badge.addView(burst, centered(ui, 206));
        ImageView mascot = mascot(ui);
        badge.addView(mascot, centered(ui, 132));
        scene.addView(badge, centered(ui, 146));

        TextView brand = ui.text("finaxce.", 31, 0xfff5ebff, true);
        brand.setLetterSpacing(-.07f);
        scene.addView(brand, new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER));

        shell.addView(scene, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
        ValueAnimator entrance = ValueAnimator.ofFloat(0f, 1f);
        entrance.setDuration(820);
        entrance.setInterpolator(input -> input);
        PathInterpolator settle = new PathInterpolator(.18f, .83f, .24f, 1f);
        setFrame(ui, scene, glow, badge, burst, mascot, brand, settle, 0f);
        entrance.addUpdateListener(animation -> setFrame(ui, scene, glow, badge, burst, mascot, brand, settle,
                (float) animation.getAnimatedValue()));
        entrance.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animator) {
                shell.removeView(scene);
            }
        });
        scene.postOnAnimation(entrance::start);
    }

    private static ImageView mascot(UiKit ui) {
        ImageView image = new ImageView(ui.context);
        image.setImageResource(R.drawable.finaxce_mascot);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private static FrameLayout.LayoutParams centered(UiKit ui, int size) {
        return new FrameLayout.LayoutParams(ui.dp(size), ui.dp(size), Gravity.CENTER);
    }

    private static void setFrame(UiKit ui, View scene, View glow, View badge, View burst, View mascot, View brand,
                                 PathInterpolator settle, float progress) {
        float arrival = settle.getInterpolation(Math.min(1f, progress / .65f));
        float title = settle.getInterpolation(Math.max(0f, Math.min(1f, (progress - .15f) / .5f)));
        float departure = Math.max(0f, (progress - .70f) / .30f);
        float scale = .83f + arrival * .17f + departure * .07f;
        badge.setScaleX(scale);
        badge.setScaleY(scale);
        mascot.setRotation(-11f * (1f - arrival));
        mascot.setTranslationY(ui.dp(7) * (1f - arrival));
        burst.setRotation(-23f * (1f - arrival) + 8f * departure);
        glow.setAlpha(.35f + .65f * arrival);
        glow.setScaleX(.82f + .24f * arrival);
        glow.setScaleY(.82f + .24f * arrival);
        brand.setAlpha(title);
        brand.setTranslationY(ui.dp(97) + ui.dp(10) * (1f - title));
        scene.setAlpha(1f - departure * departure);
    }
}
