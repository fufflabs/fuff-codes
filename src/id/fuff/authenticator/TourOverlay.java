package id.fuff.authenticator;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import static id.fuff.authenticator.FuffUi.*;

/** A single moving spotlight on live controls. There is no example account in this view. */
final class TourOverlay extends FrameLayout {
    enum Step {
        ADD(Dock.CODES, "Code hinzufügen", "Scanne einen QR-Code oder gib den Schlüssel ein."),
        COPY(Dock.CODES, "Dein Einmalcode", "Tippe auf die Zahl zum Kopieren. Wische über den Namen für Aktionen oder halte ihn zum Verschieben gedrückt."),
        FILTER(Dock.CODES, "Schnell finden", "Suche einen Dienst oder filtere nach Gruppe und Favoriten."),
        PROFILE(Dock.PROFILE, "Dein Profil", "Hier siehst du deine Fuff ID. Die Codes bleiben auf dem Gerät."),
        LOCK(Dock.SETTINGS, "App sperren", "Entsperre deine Codes mit der Gerätesperre oder per Fingerabdruck."),
        BACKUP(Dock.SETTINGS, "Neues Handy?", "Sichere die Codes als Datei. Bewahre das Passwort getrennt auf."),
        HELP(Dock.SETTINGS, "Hilfe jederzeit", "Tippe für Hilfe oder eine neue Tour auf Fuffel.");

        final int tab;
        final String title, text;
        Step(int tab, String title, String text) {
            this.tab = tab;
            this.title = title;
            this.text = text;
        }
    }

    interface Host {
        View target(Step step);
        boolean hasEntries();
        boolean hidden();
        void finishTour(boolean codeTip, boolean skipped);
    }

    private final FuffUi ui;
    private final Host host;
    private final ViewGroup background;
    private final boolean codeTip;
    private final List<Step> path = new ArrayList<>();
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hole = new Path();
    private final RectF outline = new RectF(), focus = new RectF();
    private final int[] coordinates = new int[2];
    private final int[] origin = new int[2];
    private View target;
    private final LinearLayout controls, actions;
    private final ScrollView description;
    private final TextView heading, copy, count;
    private final Button next, skip;
    private final ImageView cloud;
    private final LinearLayout progress;
    private final int inset;
    private int index;
    private boolean ready;
    private ValueAnimator move;
    private int generation;

    TourOverlay(FuffUi ui, ViewGroup base, Host host, boolean codeTip, int start) {
        super(ui.context);
        this.ui = ui;
        this.host = host;
        this.background = base;
        this.codeTip = codeTip;
        inset = ui.dp(14);
        if (!codeTip) path.add(Step.ADD);
        if (host.hasEntries()) {
            path.add(Step.COPY);
            path.add(Step.FILTER);
        }
        if (!codeTip) {
            path.add(Step.PROFILE);
            path.add(Step.LOCK);
            path.add(Step.BACKUP);
            path.add(Step.HELP);
        }
        if (path.isEmpty()) path.add(Step.ADD);
        index = Math.max(0, Math.min(start, path.size() - 1));
        setWillNotDraw(false);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        background.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        background.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        if (Build.VERSION.SDK_INT >= 31) {
            background.setRenderEffect(RenderEffect.createBlurEffect(
                    ui.dp(3), ui.dp(3), Shader.TileMode.CLAMP));
        }
        controls = ui.col();
        ui.pad(controls, 16, 13, 16, 10);
        progress = ui.row();
        for (int i = 0; i < path.size(); i++) {
            View mark = new View(getContext());
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, ui.dp(3), 1f);
            slot.setMarginStart(ui.dp(2));
            slot.setMarginEnd(ui.dp(2));
            progress.addView(mark, slot);
        }
        progress.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ui.add(controls, progress, 0);
        LinearLayout form = ui.col();
        count = ui.add(form, ui.center("", 13, SECONDARY, 550), 10);
        heading = ui.add(form, ui.center("", ui.large ? 19 : 21, WHITE, 680), 5);
        heading.setAccessibilityHeading(true);
        copy = ui.note(form, "", 6);
        description = ui.scroll(form);
        description.setVerticalScrollBarEnabled(true);
        description.setFillViewport(false);
        // Only the explanation scrolls. Even a very small window must keep both actions reachable.
        controls.addView(description, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
        actions = ui.add(controls, ui.col(), 12);
        actions.setGravity(Gravity.CENTER);
        next = ui.action("Weiter", 0, true, this::advance);
        skip = ui.quiet("Überspringen", () -> host.finishTour(codeTip, true));
        controls.setBackground(ui.shape(0xff202026, 25, 0x24ffffff));
        controls.setClipToOutline(true);
        controls.setAlpha(0f);
        addView(controls, new LayoutParams(MATCH, WRAP));
        cloud = ui.cloud(NORMAL);
        cloud.setVisibility(ui.showCloud() ? INVISIBLE : GONE);
        addView(cloud, new LayoutParams(ui.dp(80), ui.dp(57)));
        post(this::step);
    }

