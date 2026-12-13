package id.fuff.authenticator;

import android.graphics.*;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import static id.fuff.authenticator.FuffUi.*;

/** The only view that ever displays a TOTP. Recalculate only at a period boundary. */
final class CodeFace extends LinearLayout {
    interface Actions {
        void copy(Entry entry);
        void options(Entry entry);
        boolean hidden();
        boolean revealed(Entry entry);
        void reveal(Entry entry);
    }

    private final FuffUi ui;
    private final Actions actions;
    private final boolean fullSize;
    private final TextView name, account, avatar;
    private final ImageView star;
    private final ImageButton more;
    private final LinearLayout codeButton;
    private final Wheels code;
    private final ImageView copy;
    private final Ring ring;
    private Entry bound;
    private long interval = -1;
    private boolean masked, copied, live, hideAccounts;
    private final Runnable resetCopy = () -> {
        copied = false;
        updateCopy();
    };

    CodeFace(FuffUi ui, Actions actions, boolean fullSize) {
        super(ui.context);
        this.ui = ui;
        this.actions = actions;
        this.fullSize = fullSize;
        setOrientation(VERTICAL);
        setBackground(ui.shape(fullSize ? TRANSPARENT : SURFACE, 22));
        setClipToOutline(true);
        ui.pad(this, 0, fullSize ? 14 : 8, 0, fullSize ? 16 : 7);

        LinearLayout identity = ui.row();
        ui.pad(identity, 15, 0, 5, 0);
        avatar = ui.center("", 17, BLACK, 720);
        avatar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        identity.addView(avatar, ui.dp(38), ui.dp(38));
        LinearLayout captions = ui.col();
        ui.pad(captions, 11, 0, 4, 0);
        name = ui.add(captions, ui.label("", 17, WHITE, 640), 0);
        account = ui.add(captions, ui.label("", 13, SECONDARY, 400), 3);
        for (TextView text : new TextView[]{name, account}) {
            text.setMaxLines(fullSize ? 5 : 1);
            text.setEllipsize(TextUtils.TruncateAt.END);
        }
        identity.addView(captions, weight());
        star = ui.icon(R.drawable.ic_star, LILAC, 17);
        identity.addView(star);
        more = ui.iconButton("Optionen", R.drawable.ic_ellipsis, TRANSPARENT, SECONDARY,
                () -> actions.options(bound));
        identity.addView(more, ui.dp(48), ui.dp(48));
        if (!fullSize) ui.add(this, identity, 0);

        LinearLayout row = ui.row();
        ui.pad(row, fullSize ? 4 : 8, 0, fullSize ? 4 : 14, 0);
        codeButton = ui.row();
        codeButton.setMinimumHeight(ui.dp(51));
        codeButton.setFocusable(true);
        codeButton.setBackground(ui.ripple(TRANSPARENT, 15));
        ui.pad(codeButton, fullSize ? 0 : 7, 0, fullSize ? 0 : 6, 0);
        code = new Wheels(ui, fullSize ? 52 : 31);
        int max = Math.round((fullSize ? 52 : 31) * getResources().getDisplayMetrics().scaledDensity);
        code.setAutoSizeTextTypeUniformWithConfiguration(ui.dp(15), Math.max(ui.dp(16), max),
                1, android.util.TypedValue.COMPLEX_UNIT_PX);
        code.setTypeface(Typeface.create(Typeface.DEFAULT, 640, false));
        code.setLetterSpacing(.035f);
        code.setFontFeatureSettings("tnum");
        code.setMaxLines(1);
        code.setGravity(fullSize ? Gravity.CENTER : Gravity.CENTER_VERTICAL | Gravity.START);
        code.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        copy = ui.icon(R.drawable.ic_copy, SECONDARY, 19);
        if (fullSize) {
            LinearLayout body = ui.col();
            body.setGravity(Gravity.CENTER_HORIZONTAL);
            body.addView(code, MATCH, ui.dp(76));
            LinearLayout hint = ui.row();
            hint.setGravity(Gravity.CENTER);
            hint.addView(copy);
            ui.pad(hint, 0, 3, 0, 12);
            body.addView(hint);
            codeButton.addView(body, weight());
        } else {
            codeButton.addView(code, new LayoutParams(0, ui.dp(50), 1f));
            ui.gapHorizontal(codeButton, 6);
            codeButton.addView(copy);
        }
        codeButton.setOnClickListener(v -> {
            if (masked) {
                actions.reveal(bound);
                refresh(System.currentTimeMillis() / 1000L);
            } else {
                actions.copy(bound);
                ui.haptic(this);
                copied = true;
                updateCopy();
                removeCallbacks(resetCopy);
                postDelayed(resetCopy, 1400);
            }
        });
        row.addView(codeButton, weight());
        ring = new Ring(ui);
        if (!fullSize) {
            ui.gapHorizontal(row, 12);
            row.addView(ring, ui.dp(38), ui.dp(38));
        }
        ui.add(this, row, fullSize ? 10 : 2);
        if (fullSize) {
            LayoutParams p = new LayoutParams(ui.dp(54), ui.dp(54));
            p.gravity = Gravity.CENTER_HORIZONTAL;
            addView(ring, p);
        }
    }

