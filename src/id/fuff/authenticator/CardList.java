package id.fuff.authenticator;

import android.view.*;
import android.widget.*;
import java.util.List;
import static id.fuff.authenticator.FuffUi.*;

/** Owns the pointer stream across ListView recycling, even during edge scrolling. */
final class CardList extends ListView {
    private final FuffUi ui;
    private final CodesPage.Host host;
    private final FrameLayout body;
    private final int slop, width;
    private List<Entry> all, shown;
    private Row pressed, opened;
    private CodeFace lift;
    private float downX, downY, finger, offset, start;
    private int from, target;
    private boolean swiping, consume;
    private final Runnable hold = this::beginDrag;
    private final Runnable scroll = this::edge;

    CardList(FuffUi ui, CodesPage.Host host, FrameLayout body) {
        super(ui.context);
        this.ui = ui;
        this.host = host;
        this.body = body;
        slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        width = ui.dp(ui.large ? 128 : 105);
    }

    void items(List<Entry> entries, List<Entry> visible) {
        all = entries;
        shown = visible;
    }

    final class Row extends FrameLayout {
        final CodeFace face = new CodeFace(ui, host, false);
        final TextView edit, delete;
        Entry entry;
        Row() {
            super(ui.context);
            edit = action("Bearbeiten", R.drawable.ic_pencil, 0xff393548, Gravity.LEFT);
            delete = action("Löschen", R.drawable.ic_trash_2, 0xffb52139, Gravity.RIGHT);
            face.setClickable(true);
            addView(face, MATCH, WRAP);
        }

        TextView action(String label, int icon, int color, int gravity) {
            TextView v = ui.center(label, 13, WHITE, 620);
            v.setBackground(ui.ripple(color, 19));
            v.setGravity(Gravity.CENTER);
            v.setCompoundDrawablesWithIntrinsicBounds(null, ui.glyph(icon, WHITE, 22), null, null);
            v.setCompoundDrawablePadding(ui.dp(6));
            v.setVisibility(INVISIBLE);
            v.setOnClickListener(button -> {
                if (opened != this || !isAttachedToWindow()) return;
                boolean remove = button == delete;
                if (!remove) closeRow();
                host.quick(entry, remove);
            });
            addView(v, new FrameLayout.LayoutParams(width - ui.dp(7), MATCH, gravity));
            return v;
        }

        void bind(Entry value) {
            if (opened == this && entry != value) opened = null;
            entry = value;
            face.bind(value);
            if (opened != this && !(pressed == this && swiping)) snap(0, false);
            animate().cancel();
            setTranslationY(0);
            setTag(null);
            setAlpha(1);
        }

        void show(float x) {
            edit.setVisibility(x > 0 ? VISIBLE : INVISIBLE);
            delete.setVisibility(x < 0 ? VISIBLE : INVISIBLE);
        }

        void snap(float x, boolean animate) {
            face.animate().cancel();
            if (x != 0) show(x);
            if (animate && ui.motion()) {
                face.animate().translationX(x).setDuration(185).setInterpolator(EASE)
                        .withEndAction(() -> show(x)).start();
            } else {
                face.setTranslationX(x);
                show(x);
            }
        }
    }

    void refreshLift(long now) {
        if (lift != null) lift.refresh(now);
    }

    private void closeRow() {
        if (opened != null) opened.snap(0, true);
        opened = null;
    }

