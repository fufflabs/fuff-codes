package id.fuff.authenticator;

import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import static id.fuff.authenticator.FuffUi.*;

/** Single in-window modal surface. The activity's secure window protects every sheet. */
final class Sheets {
    private final FuffUi ui;
    private final FrameLayout root;
    private final View behind;
    private FrameLayout scrim;
    private ScrollView scroll;
    private LinearLayout panel;
    private View lastFocus;
    private Runnable back;
    private boolean closing;
    private Runnable onClose;

    Sheets(FuffUi ui, FrameLayout root, View behind) {
        this.ui = ui;
        this.root = root;
        this.behind = behind;
    }

    boolean showing() { return scrim != null; }
    boolean acceptingInput() { return showing() && !closing; }

    LinearLayout open(String title) { return open(title, null); }

    LinearLayout open(String title, Runnable previous) {
        boolean replacing = showing();
        if (replacing) clear(false);
        else lastFocus = root.findFocus();
        closing = false;
        back = previous;
        if (lastFocus != null) ui.keyboard(lastFocus, false);
        behind.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ((ViewGroup) behind).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        FrameLayout mask = new FrameLayout(ui.context);
        scrim = mask;
        mask.setBackgroundColor(0x98000000);
        mask.setClickable(true);
        mask.setOnClickListener(v -> dismiss());
        mask.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        // Keep the title and close button reachable when a form scrolls above the keyboard.
        panel = ui.col();
        panel.setBackground(ui.shape(0xff17171b, 28, HAIRLINE));
        panel.setClipToOutline(true);
        panel.setClickable(true);
        panel.setAccessibilityPaneTitle(title);
        LinearLayout form = ui.col();
        ui.pad(form, ui.margin, 0, ui.margin, 24);
        form.setGravity(Gravity.CENTER_HORIZONTAL);
        form.setClickable(true);
        form.setFocusableInTouchMode(true);
        LinearLayout bar = ui.row();
        ui.pad(bar, ui.margin, 11, ui.margin, 3);
        if (previous != null) {
            bar.addView(ui.iconButton("Zurück", R.drawable.ic_arrow_left, TRANSPARENT, WHITE, this::goBack),
                    ui.dp(48), ui.dp(48));
        } else bar.addView(new Space(ui.context), ui.dp(48), ui.dp(48));
        TextView heading = ui.center(title, 19, WHITE, 680);
        heading.setAccessibilityHeading(true);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heading.setContentDescription(title);
        bar.addView(heading, weight());
        bar.addView(ui.iconButton("Schließen", R.drawable.ic_x, RAISED, WHITE, this::dismiss),
                ui.dp(48), ui.dp(48));
        ui.add(panel, bar, 0);
        enablePullToClose(bar, panel, mask);
        scroll = ui.scroll(form);
        scroll.setFillViewport(false);
        panel.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
        int width = Math.min(root.getWidth() > 0 ? root.getWidth() : ui.context.getResources()
                .getDisplayMetrics().widthPixels, ui.dp(520));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(width - ui.dp(12), WRAP,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        p.setMargins(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(6));
        mask.addView(panel, p);
        root.addView(mask, full());
        form.requestFocus();
        if (ui.motion()) {
            if (!replacing) {
                mask.setAlpha(0f);
                mask.animate().alpha(1).setDuration(175).setInterpolator(EASE).start();
            }
            ui.appear(panel, replacing ? 16 : 54, replacing ? 185 : 285);
        }
        heading.post(() -> {
            if (mask == scrim) heading.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        });
        return form;
    }

    private void enablePullToClose(View header, View surface, View mask) {
        int slop = ViewConfiguration.get(ui.context).getScaledTouchSlop();
        header.setOnTouchListener(new View.OnTouchListener() {
            private float down;
            private boolean dragging;

            @Override public boolean onTouch(View v, MotionEvent event) {
                if (scrim != mask || closing) return false;
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down = event.getRawY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float delta = Math.max(0, event.getRawY() - down);
                        if (!dragging && delta < slop) return true;
                        if (!dragging) {
                            surface.animate().cancel();
                            mask.animate().cancel();
                            surface.setAlpha(1);
                            dragging = true;
                        }
                        surface.setTranslationY(delta);
                        mask.setAlpha(1 - .42f * Math.min(1, delta / Math.max(1, surface.getHeight())));
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!dragging) return true;
                        if (event.getActionMasked() == MotionEvent.ACTION_UP &&
                                surface.getTranslationY() > Math.min(ui.dp(104), surface.getHeight() * .28f)) {
                            dismiss();
                        } else if (ui.motion()) {
                            mask.animate().alpha(1).setInterpolator(EASE).setDuration(170).start();
                            surface.animate().translationY(0).setDuration(190).setInterpolator(EASE).start();
                        } else {
                            mask.setAlpha(1);
                            surface.setTranslationY(0);
                        }
                        return true;
                    default: return true;
                }
            }
        });
    }

    void onClose(Runnable runnable) { onClose = runnable; }

    void reveal(View v) {
        v.post(() -> {
            if (!v.isAttachedToWindow()) return;
            v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), !ui.motion());
        });
    }

    void goBack() {
        if (closing) return;
        if (back == null) dismiss();
        else back.run();
    }

    void dismiss() {
        if (!showing() || closing) return;
        if (!ui.motion()) { clear(true); return; }
        closing = true;
        FrameLayout old = scrim;
        ui.keyboard(scrim, false);
        panel.animate().translationYBy(ui.dp(53)).alpha(0).setDuration(155).setInterpolator(EXIT).start();
        old.animate().alpha(0).setDuration(185).setInterpolator(EXIT).withEndAction(() -> {
            if (old == scrim) clear(true);
        }).start();
    }

    void closeNow() {
        if (showing()) clear(true);
    }

    private void clear(boolean restore) {
        FrameLayout old = scrim;
        scrim = null;
        old.animate().cancel();
        panel.animate().cancel();
        ui.keyboard(old, false);
        root.removeView(old);
        scroll = null;
        panel = null;
        back = null;
        closing = false;
        Runnable listener = onClose;
        onClose = null;
        if (restore) {
            behind.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            ((ViewGroup) behind).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            if (lastFocus != null && lastFocus.isShown() && !(lastFocus instanceof EditText)) lastFocus.requestFocus();
            lastFocus = null;
        }
        if (listener != null) listener.run();
    }

    void confirm(String title, String detail, String action, Runnable proceed) {
        LinearLayout form = open(title);
        ui.note(form, detail, 18);
        Button yes = ui.add(form, ui.action(action, 0, false, () -> {
            closeNow();
            proceed.run();
        }), 24);
        yes.setBackground(ui.ripple(0xff40252b, 30));
        yes.setTextColor(RED);
        ui.add(form, ui.quiet("Abbrechen", this::dismiss), 6);
    }
}