    boolean header(float x, float y) {
        return y >= 0 && y < getChildAt(0).getBottom() && x >= 0 && x < getWidth() - ui.dp(54);
    }

    void bind(Entry entry) {
        if (bound != entry || hideAccounts != ui.preferences.getBoolean("hide_accounts", false)) {
            hideAccounts = ui.preferences.getBoolean("hide_accounts", false);
            reset();
            bound = entry;
            name.setText(entry.service);
            String suffix = entry.group;
            if (!entry.account.isEmpty()) {
                String who = hideAccounts ? "••••••" : entry.account;
                suffix = suffix.isEmpty() ? who : who + "  ·  " + suffix;
            }
            account.setText(suffix);
            account.setVisibility(suffix.isEmpty() ? GONE : VISIBLE);
            int[] tint = {LILAC, MINT, 0xffffce9c, 0xffb8d9ff, 0xfff5bdda};
            int color = tint[Math.floorMod(entry.service.hashCode(), tint.length)];
            avatar.setText(entry.service.substring(0, entry.service.offsetByCodePoints(0, 1))
                    .toUpperCase(java.util.Locale.ROOT));
            avatar.setTextColor(color);
            avatar.setBackground(ui.shape((color & 0x00ffffff) | 0x20000000, 13));
            star.setVisibility(entry.favorite ? VISIBLE : GONE);
            if (entry.favorite) star.setContentDescription("Favorit");
            name.setContentDescription(entry.service + (entry.favorite ? ", Favorit" : ""));
            more.setContentDescription("Optionen für " + entry.service + (entry.account.isEmpty()
                    || hideAccounts ? "" : ", " + entry.account));
        }
        refresh(System.currentTimeMillis() / 1000L);
    }

    void reset() {
        removeCallbacks(resetCopy);
        ring.reset();
        code.display("", false);
        codeButton.setContentDescription(null);
        interval = -1;
        copied = false;
        live = false;
    }

    void refresh(long now) {
        if (bound == null) return;
        int left = Codes.remaining(bound.period, now);
        ring.update(left, bound.period, now, ui.motion());
        boolean hide = actions.hidden() && !actions.revealed(bound);
        if (interval == now / bound.period && masked == hide && live) return;
        boolean roll = live && !masked && !hide && interval + 1 == now / bound.period
                && isShown() && ui.motion();
        masked = hide;
        interval = now / bound.period;
        String raw = hide ? (bound.digits == 6 ? "••••••" : "••••••••") : bound.code(now);
        code.display(Codes.format(raw), roll);
        codeButton.setContentDescription(hide ? "Code für " + bound.service + " anzeigen"
                : "Code für " + bound.service + " kopieren, " + raw.replace("", " ").trim());
        copied = false;
        updateCopy();
        live = true;
    }

    private void updateCopy() {
        copy.setImageDrawable(ui.glyph(copied ? R.drawable.ic_check
                : masked ? R.drawable.ic_eye : R.drawable.ic_copy, copied ? MINT : SECONDARY, 19));
        if (copied) ui.appear(copy, 3, 155);
    }

    /** Keep the actual TextView on the new value. The old digits exist only for drawing. */
    private static final class Wheels extends TextView {
        private String previous;
        private long started;

        Wheels(FuffUi ui, int size) {
            super(ui.context);
            setIncludeFontPadding(false);
            setSaveEnabled(false);
            setTextColor(WHITE);
            setTextSize(size);
            setPadding(0, 0, 0, 0);
            setTextDirection(TEXT_DIRECTION_LTR);
        }

        void display(String value, boolean animate) {
            String old = getText().toString();
            previous = animate && old.length() == value.length() && !old.equals(value) ? old : null;
            started = android.os.SystemClock.uptimeMillis();
            setText(value);
            invalidate();
        }