    boolean isTip() { return codeTip; }
    int current() { return index; }

    void back() {
        if (!ready) return;
        if (index == 0) host.finishTour(codeTip, true);
        else { index--; step(); }
    }

    private void advance() {
        if (!ready) return;
        if (index == path.size() - 1) host.finishTour(codeTip, false);
        else { index++; step(); }
    }

    private void step() {
        if (getParent() == null) return;
        int n = ++generation;
        ready = false;
        Step item = path.get(index);
        boolean last = index == path.size() - 1;
        host.target(item);
        count.setText("Schritt " + (index + 1) + " von " + path.size());
        for (int i = 0; i < path.size(); i++)
            progress.getChildAt(i).setBackground(ui.shape(i <= index ? LILAC : 0xff43434b, 3));
        heading.setText(item.title);
        copy.setText(item == Step.HELP && !ui.showCloud()
                ? "Hier findest du Antworten und kannst die Tour neu starten."
                : item == Step.COPY && host.hidden()
                ? "Einmal tippen zeigt den Code. Zweimal tippen kopiert ihn." : item.text);
        next.setText(last ? "Zu meinen Codes" : "Weiter");
        skip.setVisibility(last ? GONE : VISIBLE);
        description.scrollTo(0, 0);
        if (ui.motion()) ui.appear(copy, 4, 195);
        postOnAnimation(() -> seek(item, n, 0));
    }

    private void seek(Step item, int n, int attempt) {
        if (n != generation || getParent() == null) return;
        View anchor = host.target(item);
        if (anchor != null && anchor.isLaidOut() && anchor.isShown()) {
            anchor.requestRectangleOnScreen(new Rect(0, 0, anchor.getWidth(), anchor.getHeight()), true);
            postOnAnimation(() -> {
                if (n != generation || getParent() == null) return;
                if (anchor.isShown() && anchor.getLocalVisibleRect(new Rect())) locate(anchor);
                else retry(item, n, attempt);
            });
        } else retry(item, n, attempt);
    }

    private void retry(Step item, int n, int attempt) {
        if (attempt < 5) postOnAnimation(() -> seek(item, n, attempt + 1));
        else if (index < path.size() - 1) { index++; step(); }
        else host.finishTour(codeTip, false);
    }

    private void layoutActions(int width, int room) {
        boolean sideBySide = skip.getVisibility() == VISIBLE && (ui.compact || ui.large || room < ui.dp(330));
        actions.removeAllViews();
        if (sideBySide) {
            actions.setOrientation(LinearLayout.HORIZONTAL);
            ui.pad(skip, 2, 6, 2, 6);
            ui.pad(next, 5, 6, 5, 6);
            skip.setTextSize(14);
            int space = width - controls.getPaddingLeft() - controls.getPaddingRight() - ui.dp(5);
            int label = (int)Math.ceil(skip.getPaint().measureText(skip.getText().toString()));
            int share = Math.min(Math.round(space * .59f), Math.max(space / 2, label + ui.dp(9)));
            actions.addView(skip, share, WRAP);
            ui.gapHorizontal(actions, 5);
            actions.addView(next, weight());
        } else {
            actions.setOrientation(LinearLayout.VERTICAL);
            skip.setTextSize(15);
            ui.pad(next, 12, 10, 12, 10);
            ui.add(actions, next, 0);
            ui.add(actions, skip, 2);
        }
    }

