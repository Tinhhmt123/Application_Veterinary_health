package com.example.healthy_pet.ui.component;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import com.example.healthy_pet.R;
import java.util.ArrayList;
import java.util.List;

/**
 * Thanh điều hướng dưới phẳng 5 cột theo thiết kế Google Stitch (Material 3 Navigation Bar):
 * - Nền phẳng kèm đường kẻ mảnh phía trên, tự động thích ứng Light Mode & Dark Mode.
 * - Mọi tab đều hiển thị rõ icon + nhãn chữ 11sp bên dưới.
 * - Tab đang chọn có viên thuốc (pill) bo tròn nền secondary-container ôm quanh icon
 *   với hiệu ứng nở mượt khi chuyển tab.
 */
public class StitchBottomNavView extends View {

    public static final class NavItem {
        @DrawableRes
        public final int iconRes;
        public final String title;

        public NavItem(@DrawableRes int iconRes, @NonNull String title) {
            this.iconRes = iconRes;
            this.title = title;
        }
    }

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private final List<NavItem> items = new ArrayList<>();
    private final List<Drawable> cachedDrawables = new ArrayList<>();
    private float[] itemProgress = new float[0];

    private int selectedIndex = 0;
    private int touchDownSlot = -1;
    private ValueAnimator transitionAnimator;
    private OnTabSelectedListener listener;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();

    private final Typeface boldTypeface = Typeface.create("sans-serif", Typeface.BOLD);
    private final Typeface normalTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public StitchBottomNavView(Context context) {
        super(context);
        init();
    }

    public StitchBottomNavView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public StitchBottomNavView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(true);
        setFocusable(true);
        setWillNotDraw(false);