    boolean cancelGesture() {
        boolean had = opened != null || swiping || lift != null;
        finish(false);
        closeRow();
        return had;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        float x = e.getX(), y = e.getY();
        if (action == MotionEvent.ACTION_DOWN) {
            consume = false;
            int pos = pointToPosition((int)x, (int)y);
            Row row = pos < 0 ? null : (Row)getChildAt(pos - getFirstVisiblePosition());
            if (opened != null && opened != row) closeRow();
            if (row != null) {
                float local = x - row.getLeft();
                float shift = row.face.getTranslationX();
                if (opened == row && (local < shift || local > row.getWidth() + shift))
                    return super.dispatchTouchEvent(e);
                if (row.face.header(local - shift, y - row.getTop())) {
                    pressed = row;
                    from = target = pos;
                    downX = x;
                    downY = finger = y;
                    offset = y - row.getTop();
                    start = shift;
                    if (opened == null && shown.size() > 1)
                        postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                } else if (opened != null) {
                    closeRow();
                    consume = true;
                }
            }
        }
        if (consume) return true;
        if (pressed != null) {
            if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
                boolean owned = lift != null || swiping;
                cancelGesture();
                if (owned) return consume = true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                finger = y;
                if (lift != null) { preview(); return true; }
                float dx = x - downX, dy = y - downY;
                if (!swiping && Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                    removeCallbacks(hold);
                    if (Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        takeOver();
                        swiping = true;
                        pressed.face.animate().cancel();
                    } else {
                        pressed = null;
                        closeRow();
                    }
                }
                if (swiping) {
                    float shift = Math.max(-width, Math.min(width, start + dx));
                    pressed.show(shift);
                    pressed.face.setTranslationX(shift);
                    return true;
                }
            } else if (action == MotionEvent.ACTION_UP) {
                boolean owned = swiping || lift != null;
                if (!owned) closeRow();
                finish(true);
                if (owned) return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }

    private void takeOver() {
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        getParent().requestDisallowInterceptTouchEvent(true);
    }

    private void beginDrag() {
        if (pressed == null || !pressed.isShown() || pressed.entry != shown.get(from)) return;
        takeOver();
        ui.haptic(pressed);
        lift = new CodeFace(ui, host, false);
        lift.bind(pressed.entry);
        lift.setBackground(ui.shape(RAISED, 22, HAIRLINE));
        lift.setElevation(ui.dp(12));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(pressed.getWidth(), pressed.getHeight());
        lp.leftMargin = pressed.getLeft();
        body.addView(lift, lp);
        if (ui.motion()) lift.animate().scaleX(1.035f).scaleY(1.035f).setDuration(145).setInterpolator(EASE).start();
        preview();
        postOnAnimation(scroll);
    }

    private void edge() {
        if (lift == null) return;
        float zone = ui.dp(62);
        float speed = finger < zone ? finger - zone : Math.max(0, finger - getHeight() + zone);
        if (speed != 0) {
            scrollListBy(Math.round(ui.dp(9) * Math.max(-1, Math.min(1, speed / zone))));
            preview();
        }
        postOnAnimation(scroll);
    }

    private void preview() {
        int h = lift.getLayoutParams().height;
        float top = Math.max(0, Math.min(getHeight() - h, finger - offset));
        lift.setTranslationY(top);
        int first = getFirstVisiblePosition();
        int dest = first;
        for (int i = 0; i < getChildCount(); i++) {
            View row = getChildAt(i);
            if (top + h / 2f >= row.getTop()) dest = first + i;
        }
        target = Math.min(shown.size() - 1, dest);
        for (int i = 0; i < getChildCount(); i++) {
            View row = getChildAt(i);
            int pos = first + i;
            row.setAlpha(pos == from ? 0 : 1);
            int dir = pos > from && pos <= target ? -1 : pos < from && pos >= target ? 1 : 0;
            int shift = dir * (h + getDividerHeight());
            if (!Integer.valueOf(shift).equals(row.getTag())) {
                row.setTag(shift);
                row.animate().cancel();
                if (ui.motion()) row.animate().translationY(shift).setDuration(130).setInterpolator(EASE).start();
                else row.setTranslationY(shift);
            }
        }
    }

    private void finish(boolean commit) {
        removeCallbacks(hold);
        removeCallbacks(scroll);
        if (swiping) {
            float shift = pressed.face.getTranslationX();
            opened = commit && Math.abs(shift) >= width * .4f ? pressed : null;
            pressed.snap(opened == null ? 0 : Math.signum(shift) * width, true);
            swiping = false;
        }
        pressed = null;
        if (lift == null) return;
        lift.reset();
        body.removeView(lift);
        lift = null;
        for (int i = 0; i < getChildCount(); i++) {
            View row = getChildAt(i);
            row.animate().cancel();
            row.setTranslationY(0);
            row.setTag(null);
            row.setAlpha(1);
        }
        if (commit && from != target) host.reorder(all, shown, from, target);
    }

    @Override protected void onDetachedFromWindow() {
        cancelGesture();
        super.onDetachedFromWindow();
    }
}
