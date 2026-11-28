package app.finaxce;

import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.PathInterpolator;

final class Motion {
    private static final PathInterpolator ENTER = new PathInterpolator(.23f, 1f, .32f, 1f);
    private static final PathInterpolator MOVE = new PathInterpolator(.77f, 0f, .175f, 1f);
    private static final int PRESS_MS = 120;
    private static final int TAB_MS = 145;
    private static final int CHART_MS = 160;
    private static final int THEME_MS = 250;

    private Motion() {}

    static void press(View view) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        StateListAnimator state = new StateListAnimator();
        state.addState(new int[] {android.R.attr.state_pressed, android.R.attr.state_enabled}, scale(view, .97f));
        state.addState(new int[] {}, scale(view, 1f));
        view.setStateListAnimator(state);
    }

    private static ObjectAnimator scale(View view, float target) {
        ObjectAnimator animation = ObjectAnimator.ofPropertyValuesHolder(view,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, target),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, target));
        animation.setInterpolator(ENTER);
        animation.setDuration(PRESS_MS);
        return animation;
    }

    static void screen(View view) {
        fadeIn(view, .78f, TAB_MS);
    }

    static void chart(View outgoing, View incoming) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        incoming.setAlpha(.35f);
        incoming.animate().alpha(1f).setDuration(CHART_MS).setInterpolator(ENTER).start();
        outgoing.animate().alpha(0f).setDuration(CHART_MS).setInterpolator(ENTER)
                .withEndAction(() -> {
                    if (outgoing.getParent() instanceof android.view.ViewGroup) {
                        ((android.view.ViewGroup) outgoing.getParent()).removeView(outgoing);
                    }
                }).start();
    }

    static void revealTheme(View overlay, Runnable complete) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            complete.run();
            return;
        }
        overlay.animate().alpha(0f).setDuration(THEME_MS).setInterpolator(MOVE)
                .withEndAction(complete).start();
    }

    private static void fadeIn(View view, float startAlpha, int duration) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        view.setAlpha(startAlpha);
        view.animate().alpha(1f).setDuration(duration).setInterpolator(ENTER).start();
    }
}