        @Override protected void onDetachedFromWindow() {
            previous = null;
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            long elapsed = android.os.SystemClock.uptimeMillis() - started;
            CharSequence next = getText();
            int half = next.length() / 2;
            if (previous == null || getLayout() == null || elapsed >= RollTiming.DIGIT_MS
                    + (next.length() - 2) * RollTiming.STAGGER_MS) {
                previous = null;
                super.onDraw(canvas);
                return;
            }
            Paint paint = getPaint();
            paint.setColor(getCurrentTextColor());
            float base = getBaseline();
            float top = base + paint.ascent(), bottom = base + paint.descent();
            float height = bottom - top;
            int alpha = paint.getAlpha();
            for (int i = 0; i < next.length(); i++) {
                if (i == half) continue;
                float left = getLayout().getPrimaryHorizontal(i) + getCompoundPaddingLeft();
                float right = getLayout().getPrimaryHorizontal(i + 1) + getCompoundPaddingLeft();
                float x = (left + right - paint.measureText(next, i, i+1)) / 2;
                float t = next.charAt(i) == previous.charAt(i) ? 1 :
                        RollTiming.progress(elapsed, (i < half ? i : i-1) * RollTiming.STAGGER_MS,
                                RollTiming.DIGIT_MS);
                canvas.save();
                canvas.clipRect(left, top, right, bottom);
                if (t < 1) {
                    paint.setAlpha(Math.round(alpha * (1-t)));
                    canvas.drawText(previous, i, i+1, x, base + height*t, paint);
                }
                paint.setAlpha(Math.round(alpha*t));
                canvas.drawText(next, i, i+1, x, base - height*(1-t), paint);
                paint.setAlpha(alpha);
                canvas.restore();
            }
            postInvalidateOnAnimation();
        }
    }

    private static final class Ring extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private int seconds, period;
        private final FuffUi ui;
        private String text, previous;
        private long second, started;
        private boolean smooth;
        Ring(FuffUi ui) {
            super(ui.context);
            this.ui = ui;
            brush.setStrokeCap(Paint.Cap.ROUND);
            brush.setTextAlign(Paint.Align.CENTER);
            brush.setTypeface(Typeface.create(Typeface.DEFAULT, 650, false));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        void reset() {
            previous = null;
            text = null;
            period = 0;
            invalidate();
        }

        void update(int seconds, int period, long now, boolean animate) {
            if (second == now && this.period == period && smooth == animate) return;
            smooth = animate;
            previous = smooth && isShown() && this.period == period && now == second + 1 ? text : null;
            second = now;
            started = android.os.SystemClock.uptimeMillis();
            this.seconds = seconds;
            this.period = period;
            text = Integer.toString(seconds);
            setContentDescription("Noch " + seconds + (seconds == 1 ? " Sekunde" : " Sekunden"));
            invalidate();
        }
        @Override public void onDraw(Canvas canvas) {
            if (period == 0) return;
            float size = Math.min(getWidth(), getHeight());
            float inset = ui.dp(3);
            bounds.set(inset, inset, size - inset, size - inset);
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(ui.dp(2.5f));
            brush.setColor(0xff3d3d46);
            canvas.drawOval(bounds, brush);
            brush.setColor(seconds <= 5 ? AMBER : MINT);
            float remaining = smooth ? RollTiming.fraction(System.currentTimeMillis(), period)
                    : seconds / (float)period;
            canvas.drawArc(bounds, -90, 360f * remaining, false, brush);
            brush.setStyle(Paint.Style.FILL);
            brush.setTextSize(size * (seconds > 99 ? .29f : .36f));
            float mid = size / 2;
            float base = mid - (brush.ascent() + brush.descent()) / 2;
            float t = previous == null ? 1 : RollTiming.progress(
                    android.os.SystemClock.uptimeMillis() - started, 0, RollTiming.SECOND_MS);
            if (t < 1) {
                float h = brush.descent() - brush.ascent();
                canvas.save();
                canvas.clipRect(0, mid - h/2, size, mid + h/2);
                brush.setAlpha(Math.round(255 * (1-t)));
                canvas.drawText(previous, mid, base + h*t, brush);
                brush.setAlpha(Math.round(255*t));
                canvas.drawText(text, mid, base - h*(1-t), brush);
                brush.setAlpha(255);
                canvas.restore();
            } else {
                previous = null;
                canvas.drawText(text, mid, base, brush);
            }
            if (smooth && isShown() && getWindowVisibility() == VISIBLE) postInvalidateOnAnimation();
        }
    }
}
