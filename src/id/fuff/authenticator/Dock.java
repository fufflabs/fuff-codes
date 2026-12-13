package id.fuff.authenticator;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.function.IntConsumer;
import static id.fuff.authenticator.FuffUi.*;

/** A persistent navigation control. Fuffel has its own touch region, clear of the list. */
final class Dock extends LinearLayout {
    static final int CODES = 0, PROFILE = 1, SETTINGS = 2;
    static final String[] TITLES = {"Codes", "Profil", "Einstellungen"};
    private static final int[] ICONS = {R.drawable.ic_key_round, R.drawable.ic_user_round, R.drawable.ic_settings};
    private final FuffUi ui;
    private final Track track;
    private final Button[] tabs = new Button[3];
    private final FrameLayout help;
    private final ImageView cloud;
    private ValueAnimator hover;
    private int selected;

    Dock(FuffUi ui, IntConsumer pick, Runnable showHelp) {
        super(ui.context);
        this.ui = ui;
        setGravity(Gravity.CENTER_VERTICAL);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x5809090b, 0xe509090b, BLACK}));
        // Keep the gaps inert, including the space between the tab bar and help.
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ui.pad(this, ui.compact ? 9 : 12, 6, ui.compact ? 9 : 12, 10);
        track = new Track(ui);
        track.setBackground(ui.shape(0xea1e1e23, 38, 0x2dffffff));
        track.setClipToOutline(true);
        ui.pad(track, 5, 5, 5, 5);
        LinearLayout items = ui.row();
        items.setGravity(Gravity.CENTER);
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            Button tab = new Button(getContext(), null, 0);
            tab.setAllCaps(false);
            tab.setGravity(Gravity.CENTER);
            tab.setIncludeFontPadding(false);
            tab.setTextSize(12);
            tab.setText(ui.large || ui.compact ? new String[]{"Codes", "Profil", "Optionen"}[i] : TITLES[i]);
            tab.setContentDescription(TITLES[i]);
            tab.setMinHeight(ui.dp(57));
            tab.setMinimumHeight(ui.dp(57));
            tab.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 550, false));
            tab.setCompoundDrawablePadding(ui.dp(4));
            tab.setBackground(ui.ripple(TRANSPARENT, 28));
            ui.pad(tab, 1, 7, 1, 7);
            tab.setOnClickListener(v -> pick.accept(index));
            tabs[i] = tab;
            if (getResources().getConfiguration().fontScale > 1.48f) tab.setText(null);
            items.addView(tab, new LayoutParams(0, WRAP, i == 2 ? 1.27f : 1f));
            tab.addOnLayoutChangeListener((v, l, t, r, b, pl, pt, pr, pb) -> {
                if (index == selected && (l != pl || r != pr || b != pb)) moveIndicator(false);
            });
        }
        track.addView(items, new FrameLayout.LayoutParams(MATCH, WRAP));
        addView(track, weight());
        help = new FrameLayout(getContext());
        help.setBackground(ui.ripple(0xea1e1e23, 40));
        cloud = ui.cloud(NORMAL);
        help.addView(cloud, new FrameLayout.LayoutParams(ui.dp(ui.compact ? 44 : 50), ui.dp(40), Gravity.CENTER));
        help.setContentDescription("Fuffel-Hilfe öffnen");
        help.setFocusable(true);
        help.setOnClickListener(v -> showHelp.run());
        int side = ui.dp(ui.compact ? 52 : 60);
        LayoutParams p = new LayoutParams(side, side);
        p.setMarginStart(ui.dp(8));
        addView(help, p);
        showHelp(ui.showCloud());
        select(CODES, false);
    }

    void select(int position, boolean animate) {
        selected = position;
        for (int i = 0; i < tabs.length; i++) {
            Button tab = tabs[i];
            boolean active = i == position;
            int color = active ? WHITE : SECONDARY;
            tab.setSelected(active);
            tab.setTextColor(color);
            tab.setCompoundDrawables(null, ui.glyph(ICONS[i], color, 21), null, null);
            if (active && animate && ui.motion()) {
                tab.setScaleX(.95f);
                tab.setScaleY(.95f);
                tab.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(EASE).start();
            }
        }
        moveIndicator(animate);
    }

    /** Animate just the pill's drawing bounds. Re-measuring all pages on every frame is expensive. */
    private static final class Track extends FrameLayout {
        private final Drawable fill;
        private float left, width;

        Track(FuffUi ui) {
            super(ui.context);
            fill = ui.shape(0xff3a3a43, 30, 0x14ffffff);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setWillNotDraw(false);
        }

        void place(float x, float w) {
            left = x;
            width = w;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            fill.setBounds(getPaddingLeft() + Math.round(left), getPaddingTop(),
                    getPaddingLeft() + Math.round(left + width), getHeight() - getPaddingBottom());
            fill.draw(canvas);
        }
    }

    private ValueAnimator glide;
    private void moveIndicator(boolean animate) {
        Button target = tabs[selected];
        if (target.getWidth() == 0) return;
        if (glide != null) glide.cancel();
        float start = track.left, end = target.getLeft();
        float oldSize = track.width;
        int newSize = target.getWidth();
        if (!animate || !ui.motion() || oldSize == 0) {
            track.place(end, newSize);
            return;
        }
        glide = ValueAnimator.ofFloat(0, 1);
        glide.setDuration(270);
        glide.setInterpolator(EASE);
        glide.addUpdateListener(a -> {
            float t = (float)a.getAnimatedValue();
            track.place(start + (end - start) * t, oldSize + (newSize - oldSize) * t);
        });
        glide.start();
    }

    View help() { return help; }

    void parkCloud(boolean tour) { cloud.setAlpha(tour ? 0f : 1f); }

    void showHelp(boolean visible) {
        help.setVisibility(visible ? VISIBLE : GONE);
        updateMotion();
    }

    void updateMotion() {
        if (hover != null) hover.cancel();
        cloud.setTranslationY(0);
        if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE || cloud.getAlpha() == 0 ||
                help.getVisibility() != VISIBLE || !ui.motion()) return;
        hover = ValueAnimator.ofFloat(0, -ui.dp(2.5f), 0);
        hover.setDuration(3600);
        hover.setRepeatCount(ValueAnimator.INFINITE);
        hover.addUpdateListener(a -> cloud.setTranslationY((float) a.getAnimatedValue()));
        hover.start();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (cloud != null) updateMotion();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (glide != null) glide.cancel();
        if (hover != null) hover.cancel();
    }
}