    private void locate(View anchor) {
        if (move != null) move.cancel();
        if (getHeight() <= 0 || getWidth() <= 0) return;
        Rect local = new Rect();
        if (!anchor.getLocalVisibleRect(local) || local.isEmpty()) { step(); return; }
        if (path.get(index) == Step.FILTER) local.intersect(anchor.getPaddingLeft(), anchor.getPaddingTop(),
                anchor.getWidth() - anchor.getPaddingRight(), anchor.getHeight() - anchor.getPaddingBottom());
        target = anchor;
        anchor.getLocationInWindow(coordinates);
        getLocationInWindow(origin);
        focus.set(local);
        focus.offset(coordinates[0] - origin[0], coordinates[1] - origin[1]);
        float pad = ui.dp(3);
        focus.inset(-pad, -pad);
        focus.intersect(2, 2, getWidth() - 2, getHeight() - 2);
        boolean first = outline.isEmpty();
        RectF from = first ? new RectF(focus) : new RectF(outline);
        int width = Math.min(ui.dp(410), getWidth() - 2 * inset);
        int above = (int)focus.top - inset * 2;
        int below = getHeight() - (int)focus.bottom - inset * 2;
        boolean top = above >= below;
        int room = Math.max(above, below);
        // Keep the heading and actions at the same scale while giving copy more room on compact screens.
        boolean tight = ui.large && room < ui.dp(330);
        count.setVisibility(tight ? GONE : VISIBLE);
        copy.setLineSpacing(ui.dp(tight ? 2 : 4), 1f);
        boolean returningHome = path.get(index) == Step.HELP && ui.showCloud();
        layoutActions(width, room);
        boolean showCloud = ui.showCloud() && (room >= ui.dp(225) || returningHome);
        int cloudGap = !showCloud || returningHome ? 0 : ui.dp(room < ui.dp(305) ? 35 : 52);
        int limit = Math.max(Math.min(getHeight() - 2 * inset, ui.dp(168)), room - cloudGap);
        controls.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        int height = controls.getMeasuredHeight();
        int dest = top ? (int)focus.top - inset - height : (int)focus.bottom + inset;
        dest += top ? -cloudGap : cloudGap;
        dest = Math.max(inset, Math.min(dest, getHeight() - inset - height));
        float oldY = controls.getY();
        LayoutParams p = new LayoutParams(width, height, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        controls.setLayoutParams(p);
        controls.setTranslationY(dest);
        controls.setAlpha(1f);
        float startY = first ? dest + ui.dp(14) : oldY;
        float startX = cloud.getVisibility() == VISIBLE ? cloud.getX() : (getWidth() - ui.dp(80)) / 2f;
        float startCloudY = cloud.getVisibility() == VISIBLE ? cloud.getY() : getHeight() * .54f;
        float endX = Math.max(inset, Math.min(focus.centerX() - ui.dp(40), getWidth() - inset - ui.dp(80)));
        float endCloudY = (returningHome ? focus.centerY()
                : top ? dest + height + cloudGap / 2f : dest - cloudGap / 2f) - ui.dp(28.5f);
        if (returningHome) endX = focus.centerX() - ui.dp(40);
        final float cloudX = endX;
        float startScale = cloud.getScaleX();
        float endScale = returningHome ? .61f : room < ui.dp(305) ? .65f : 1f;
        cloud.setVisibility(showCloud ? VISIBLE : GONE);
        if (ui.motion()) {
            float endY = dest;
            move = ValueAnimator.ofFloat(0f, 1f);
            move.setDuration(first ? 315 : 350);
            move.setInterpolator(EASE);
            move.addUpdateListener(a -> {
                float t = (float)a.getAnimatedValue();
                outline.set(lerp(from.left, focus.left, t), lerp(from.top, focus.top, t),
                        lerp(from.right, focus.right, t), lerp(from.bottom, focus.bottom, t));
                controls.setTranslationY(lerp(startY, endY, t));
                if (first) controls.setAlpha(t);
                if (showCloud) {
                    cloud.setX(lerp(startX, cloudX, t));
                    cloud.setScaleX(lerp(startScale, endScale, t));
                    cloud.setScaleY(lerp(startScale, endScale, t));
                    cloud.setY(lerp(startCloudY, endCloudY, t) - ui.dp(22) * 4 * t * (1 - t));
                    cloud.setRotation((cloudX < startX ? -9 : 9) * 4 * t * (1 - t));
                }
                invalidate();
            });
            move.start();
        } else {
            outline.set(focus);
            cloud.setX(cloudX);
            cloud.setScaleX(endScale);
            cloud.setScaleY(endScale);
            cloud.setY(endCloudY);
            invalidate();
        }
        ready = true;
        controls.setAccessibilityPaneTitle(heading.getText());
        heading.announceForAccessibility(count.getText() + ". " + heading.getText() + ". " + copy.getText());
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (outline.isEmpty() || target == null) { canvas.drawColor(0x94000000); return; }
        float r = Math.min(ui.dp(path.get(index) == Step.ADD || path.get(index) == Step.HELP ? 30 : 19), outline.height() / 2);
        hole.reset();
        hole.addRoundRect(outline, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipOutPath(hole);
        canvas.drawColor(0xb5030305);
        canvas.restore();
        canvas.save();
        canvas.clipPath(hole);
        canvas.clipRect(focus);
        canvas.drawColor(SURFACE);
        target.getLocationInWindow(coordinates);
        canvas.translate(coordinates[0] - origin[0], coordinates[1] - origin[1]);
        if (path.get(index) != Step.HELP || !ui.showCloud()) target.draw(canvas);
        canvas.restore();
        brush.setColor(LILAC);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(ui.dp(1.7f));
        canvas.drawRoundRect(outline, r, r, brush);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (oldHeight > 0 && (height != oldHeight || width != oldWidth)) post(this::step);
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        if (move != null) move.cancel();
        if (Build.VERSION.SDK_INT >= 31) background.setRenderEffect(null);
        background.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        background.setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        super.onDetachedFromWindow();
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
}
