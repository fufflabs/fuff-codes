package id.fuff.authenticator;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Shared dimensions, type, color, touch states and accessible controls. */
final class FuffUi {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int BLACK = 0xff09090b, SURFACE = 0xff1a1a1e, RAISED = 0xff26262c;
    static final int WHITE = 0xfffafafd, SECONDARY = 0xffb0b0bb, MUTED = 0xff9898a5;
    static final int MINT = 0xffa3efd0, LILAC = 0xffcfbaff, RED = 0xffff969c, AMBER = 0xffffc786;
    static final int HAIRLINE = 0x20ffffff, TRANSPARENT = Color.TRANSPARENT;
    static final PathInterpolator EASE = new PathInterpolator(.22f, .8f, .24f, 1f);
    static final PathInterpolator EXIT = new PathInterpolator(.4f, 0f, .7f, .5f);
    static final String NORMAL = "fuffel.webp", HAPPY = "fuffel-done.webp", PRIVATE = "fuffel-privacy.png";

    final Context context;
    final SharedPreferences preferences;
    final int margin;
    final boolean compact, large;
    private final Map<String, Bitmap> artwork = new HashMap<>();

    FuffUi(Context context, SharedPreferences preferences) {
        this.context = context;
        this.preferences = preferences;
        android.content.res.Configuration config = context.getResources().getConfiguration();
        compact = config.screenWidthDp < 360;
        large = config.fontScale > 1.24f;
        margin = compact ? 14 : 20;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    boolean motion() {
        return !preferences.getBoolean("reduce_motion", false) && ValueAnimator.areAnimatorsEnabled();
    }

    boolean showCloud() { return preferences.getBoolean("fuffel", true); }

    void haptic(View view) {
        if (preferences.getBoolean("haptics", true)) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    void keyboard(View view, boolean show) {
        InputMethodManager keyboard = context.getSystemService(InputMethodManager.class);
        if (show) {
            view.requestFocus();
            view.post(() -> {
                if (view.isAttachedToWindow()) keyboard.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
            });
        } else {
            keyboard.hideSoftInputFromWindow(view.getWindowToken(), 0);
            view.clearFocus();
        }
    }

    GradientDrawable shape(int color, int radius) { return shape(color, radius, 0); }

    GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(Math.max(1, dp(.75f)), stroke);
        return shape;
    }

    GradientDrawable gradient(int start, int end, int radius) {
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        fill.setCornerRadius(dp(radius));
        return fill;
    }

    RippleDrawable ripple(int fill, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(fill == WHITE || fill == MINT ? 0x22000000 : 0x26ffffff),
                shape(fill, radius), shape(WHITE, radius));
    }

    LinearLayout col() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    void pad(View v, int left, int top, int right, int bottom) {
        v.setPaddingRelative(dp(left), dp(top), dp(right), dp(bottom));
    }

