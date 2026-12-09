package id.fuff.authenticator;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;

final class TourOverlay extends FrameLayout {
    private final RectF focus;
    private final RectF outline = new RectF();
    private final Path cutout = new Path();
    private final RectF from;
    private final float previousCloudX, previousCloudY;
    private final View target;
    private final int clipLeft;
    private final int clipTop;
    private final ScrollView controls;
    private final ImageView cloud;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    TourOverlay(Context context, View background, View target, ScrollView controls, ImageView cloud, TourOverlay previous) {
        super(context);
        this.target = target;
        this.controls = controls;
        this.cloud = cloud;
        setWillNotDraw(false);
        setClickable(true);
        Rect visible = new Rect();
        target.getLocalVisibleRect(visible);
        clipLeft = visible.left;
        clipTop = visible.top;
        int[] targetPosition = new int[2];
        int[] backgroundPosition = new int[2];
        target.getLocationInWindow(targetPosition);
        background.getLocationInWindow(backgroundPosition);
        focus = new RectF(visible);
        focus.offset(targetPosition[0] - backgroundPosition[0],
                targetPosition[1] - backgroundPosition[1]);
        from = previous == null ? new RectF(focus) : new RectF(previous.outline);
        outline.set(from);
        previousCloudX = previous == null || previous.cloud == null ? Float.NaN : previous.cloud.getX();
        previousCloudY = previous == null || previous.cloud == null ? Float.NaN : previous.cloud.getY();
        if (Build.VERSION.SDK_INT >= 31) {
            background.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    dp(4), dp(4), android.graphics.Shader.TileMode.CLAMP));
        }
        addView(controls, new LayoutParams(-1, -2, Gravity.TOP));
        if (cloud != null) addView(cloud, new LayoutParams(dp(82), dp(59)));
        post(this::position);
    }

    private void position() {
        int inset = dp(14);
        LayoutParams panel = (LayoutParams) controls.getLayoutParams();
        panel.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        panel.width = Math.min(getWidth() - inset * 2, dp(440));
        int availableAbove = Math.max(0, (int) focus.top - inset * 2);
        int availableBelow = Math.max(0, getHeight() - (int) focus.bottom - inset * 2);
        boolean above = availableAbove > availableBelow;
        int available = above ? availableAbove : availableBelow;
        panel.height = Math.min(controls.getMeasuredHeight(), Math.max(dp(120), available));
        panel.topMargin = above ? Math.max(inset, (int) focus.top - inset - panel.height)
                : Math.max(inset, Math.min((int) focus.bottom + inset, getHeight() - panel.height - inset));
        controls.setLayoutParams(panel);
        if (ValueAnimator.areAnimatorsEnabled() && !from.equals(focus)) {
            // Fusch animates all four highlight bounds together over 200 ms.
            ValueAnimator move = ValueAnimator.ofFloat(0, 1);
            move.setDuration(220);
            move.setInterpolator(new PathInterpolator(.22f, 1, .36f, 1));
            move.addUpdateListener(animation -> {
                float t = (float) animation.getAnimatedValue();
                outline.set(lerp(from.left, focus.left, t), lerp(from.top, focus.top, t),
                        lerp(from.right, focus.right, t), lerp(from.bottom, focus.bottom, t));
                invalidate();
            });
            move.start();
        } else {
            outline.set(focus);
            invalidate();
        }
        if (cloud == null) return;
        float x = Math.max(inset, Math.min(focus.centerX() - dp(41), getWidth() - dp(82) - inset));
        float centered = (getWidth() - dp(82)) / 2f;
        float spot = panel.topMargin > focus.bottom ? focus.top - dp(62) : focus.bottom + dp(5);
        float y = Math.max(inset, Math.min(spot, getHeight() - dp(59) - inset));
        if (y < panel.topMargin + panel.height && y + dp(59) > panel.topMargin) {
            y = Math.max(inset, panel.topMargin - dp(64));
        }
        cloud.setX(x);
        cloud.setY(y);
        if (ValueAnimator.areAnimatorsEnabled()) {
            cloud.setX(Float.isNaN(previousCloudX) ? centered : previousCloudX);
            cloud.setY(Float.isNaN(previousCloudY) ? (getHeight() - dp(59)) / 2f : previousCloudY);
            cloud.setAlpha(.75f);
            cloud.animate().x(x).y(y).alpha(1).setDuration(250)
                    .setInterpolator(new PathInterpolator(.22f, 1, .36f, 1)).start();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius = dp(12);
        cutout.reset();
        cutout.addRoundRect(outline, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipOutPath(cutout);
        canvas.drawColor(0x8307060a);
        canvas.restore();
        canvas.save();
        canvas.clipPath(cutout);
        canvas.clipRect(focus);
        paint.setColor(0xff141217);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRect(focus, paint);
        canvas.translate(focus.left - clipLeft, focus.top - clipTop);
        target.draw(canvas);
        canvas.restore();
        paint.setColor(0xffd2b7ff);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2));
        canvas.drawRoundRect(outline, radius, radius, paint);
    }

    private static float lerp(float start, float end, float progress) {
        return start + (end - start) * progress;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