        bgPaint.setStyle(Paint.Style.FILL);
        dividerPaint.setStyle(Paint.Style.STROKE);
        pillPaint.setStyle(Paint.Style.FILL);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(sp(11f));
    }

    public void setupTabs(@NonNull List<NavItem> navItems, boolean adminTheme, int initialIndex) {
        items.clear();
        items.addAll(navItems);

        cachedDrawables.clear();
        for (NavItem item : items) {
            Drawable d = AppCompatResources.getDrawable(getContext(), item.iconRes);
            if (d != null) {
                d = DrawableCompat.wrap(d.mutate());
            }
            cachedDrawables.add(d);
        }

        int count = items.size();
        itemProgress = new float[count];
        int safeIndex = count > 0 ? Math.max(0, Math.min(initialIndex, count - 1)) : 0;
        selectedIndex = safeIndex;
        for (int i = 0; i < count; i++) {
            itemProgress[i] = (i == safeIndex) ? 1f : 0f;
        }
        invalidate();
    }

    public void setOnTabSelectedListener(@Nullable OnTabSelectedListener listener) {
        this.listener = listener;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void setSelectedIndex(int newIndex, boolean animate) {
        int count = items.size();
        if (count == 0) return;
        final int targetIndex = Math.max(0, Math.min(newIndex, count - 1));

        if (transitionAnimator != null && transitionAnimator.isRunning()) {
            transitionAnimator.cancel();
        }

        if (!animate || getWidth() == 0) {
            selectedIndex = targetIndex;
            for (int i = 0; i < count; i++) {
                itemProgress[i] = (i == targetIndex) ? 1f : 0f;
            }
            invalidate();
            return;
        }

        final float[] startProg = new float[count];
        System.arraycopy(itemProgress, 0, startProg, 0, count);
        selectedIndex = targetIndex;

        transitionAnimator = ValueAnimator.ofFloat(0f, 1f);
        transitionAnimator.setDuration(200L);
        transitionAnimator.setInterpolator(new DecelerateInterpolator(1.6f));
        transitionAnimator.addUpdateListener(anim -> {
            float fraction = (float) anim.getAnimatedValue();
            for (int i = 0; i < count; i++) {
                float goal = (i == targetIndex) ? 1f : 0f;
                itemProgress[i] = startProg[i] + (goal - startProg[i]) * fraction;
            }
            invalidate();
        });
        transitionAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (transitionAnimator != null && transitionAnimator.isRunning()) {
            transitionAnimator.cancel();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int count = items.size();
        int w = getWidth();
        int h = getHeight();
        if (count == 0 || w <= 0 || h <= 0) return;

        Context ctx = getContext();
        int bgColor = ContextCompat.getColor(ctx, R.color.stitch_nav_bg);
        int dividerColor = ContextCompat.getColor(ctx, R.color.stitch_nav_divider);
        int pillColor = ContextCompat.getColor(ctx, R.color.stitch_nav_pill);
        int activeColor = ContextCompat.getColor(ctx, R.color.stitch_nav_active);
        int inactiveColor = ContextCompat.getColor(ctx, R.color.stitch_nav_inactive);

        bgPaint.setColor(bgColor);
        canvas.drawRect(0f, 0f, w, h, bgPaint);

        float strokeW = Math.max(1f, dp(1f));
        dividerPaint.setStrokeWidth(strokeW);
        dividerPaint.setColor(dividerColor);
        canvas.drawLine(0f, strokeW * 0.5f, w, strokeW * 0.5f, dividerPaint);

        float slotW = (float) w / count;
        float pillCenterY = dp(23f);
        float pillHalfH = dp(15f);
        float maxPillHalfW = Math.min(dp(28f), slotW * 0.42f);
        float iconBaseSize = dp(21.5f);
        float labelBaselineY = h - dp(10.5f);

        for (int i = 0; i < count; i++) {
            float prog = itemProgress[i];
            float centerX = (i + 0.5f) * slotW;

            if (prog > 0.02f) {
                float curHalfW = maxPillHalfW * (0.55f + 0.45f * prog);
                pillRect.set(
                        centerX - curHalfW,
                        pillCenterY - pillHalfH,
                        centerX + curHalfW,
                        pillCenterY + pillHalfH
                );
                pillPaint.setColor(pillColor);
                pillPaint.setAlpha(Math.min(255, Math.round(255f * prog)));
                canvas.drawRoundRect(pillRect, pillHalfH, pillHalfH, pillPaint);
            }

            Drawable icon = cachedDrawables.get(i);
            if (icon != null) {
                int tint = blendColor(inactiveColor, activeColor, prog);
                DrawableCompat.setTint(icon, tint);
                float scale = 1.0f + 0.06f * prog;
                int halfIcon = Math.round((iconBaseSize * scale) * 0.5f);
                int cx = Math.round(centerX);
                int cy = Math.round(pillCenterY);
                icon.setBounds(cx - halfIcon, cy - halfIcon, cx + halfIcon, cy + halfIcon);
                icon.draw(canvas);
            }

            String title = items.get(i).title;
            if (title != null && !title.isEmpty()) {
                labelPaint.setTypeface(prog >= 0.5f ? boldTypeface : normalTypeface);
                labelPaint.setColor(blendColor(inactiveColor, activeColor, prog));
                canvas.drawText(title, centerX, labelBaselineY, labelPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int count = items.size();
        if (count == 0 || !isEnabled()) {
            return super.onTouchEvent(event);
        }

        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            if (y < 0 || y > getHeight()) return false;
            touchDownSlot = Math.max(0, Math.min((int) (x / ((float) getWidth() / count)), count - 1));
            return true;
        } else if (action == MotionEvent.ACTION_UP) {
            int upSlot = Math.max(0, Math.min((int) (x / ((float) getWidth() / count)), count - 1));
            if (upSlot == touchDownSlot && x >= 0 && x <= getWidth() && y >= 0 && y <= getHeight()) {
                playSoundEffect(SoundEffectConstants.CLICK);
                performClick();
                setSelectedIndex(upSlot, true);
                if (listener != null) {
                    listener.onTabSelected(upSlot);
                }
            }
            touchDownSlot = -1;
            return true;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            touchDownSlot = -1;
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private static int blendColor(int fromColor, int toColor, float ratio) {
        float c = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - c;
        int a = Math.round(Color.alpha(fromColor) * inv + Color.alpha(toColor) * c);
        int r = Math.round(Color.red(fromColor) * inv + Color.red(toColor) * c);
        int g = Math.round(Color.green(fromColor) * inv + Color.green(toColor) * c);
        int b = Math.round(Color.blue(fromColor) * inv + Color.blue(toColor) * c);
        return Color.argb(a, r, g, b);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }
}