    static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, WRAP, 1f);
    }

    static FrameLayout.LayoutParams full() { return new FrameLayout.LayoutParams(MATCH, MATCH); }

    <T extends View> T add(LinearLayout parent, T view, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.topMargin = dp(top);
        parent.addView(view, p);
        return view;
    }

    void gap(LinearLayout parent, int units) { parent.addView(new Space(context), MATCH, dp(units)); }
    void gapHorizontal(LinearLayout parent, int units) { parent.addView(new Space(context), dp(units), 1); }

    void divider(LinearLayout parent, int left) {
        View line = new View(context);
        line.setBackgroundColor(HAIRLINE);
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(.5f)));
        p.setMarginStart(dp(left));
        p.setMarginEnd(dp(16));
        parent.addView(line, p);
    }

    TextView label(CharSequence text, int sp, int color, int weight) {
        TextView v = new TextView(context);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        v.setLineSpacing(dp(2), 1f);
        v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (sp >= 24) v.setLetterSpacing(-.026f);
        v.setSaveEnabled(false);
        return v;
    }

    TextView center(String text, int sp, int color, int weight) {
        TextView v = label(text, sp, color, weight);
        v.setGravity(Gravity.CENTER);
        if (sp >= 20) v.setAccessibilityHeading(true);
        return v;
    }

    TextView note(LinearLayout parent, String copy, int top) {
        TextView label = center(copy, 15, SECONDARY, 400);
        label.setLineSpacing(dp(4), 1f);
        pad(label, 6, 0, 6, 0);
        return add(parent, label, top);
    }

    TextView section(LinearLayout parent, String title) {
        TextView heading = label(title, 14, SECONDARY, 550);
        pad(heading, 6, 0, 4, 1);
        heading.setAccessibilityHeading(true);
        return add(parent, heading, 18);
    }

    LinearLayout group(LinearLayout parent, int top) {
        LinearLayout section = col();
        section.setBackground(shape(SURFACE, 21));
        section.setClipToOutline(true);
        return add(parent, section, top);
    }

    Drawable glyph(int image, int color, int units) {
        Drawable d = context.getDrawable(image).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(units), dp(units));
        return d;
    }

    ImageView icon(int image, int color, int size) {
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(glyph(image, color, size));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return icon;
    }

    ImageView cloud(String asset) {
        Bitmap picture = artwork.get(asset);
        if (picture == null) {
            try (InputStream file = context.getAssets().open(asset)) {
                picture = BitmapFactory.decodeStream(file);
                artwork.put(asset, picture);
            } catch (java.io.IOException ignored) {}
        }
        ImageView image = new ImageView(context);
        image.setImageBitmap(picture);
        image.setContentDescription(null);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return image;
    }

    ImageButton iconButton(String description, int image, int fill, int color, Runnable action) {
        ImageButton button = new ImageButton(context, null, 0);
        button.setContentDescription(description);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setImageDrawable(glyph(image, color, 22));
        button.setMinimumHeight(dp(48));
        button.setMinimumWidth(dp(48));
        button.setBackground(ripple(fill, 28));
        pad(button, 13, 13, 13, 13);
        button.setOnClickListener(v -> action.run());
        press(button);
        return button;
    }

    Button action(String title, int icon, boolean primary, Runnable action) {
        int ink = primary ? BLACK : WHITE;
        Button button = new Button(context, null, 0);
        button.setAllCaps(false);
        button.setText(title);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(16);
        button.setTextColor(ink);
        button.setTypeface(Typeface.create(Typeface.DEFAULT, 650, false));
        button.setMinimumHeight(dp(54));
        button.setBackground(ripple(primary ? WHITE : RAISED, 30));
        if (icon != 0) {
            button.setCompoundDrawablesRelative(glyph(icon, ink, 21), null, null, null);
            button.setCompoundDrawablePadding(dp(6));
            pad(button, 18, 12, 39, 12);
        } else pad(button, 16, 12, 16, 12);
        button.setOnClickListener(v -> action.run());
        press(button);
        return button;
    }

    Button quiet(String title, Runnable action) {
        Button b = action(title, 0, false, action);
        b.setBackground(ripple(TRANSPARENT, 20));
        b.setMinimumHeight(dp(48));
        b.setTextColor(SECONDARY);
        b.setTextSize(15);
        pad(b, 10, 8, 10, 8);
        return b;
    }

    private final java.util.Set<View> pressTargets = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    void updateMotion() {
        for (View target : pressTargets) setPressAnimation(target);
    }

    private void press(View view) {
        pressTargets.add(view);
        setPressAnimation(view);
    }

    private void setPressAnimation(View view) {
        view.setStateListAnimator(null);
        view.setScaleX(1f);
        view.setScaleY(1f);
        if (!motion()) return;
        android.animation.StateListAnimator states = new android.animation.StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed}, scale(view, .965f, 85));
        states.addState(new int[0], scale(view, 1f, 155));
        view.setStateListAnimator(states);
    }

    private android.animation.ObjectAnimator scale(View v, float amount, long ms) {
        android.animation.ObjectAnimator animator = android.animation.ObjectAnimator.ofPropertyValuesHolder(
                v, android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, amount),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, amount));
        animator.setDuration(ms);
        animator.setInterpolator(EASE);
        return animator;
    }

    LinearLayout item(LinearLayout group, int icon, String title, String detail, Runnable action) {
        return item(group, icon, title, detail, action, WHITE, null);
    }

    LinearLayout item(LinearLayout group, int icon, String title, String detail, Runnable action,
                      int ink, View trailing) {
        if (group.getChildCount() != 0) divider(group, icon == 0 ? 16 : 54);
        LinearLayout line = row();
        line.setMinimumHeight(dp(detail == null ? 52 : 64));
        pad(line, 16, 11, 15, 11);
        if (icon != 0) line.addView(icon(icon, ink, 22));
        LinearLayout labels = col();
        pad(labels, icon == 0 ? 0 : 14, 0, 8, 0);
        add(labels, label(title, 16, ink, 500), 0);
        if (detail != null) add(labels, label(detail, 14, SECONDARY, 400), 4);
        line.addView(labels, weight());
        if (trailing != null) line.addView(trailing);
        else if (action != null && ink != RED) line.addView(icon(R.drawable.ic_chevron_right, MUTED, 18));
        if (action != null) {
            line.setFocusable(true);
            line.setOnClickListener(v -> action.run());
            line.setBackground(ripple(TRANSPARENT, 8));
            line.setScreenReaderFocusable(true);
            line.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host,
                        android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(Button.class.getName());
                }
            });
        }
        return add(group, line, 0);
    }

    LinearLayout toggle(LinearLayout group, int icon, String title, String detail, boolean value, Runnable action) {
        return toggle(group, icon, title, detail, value, action, false);
    }

    LinearLayout toggle(LinearLayout group, int icon, String title, String detail, boolean value, Runnable action,
                        boolean requiresConfirmation) {
        Switch control = new Switch(context);
        control.setShowText(false);
        control.setChecked(value);
        control.setClickable(false);
        control.setFocusable(false);
        control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int[][] states = {{android.R.attr.state_checked}, {}};
        control.setTrackTintList(new ColorStateList(states, new int[]{MINT, 0xff5d5d68}));
        control.setThumbTintList(new ColorStateList(states, new int[]{0xff14392d, WHITE}));
        LinearLayout line = item(group, icon, title, detail, () -> {
            action.run();
            if (!requiresConfirmation) {
                control.toggle();
                if (!motion()) control.jumpDrawablesToCurrentState();
            }
        }, WHITE, control);
        line.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(control.isChecked());
            }
        });
        return line;
    }

    EditText field(LinearLayout form, String title, String hint, String initial, int limit, boolean secret) {
        TextView caption = label(title, 14, SECONDARY, 500);
        pad(caption, 5, 0, 0, 0);
        add(form, caption, 16);
        EditText input = new EditText(context);
        input.setId(View.generateViewId());
        input.setSaveEnabled(false);
        caption.setLabelFor(input.getId());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        input.setAutofillHints((String[]) null);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
        input.setImeOptions(EditorInfo.IME_ACTION_NEXT | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setTextColor(WHITE);
        input.setTextSize(16);
        input.setHintTextColor(MUTED);
        input.setHint(hint);
        input.setMinimumHeight(dp(53));
        input.setText(initial);
        if (limit > 0) input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        input.setBackground(shape(RAISED, 15));
        pad(input, 16, 10, 16, 10);
        input.setOnFocusChangeListener((v, focus) ->
                v.setBackground(shape(RAISED, 15, focus ? MINT : TRANSPARENT)));
        return add(form, input, 7);
    }

    ScrollView scroll(View content) {
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setFillViewport(true);
        scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
        return scroll;
    }

    void appear(View v, int distance, int duration) {
        if (!motion()) return;
        v.setAlpha(0f);
        v.setTranslationY(dp(distance));
        v.animate().alpha(1).translationY(0).setDuration(duration).setInterpolator(EASE).start();
    }
}
