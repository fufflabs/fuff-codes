package id.fuff.authenticator;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import static id.fuff.authenticator.FuffUi.*;

/** Decorative key cards, deliberately without sample account data. */
final class Emblem extends View {
    private final FuffUi ui;
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable key;
    private final boolean login;
    private final Shader fill = new LinearGradient(16, 20, 132, 108, 0xff33313c, 0xff19191e, Shader.TileMode.CLAMP);
    private final Shader glow = new RadialGradient(82, 64, 82, 0x3f935fe1, 0x00935fe1, Shader.TileMode.CLAMP);
    private float progress = 1f;
    private ValueAnimator intro;

    Emblem(FuffUi ui, boolean login) {
        super(ui.context);
        this.ui = ui;
        this.login = login;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        key = ui.glyph(R.drawable.ic_key_round, BLACK, 20);
        key.setBounds(39, 43, 57, 61);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!ui.motion()) return;
        progress = 0;
        intro = ValueAnimator.ofFloat(0, 1);
        intro.setDuration(490);
        intro.setInterpolator(EASE);
        intro.addUpdateListener(a -> {
            progress = (float)a.getAnimatedValue();
            invalidate();
        });
        intro.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (intro != null) intro.cancel();
        super.onDetachedFromWindow();
    }

    private void card(Canvas c, float degrees, float y, int color) {
        c.save();
        c.translate(0, y);
        c.rotate(degrees * progress, 82, 63);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(color);
        c.drawRoundRect(26, 28, 138, 103, 17, 17, brush);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth() / 164f, getHeight() / 126f);
        c.translate((getWidth() - s * 164) / 2f, (getHeight() - s * 126) / 2f);
        c.scale(s, s);
        brush.setShader(glow);
        brush.setStyle(Paint.Style.FILL);
        brush.setAlpha(255);
        c.drawCircle(82, 64, 81, brush);
        brush.setShader(null);
        card(c, -14f, -6 * progress, 0xff8362cc);
        card(c, 9f, -3 * progress, login ? MINT : LILAC);
        c.translate(0, 7 * progress);
        c.rotate(-3 * progress, 82, 63);
        brush.setShader(fill);
        c.drawRoundRect(26, 28, 138, 103, 17, 17, brush);
        brush.setShader(null);
        brush.setStyle(Paint.Style.STROKE);
        brush.setColor(0x33ffffff);
        brush.setStrokeWidth(1);
        c.drawRoundRect(26, 28, 138, 103, 17, 17, brush);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(MINT);
        c.drawCircle(48, 52, 14, brush);
        key.draw(c);
        brush.setColor(WHITE);
        for (int i = 0; i < 6; i++) c.drawCircle(44 + 14 * i + (i > 2 ? 6 : 0), 82, 4, brush);
        brush.setColor(0x55ffffff);
        c.drawRoundRect(100, 46, 124, 50, 2, 2, brush);
        c.drawRoundRect(108, 55, 124, 59, 2, 2, brush);
    }
}
