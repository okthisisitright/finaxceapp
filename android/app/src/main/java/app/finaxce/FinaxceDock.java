package app.finaxce;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import java.util.function.IntConsumer;

final class FinaxceDock extends FrameLayout {
    private static final String[] LABELS = {"Overview", "Activity", "Budgets", "Accounts"};
    private static final String[] DESCRIPTIONS = {"Overview", "Transactions", "Budgets", "Accounts"};
    private static final String[] ICONS = {"home", "transactions", "pie", "wallet"};

    private final UiKit ui;
    private final IntConsumer onSelect;
    private final FrameLayout[] tabs = new FrameLayout[4];
    private final FrameLayout add;
    private final Art.Icon[] tabIcons = new Art.Icon[4];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pill = new RectF();
    private final float[] stops = new float[4];
    private final float[] centers = new float[4];
    private final SpringAnimation settle;
    private final int slop;
    private final int maxVelocity;
    private int selected;
    private float position;
    private float activeWidth;
    private float circle;
    private float mid;
    private float downX;
    private float downY;
    private float dragOffset;
    private boolean onPlus;
    private boolean dragging;
    private VelocityTracker velocity;

    FinaxceDock(UiKit ui, int initial, IntConsumer onSelect, Runnable onAdd) {
        super(ui.context);
        this.ui = ui;
        this.onSelect = onSelect;
        selected = initial;
        position = initial;
        ViewConfiguration touch = ViewConfiguration.get(ui.context);
        slop = touch.getScaledTouchSlop();
        maxVelocity = touch.getScaledMaximumFlingVelocity();
        settle = new SpringAnimation(new FloatValueHolder(initial));
        settle.setMinValue(0f).setMaxValue(3f).setMinimumVisibleChange(.005f);
        settle.setSpring(new SpringForce(initial).setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
                .setStiffness(SpringForce.STIFFNESS_MEDIUM));
        settle.addUpdateListener((animation, value, velocity) -> move(value));
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        setBackground(ui.block(Appearance.alpha(ui.theme.surface, 239), ui.theme.line, 36));
        setElevation(ui.dp(2));

        for (int index = 0; index < tabs.length; index++) {
            final int page = index;
            FrameLayout tab = new FrameLayout(ui.context);
            tab.setFocusable(true);
            tab.setSelected(page == initial);
            tab.setContentDescription(DESCRIPTIONS[page]);
            tab.setBackground(ui.touch(0, 0, 30));
            tab.setOnClickListener(view -> activate(page, 0));
            Art.Icon icon = new Art.Icon(ui.context, ICONS[page], ui.theme.muted);
            tab.addView(icon, new LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
            tabs[page] = tab;
            tabIcons[page] = icon;
            addView(tab, new LayoutParams(ui.dp(48), ui.dp(50)));
        }

        add = new FrameLayout(ui.context);
        add.setFocusable(true);
        add.setContentDescription("Add transaction");
        add.setBackground(ui.touch(ui.theme.accent, ui.theme.accent, 30));
        add.addView(new Art.Icon(ui.context, "add", ui.theme.onAccent), new LayoutParams(ui.dp(31), ui.dp(31), Gravity.CENTER));
        add.setOnClickListener(view -> onAdd.run());
        Motion.press(add);
        addView(add, new LayoutParams(ui.dp(54), ui.dp(54)));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(ui.dp(68), MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        mid = getWidth() / 2f;
        float inner = ui.dp(36);
        float outer = ui.dp(10);
        float side = mid - inner - outer;
        circle = Math.min(ui.dp(49), Math.max(ui.dp(40), side * .46f));
        activeWidth = Math.max(circle + ui.dp(3), side - circle - ui.dp(2));
        stops[0] = outer + activeWidth / 2;
        stops[1] = mid - inner - activeWidth / 2;
        stops[2] = mid + inner + activeWidth / 2;
        stops[3] = getWidth() - outer - activeWidth / 2;
        add.setTranslationX(mid - add.getMeasuredWidth() / 2f - add.getLeft());
        add.setTranslationY(getHeight() / 2f - add.getMeasuredHeight() / 2f - add.getTop());
        arrange();
    }

    void select(int index) {
        if (selected != index) snap(index, 0);
    }

    private void activate(int index, float velocity) {
        snap(index, velocity);
        onSelect.accept(index);
    }

    private void snap(int index, float velocity) {
        selected = index;
        for (int i = 0; i < tabs.length; i++) tabs[i].setSelected(i == selected);
        settle.cancel();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            move(index);
            return;
        }
        settle.setStartValue(position).setStartVelocity(velocity);
        settle.animateToFinalPosition(index);
    }

    private void move(float value) {
        position = value;
        arrange();
        invalidate();
    }

    private void arrange() {
        if (getWidth() == 0) return;
        for (int index = 0; index < tabs.length; index++) {
            float amount = Math.max(0, 1 - Math.abs(index - position));
            boolean outer = index == 0 || index == 3;
            int direction = index <= 1 ? -1 : 1;
            float activeOther = Math.max(0, 1 - Math.abs((index ^ 1) - position));
            float freeCenter = outer
                    ? direction < 0 ? ui.dp(10) + circle / 2 : getWidth() - ui.dp(10) - circle / 2
                    : mid + direction * (ui.dp(36) + circle / 2);
            float between = mid + direction * (ui.dp(36) + (activeWidth + circle) / 4f);
            centers[index] = mix(mix(between * .26f + freeCenter * .74f, freeCenter, activeOther), stops[index], amount);
            FrameLayout tab = tabs[index];
            float labelWidth = labelWidth(index);
            boolean inline = activeWidth >= labelWidth + ui.dp(25);
            float iconX = centers[index] - (inline ? (labelWidth + ui.dp(5)) * .5f * amount : 0);
            tab.setTranslationX(iconX - tab.getMeasuredWidth() / 2f - tab.getLeft());
            tab.setTranslationY(getHeight() / 2f - tab.getMeasuredHeight() / 2f - tab.getTop());
            tabIcons[index].setTranslationY(inline ? 0 : -ui.dp(6) * amount);
            float iconScale = inline ? 1 - .18f * amount : 1;
            tabIcons[index].setScaleX(iconScale);
            tabIcons[index].setScaleY(iconScale);
            tabIcons[index].color(Appearance.mix(ui.theme.muted, ui.theme.onAccent, amount));
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float y = getHeight() / 2f;
        paint.setColor(ui.theme.raised);
        for (float center : centers) canvas.drawCircle(center, y, circle / 2f, paint);

        int lower = Math.min(2, (int) position);
        float interpolation = position - lower;
        float center = mix(centers[lower], centers[lower + 1], interpolation);
        pill.set(center - activeWidth / 2, y - ui.dp(26), center + activeWidth / 2, y + ui.dp(26));
        paint.setColor(ui.theme.accent);
        canvas.drawRoundRect(pill, ui.dp(26), ui.dp(26), paint);

        for (int i = 0; i < tabs.length; i++) {
            float amount = Math.max(0, 1 - Math.abs(i - position));
            if (amount < .36f) continue;
            float width = labelWidth(i);
            boolean inline = activeWidth >= width + ui.dp(25);
            float opacity = Math.min(1, (amount - .36f) / .42f);
            paint.setColor(Appearance.alpha(ui.theme.onAccent, Math.round(255 * opacity)));
            paint.setTextAlign(Paint.Align.CENTER);
            float x = inline ? centers[i] + ui.dp(12) : centers[i];
            float baseline = inline ? y - (paint.ascent() + paint.descent()) / 2f : y + ui.dp(17);
            canvas.drawText(LABELS[i], x, baseline, paint);
        }
    }

    private float labelWidth(int index) {
        paint.setTypeface(ui.type.bold);
        paint.setTextSize(Math.min(ui.sp(11), activeWidth * .27f));
        float width = paint.measureText(LABELS[index]);
        float labelSpace = Math.max(1f, activeWidth - ui.dp(12));
        if (width > labelSpace) paint.setTextSize(paint.getTextSize() * labelSpace / width);
        return paint.measureText(LABELS[index]);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startTouch(event);
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && canDrag(event)) beginDrag();
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) finishTouch();
                return dragging;
            default:
                return false;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (velocity == null) startTouch(event);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && canDrag(event)) beginDrag();
                if (dragging) {
                    velocity.addMovement(event);
                    move(slot(event.getX() - dragOffset));
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    velocity.addMovement(event);
                    velocity.computeCurrentVelocity(1000, maxVelocity);
                    float vx = velocity.getXVelocity();
                    float projected = slot(event.getX() - dragOffset + vx * .09f);
                    activate(Math.round(projected), (slot(event.getX() + vx * .05f) - slot(event.getX())) * 20);
                } else if (!onPlus && Math.abs(event.getX() - downX) < slop && Math.abs(event.getY() - downY) < slop) {
                    performClick();
                    activate(Math.round(slot(event.getX())), 0);
                }
                finishTouch();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) snap(selected, 0);
                finishTouch();
                return true;
            default:
                return true;
        }
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private void startTouch(MotionEvent event) {
        finishTouch();
        downX = event.getX();
        downY = event.getY();
        onPlus = Math.abs(downX - mid) <= ui.dp(29);
        velocity = VelocityTracker.obtain();
        velocity.addMovement(event);
    }

    private boolean canDrag(MotionEvent event) {
        float dx = Math.abs(event.getX() - downX);
        return !onPlus && dx > slop && dx > 1.2f * Math.abs(event.getY() - downY);
    }

    private void beginDrag() {
        settle.cancel();
        dragging = true;
        int start = Math.min(2, (int) position);
        float center = mix(stops[start], stops[start + 1], position - start);
        dragOffset = Math.abs(downX - center) <= activeWidth / 2 ? downX - center : 0;
        getParent().requestDisallowInterceptTouchEvent(true);
    }

    private void finishTouch() {
        dragging = false;
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    private float slot(float x) {
        if (x <= stops[0]) return 0f;
        for (int i = 1; i < stops.length; i++) {
            if (x <= stops[i]) return i - 1 + (x - stops[i - 1]) / Math.max(1, stops[i] - stops[i - 1]);
        }
        return 3f;
    }

    private static float mix(float first, float second, float progress) {
        return first + (second - first) * progress;
    }

    @Override protected void onDetachedFromWindow() {
        settle.cancel();
        finishTouch();
        super.onDetachedFromWindow();
    }
}
