package id.fuff.authenticator;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static id.fuff.authenticator.Dock.*;
import static id.fuff.authenticator.FuffUi.*;

public final class MainActivity extends Activity implements CodesPage.Host, TourOverlay.Host {
    static final int EXPORT = 10, IMPORT = 11, CAMERA = 12, OFFICIAL_LOGIN = 13, VERIFY = 14, IMAGE = 15;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Codes query = new Codes();
    private SharedPreferences prefs;
    private Vault vault;
    private AccountLink account;
    private FuffUi ui;
    private FrameLayout stage, content, pages, blocker;
    private LinearLayout home;
    private Dock dock;
    private View[] tabs;
    private HomePages destinations;
    private Sheets sheets;
    private CodesPage codes;
    private CodeEditor editor;
    private CodeFace focused;
    private TourOverlay tour;
    private Transfers files;
    private Scanner scanner;
    private TextView banner;
    private List<Entry> entries = new ArrayList<>();
    private boolean active, unlocked, loading, linking, authenticating, busy, showTip, restartTour;
    private int screen, savedStep, firstRow, firstOffset, profileScroll, settingsScroll;
    private int loadGeneration;
    private String revealedId;
    private long revealUntil;
    private CancellationSignal signal;
    private Runnable confirmed;
    private long confirmedAt;
    private Runnable pending;
    private Runnable preparedVault;
    private Uri pendingLogin;
    private String pendingNotice;
    private long clipStamp, clearAt;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active || !unlocked || codes == null) return;
            refresh();
            timer.postDelayed(this, 1000 - System.currentTimeMillis() % 1000 + 8);
        }
    };
    private final Runnable clearClip = this::clearClipboard;
    private final Runnable concealCode = this::conceal;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        vault = new Vault(this);
        account = new AccountLink(prefs);
        ui = new FuffUi(this, prefs);
        stage = new FrameLayout(this);
        stage.setBackgroundColor(BLACK);
        stage.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        stage.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        content = new FrameLayout(this);
        stage.addView(content, full());
        setContentView(stage);
        sheets = new Sheets(ui, stage, content);
        editor = new CodeEditor(this, ui, sheets);
        files = new Transfers(this, ui, sheets);
        query.sort = prefs.getInt("sort", Codes.FAVORITES);
        if (state != null) {
            screen = state.getInt("screen");
            savedStep = state.getInt("step");
            showTip = state.getBoolean("tip");
            restartTour = state.getBoolean("tour");
            firstRow = state.getInt("first");
            firstOffset = state.getInt("offset");
            profileScroll = state.getInt("profileScroll");
            settingsScroll = state.getInt("settingsScroll");
            clipStamp = state.getLong("clip");
            clearAt = state.getLong("clearAt");
        }
        Uri incoming = getIntent().getData();
        if (incoming != null) {
            if (account.pending(incoming)) pendingLogin = incoming;
            getIntent().setData(null);
        }
        if (locked()) lockNow();
        else unlock();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("screen", screen);
        if (tour != null) {
            out.putInt("step", tour.current());
            out.putBoolean("tip", tour.isTip());
            out.putBoolean("tour", !tour.isTip());
        }
        if (codes != null) {
            out.putInt("first", codes.first());
            out.putInt("offset", codes.offset());
            out.putInt("profileScroll", destinations.profile.getScrollY());
            out.putInt("settingsScroll", destinations.settings.getScrollY());
        }
        out.putLong("clip", clipStamp);
        out.putLong("clearAt", clearAt);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (account.pending(intent.getData())) {
            pendingLogin = intent.getData();
            intent.setData(null);
            if (active && unlocked) resumeActions();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        if (confirmed != null) {
            Runnable success = confirmed;
            confirmed = null;
            if (SystemClock.elapsedRealtime() - confirmedAt <= 4000) success.run();
            else if (locked()) lockNow();
        }
        armTimer();
        if (dock != null) dock.updateMotion();
        showPreparedVault();
        if (pending != null && !unlocked && locked() && !loading) authenticate(this::unlock);
        else if (unlocked) resumeActions();
        if (clipStamp > 0) {
            timer.removeCallbacks(clearClip);
            timer.postDelayed(clearClip, Math.max(0, clearAt - SystemClock.elapsedRealtime()));
        }
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) showPreparedVault();
        if (focus && clipStamp > 0 && SystemClock.elapsedRealtime() >= clearAt) clearClipboard();
    }

    // Let Android finish delivering the focus event before binding the list, icons
    // and live codes. Loading from the Keystore already runs in parallel on IO.
    private void showPreparedVault() {
        if (preparedVault == null || !active || !hasWindowFocus()) return;
        Runnable show = preparedVault;
        preparedVault = null;
        stage.postOnAnimation(show);
    }

    private void resumeActions() {
        if (!active || !unlocked || busy || linking || isFinishing() || isDestroyed()) return;
        if (pendingLogin != null) {
            Uri uri = pendingLogin;
            pendingLogin = null;
            finishLink(uri);
        } else if (pending != null) {
            Runnable action = pending;
            pending = null;
            action.run();
        } else if (pendingNotice != null) {
            String message = pendingNotice;
            pendingNotice = null;
            notice(message);
        }
    }

    @Override protected void onPause() {
        active = false;
        if (codes != null) codes.cancelGesture();
        editor.cancelDeletion();
        timer.removeCallbacks(tick);
        conceal();
        super.onPause();
    }

    @Override protected void onStop() {
        if (scanner != null) scanner.dismiss();
        if (locked()) lockNow();
        super.onStop();
    }

    @Override protected void onDestroy() {
        loadGeneration++;
        preparedVault = null;
        if (signal != null) signal.cancel();
        if (scanner != null) scanner.dismiss();
        timer.removeCallbacksAndMessages(null);
        sheets.closeNow();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (busy) return;
        if (sheets.showing()) { sheets.goBack(); return; }
        if (tour != null) { tour.back(); return; }
        if (codes != null) {
            if (screen == CODES && codes.cancelGesture()) return;
            if (screen == CODES && codes.closeSearch()) return;
            if (screen == CODES && (!query.query.isEmpty() || query.filtered())) {
                showList(false);
                return;
            }
            if (screen != CODES) { select(CODES, true); return; }
        }
        super.onBackPressed();
    }

    private boolean locked() { return prefs.getBoolean("lock", false); }
    @Override public boolean linked() { return !prefs.getString("linked_name", "").isEmpty(); }
    @Override public boolean hasEntries() { return !entries.isEmpty(); }
    List<Entry> entries() { return entries; }
    boolean available() { return unlocked && !busy && !isFinishing() && !isDestroyed(); }

    private void unlock() {
        if (unlocked || loading) return;
        loading = true;
        int generation = ++loadGeneration;
        intro("Tresor wird geöffnet", null, null, null);
        IO.execute(() -> {
            try {
                List<Entry> loaded = vault.load();
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isDestroyed() || isFinishing()) return;
                    preparedVault = () -> {
                        if (generation != loadGeneration || isDestroyed() || isFinishing()) return;
                        entries = loaded;
                        loading = false;
                        unlocked = true;
                        render();
                        resumeActions();
                    };
                    showPreparedVault();
                });
            } catch (Exception issue) {
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isDestroyed()) return;
                    loading = false;
                    intro("Tresor nicht verfügbar", "Deine Daten bleiben erhalten. Versuche es erneut.",
                            "Erneut versuchen", this::unlock);
                });
            }
        });
    }

    void lockNow() {
        loadGeneration++;
        preparedVault = null;
        loading = false;
        unlocked = false;
        query.clearFilters();
        entries = new ArrayList<>();
        clearHome();
        if (banner != null) {
            stage.removeView(banner);
            banner = null;
        }
        pendingNotice = null;
        intro("App gesperrt", "Entsperre Fuff Codes auf diesem Gerät.", "Entsperren",
                () -> authenticate(this::unlock));
    }

    void toggleLock() {
        if (!available()) return;
        boolean enable = !locked();
        authenticate(() -> {
            prefs.edit().putBoolean("lock", enable).apply();
            if (!unlocked) unlock();
            if (destinations != null) destinations.rebuildSettings();
            notice(enable ? "App-Sperre aktiviert" : "App-Sperre deaktiviert");
        });
    }

    private void authenticate(Runnable next) {
        if (authenticating || isFinishing() || isDestroyed()) return;
        int methods = BiometricManager.Authenticators.BIOMETRIC_STRONG
                | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
        if (getSystemService(BiometricManager.class).canAuthenticate(methods) != BiometricManager.BIOMETRIC_SUCCESS) {
            notice("Richte zuerst eine Android-Gerätesperre ein.");
            return;
        }
        authenticating = true;
        signal = new CancellationSignal();
        new BiometricPrompt.Builder(this).setTitle("Fuff Codes bestätigen")
                .setAllowedAuthenticators(methods).build().authenticate(signal, getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        authenticating = false;
                        if (isFinishing() || isDestroyed()) return;
                        // Android may return the device credential result before the activity resumes.
                        if (active) next.run();
                        else {
                            confirmedAt = SystemClock.elapsedRealtime();
                            confirmed = next;
                        }
                    }
                    @Override public void onAuthenticationError(int code, CharSequence error) {
                        authenticating = false;
                        pending = null;
                        if (isFinishing() || isDestroyed()) return;
                        if (!active && locked()) lockNow();
                        if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) notice(error.toString());
                    }
                });
    }

    private boolean firstLogin() {
        return !hasEntries() && !linked() && !prefs.getBoolean("onboarding_complete", false);
    }

    private void render() {
        if (!unlocked) return;
        if (firstLogin()) {
            clearHome();
            intro("Fuff Codes", "Deine Anmeldecodes. Nur auf diesem Gerät.",
                    linking ? null : "Mit Fuff ID anmelden", linking ? null : this::startLink);
            return;
        }
        if (codes == null) createHome();
        else refreshHome(false);
        if (!linking && tour == null && (restartTour || showTip || (linked() &&
                !prefs.getBoolean("tour_v4_complete", prefs.getBoolean("tour_v3_complete", false))))) {
            openTour(showTip);
        }
    }

    private void intro(String title, String detail, String action, Runnable callback) {
        content.removeAllViews();
        LinearLayout form = ui.col();
        ui.pad(form, 24, 24, 24, 24);
        form.setGravity(Gravity.CENTER);
        if (action == null && !linking) {
            // Let the first frame and window focus settle before binding the vault UI.
            form.addView(new ProgressBar(this), ui.dp(32), ui.dp(32));
            ui.add(form, ui.center(title, 16, SECONDARY, 550), 16);
        } else {
            if (locked() && !unlocked && ui.showCloud()) {
                addLockCloud(form);
            } else if (ui.showCloud()) {
                ImageView cloud = ui.cloud(NORMAL);
                form.addView(cloud, ui.dp(158), ui.dp(115));
                ui.appear(cloud, 28, 430);
            } else form.addView(new Emblem(ui, true), ui.dp(164), ui.dp(126));
            ui.add(form, ui.center(title, 36, WHITE, 740), 22);
            if (detail != null) ui.note(form, detail, 10);
            if (callback != null) {
                Button button = ui.add(form, ui.action(action, 0, true, callback), 34);
                ui.appear(button, 10, 320);
            } else {
                ui.gap(form, 26);
                form.addView(new ProgressBar(this), ui.dp(26), ui.dp(26));
                ui.note(form, "Anmeldung wird geprüft …", 12);
            }
        }
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, ui.dp(460));
        content.addView(ui.scroll(form), new FrameLayout.LayoutParams(width, MATCH, Gravity.CENTER_HORIZONTAL));
    }

    private void addLockCloud(LinearLayout form) {
        if (!ui.motion()) {
            form.addView(ui.cloud(PRIVATE), ui.dp(146), ui.dp(104));
            return;
        }
        FrameLayout pose = new FrameLayout(this);
        ImageView open = ui.cloud(NORMAL);
        ImageView covered = ui.cloud(PRIVATE);
        pose.addView(open, full());
        pose.addView(covered, full());
        covered.setAlpha(0f);
        form.addView(pose, ui.dp(146), ui.dp(104));
        pose.setAlpha(0f);
        pose.setTranslationX(-ui.dp(74));
        pose.setTranslationY(ui.dp(42));
        pose.setRotation(-12f);
        pose.postOnAnimation(() -> {
            if (!pose.isAttachedToWindow()) return;
            pose.animate().alpha(1f).translationX(0).translationY(0).rotation(0)
                    .setDuration(435).setInterpolator(EASE).withEndAction(() -> {
                        if (!pose.isAttachedToWindow()) return;
                        open.animate().alpha(0f).setDuration(105).start();
                        covered.animate().alpha(1f).setDuration(105).start();
                    }).start();
        });
    }

    private void clearHome() {
        timer.removeCallbacks(tick);
        sheets.closeNow();
        if (tour != null) {
            stage.removeView(tour);
            tour = null;
        }
        if (codes != null) codes.forget();
        codes = null;
        focused = null;
        dock = null;
        destinations = null;
        home = null;
        tabs = null;
        pages = null;
        revealedId = null;
        content.removeAllViews();
    }

    private void createHome() {
        content.removeAllViews();
        // Measure the dock first, including its text at the user's font scale. The
        // scrolling viewport ends above it even when the keyboard changes the height.
        home = ui.col();
        home.setFocusableInTouchMode(true);
        int width = Math.min(ui.dp(600), getResources().getDisplayMetrics().widthPixels);
        content.addView(home, new FrameLayout.LayoutParams(width, MATCH, Gravity.CENTER_HORIZONTAL));
        pages = new FrameLayout(this);
        home.addView(pages, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        dock = new Dock(ui, index -> select(index, true), () -> {
            if (available() && tour == null) destinations.help(screen == CODES);
        });
        home.addView(dock, new LinearLayout.LayoutParams(MATCH, WRAP));
        codes = new CodesPage(ui, this, query);
        destinations = new HomePages(this, ui, sheets);
        tabs = new View[]{codes, destinations.profile, destinations.settings};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setVisibility(i == screen ? View.VISIBLE : View.INVISIBLE);
            tabs[i].setImportantForAccessibility(i == screen ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            pages.addView(tabs[i], full());
        }
        home.requestFocus();
        dock.select(screen, false);
        refreshHome(true);
        if (firstRow > 0 || firstOffset != 0) codes.position(firstRow, firstOffset);
        HomePages created = destinations;
        pages.post(() -> {
            if (created != destinations || tour != null) return;
            if (screen == PROFILE) created.profile.scrollTo(0, profileScroll);
            if (screen == SETTINGS) created.settings.scrollTo(0, settingsScroll);
        });
        firstRow = firstOffset = 0;
        armTimer();
    }

    private void refreshHome(boolean reset) {
        if (codes == null) return;
        codes.update(entries, reset);
        destinations.invalidate();
        destinations.prepare(screen, entries, linking);
    }

    private void select(int next, boolean user) {
        if (codes == null || busy || (tour != null && user)) return;
        codes.cancelGesture();
        destinations.prepare(next, entries, linking);
        if (screen == next) {
            if (user) {
                if (screen == CODES) codes.toTop();
                else if (ui.motion()) ((ScrollView)tabs[next]).smoothScrollTo(0, 0);
                else tabs[next].scrollTo(0, 0);
            }
            return;
        }
        codes.closeSearch();
        conceal();
        int old = screen;
        screen = next;
        boolean animate = user && ui.motion();
        dock.select(next, animate);
        float shift = ui.dp(27) * (next > old ? 1 : -1);
        for (int i = 0; i < tabs.length; i++) {
            View tab = tabs[i];
            tab.animate().cancel();
            tab.setImportantForAccessibility(i == next ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            tab.setVisibility(i == next ? View.VISIBLE : View.INVISIBLE);
            tab.setTranslationX(0);
            tab.setAlpha(1);
        }
        View shown = tabs[next];
        shown.bringToFront();
        if (animate) {
            shown.setAlpha(.16f);
            shown.setTranslationX(shift);
            shown.animate().alpha(1).translationX(0).setDuration(245).setInterpolator(EASE).start();
        }
        if (next == CODES) refresh();
        if (user) shown.announceForAccessibility(TITLES[next]);
    }

    void showList(boolean favorites) {
        query.clearFilters();
        query.favoritesOnly = favorites;
        codes.update(entries, true);
        if (screen != CODES) select(CODES, true);
    }

    @Override public void restore() { chooseFile(IMPORT); }
    @Override public void filters() { if (available()) editor.filters(query); }
    void applyFilter(boolean close) {
        prefs.edit().putInt("sort", query.sort).apply();
        codes.update(entries, true);
        if (close) sheets.dismiss();
    }

    void regroup(String from, String to) {
        if (!available() || Codes.members(entries, from) == 0) return;
        save(Codes.renameGroup(entries, from, to), false, false,
                to.isEmpty() ? "Gruppe aufgelöst. Alle Codes bleiben erhalten." : "Gruppe umbenannt");
    }

    @Override public boolean hidden() { return prefs.getBoolean("masked", false); }

    @Override public void mask() {
        prefs.edit().putBoolean("masked", !hidden()).apply();
        preferencesChanged("masked");
        notice(hidden() ? "Codes verdeckt" : "Codes sichtbar");
    }

    void preferencesChanged(String key) {
        if (dock == null) return;
        if (key.equals("reduce_motion")) ui.updateMotion();
        if (key.equals("fuffel") || key.equals("reduce_motion")) dock.showHelp(ui.showCloud());
        if (key.equals("masked")) {
            conceal();
            codes.refreshMask();
        }
        if (key.equals("hide_accounts")) codes.update(entries, false);
    }

    @Override public boolean revealed(Entry entry) {
        return entry.id.equals(revealedId) && SystemClock.elapsedRealtime() < revealUntil;
    }

    @Override public void reveal(Entry entry) {
        revealedId = entry.id;
        revealUntil = SystemClock.elapsedRealtime() + 10000;
        timer.removeCallbacks(concealCode);
        timer.postDelayed(concealCode, 10000);
        refresh();
    }

    private void conceal() {
        timer.removeCallbacks(concealCode);
        revealedId = null;
        revealUntil = 0;
        refresh();
    }

    private void armTimer() {
        timer.removeCallbacks(tick);
        if (active && codes != null) timer.post(tick);
    }

    private void refresh() {
        if (!unlocked || codes == null) return;
        long now = System.currentTimeMillis() / 1000;
        if (screen == CODES) codes.refresh(now);
        if (focused != null) focused.refresh(now);
    }

    void focusedCode(CodeFace face) { focused = face; }

    @Override public void copy(Entry entry) {
        if (!available() || (hidden() && !revealed(entry))) return;
        long now = System.currentTimeMillis();
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData data = ClipData.newPlainText("Fuff Codes", entry.code(now / 1000));
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
        data.getDescription().setExtras(extras);
        clipboard.setPrimaryClip(data);
        ClipDescription description = clipboard.getPrimaryClipDescription();
        clipStamp = description == null ? 0 : description.getTimestamp();
        long interval = entry.period * 1000L;
        long delay = Math.min(interval - now % interval, prefs.getInt("clip_seconds", 30) * 1000L);
        clearAt = SystemClock.elapsedRealtime() + delay;
        timer.removeCallbacks(clearClip);
        timer.postDelayed(clearClip, delay);
        if (Build.VERSION.SDK_INT < 33) notice("Code kopiert");
    }

    private void clearClipboard() {
        if (clipStamp == 0 || !hasWindowFocus()) return;
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipDescription current = clipboard.getPrimaryClipDescription();
        if (current != null && current.getTimestamp() == clipStamp && android.text.TextUtils.equals("Fuff Codes", current.getLabel())) {
            clipboard.clearPrimaryClip();
        }
        timer.removeCallbacks(clearClip);
        clipStamp = 0;
    }

    void startTour() {
        if (!available()) return;
        sheets.closeNow();
        savedStep = 0;
        openTour(false);
    }

    private void openTour(boolean tip) {
        if (codes == null || tour != null) return;
        query.clearFilters();
        codes.closeSearch();
        codes.update(entries, true);
        destinations.profile.scrollTo(0, 0);
        destinations.settings.scrollTo(0, 0);
        dock.setVisibility(View.VISIBLE);
        dock.parkCloud(true);
        dock.showHelp(false);
        home.requestFocus();
        tour = new TourOverlay(ui, home, this, tip, savedStep);
        stage.addView(tour, full());
        savedStep = 0;
        restartTour = false;
        showTip = false;
    }

    @Override public View target(TourOverlay.Step step) {
        if (step != TourOverlay.Step.HELP) dock.showHelp(false);
        select(step.tab, false);
        switch (step) {
            case ADD: return codes.addTarget();
            case COPY: return codes.firstTarget();
            case FILTER: return codes.tools;
            case PROFILE: return destinations.userRow;
            case LOCK: return destinations.lockRow;
            case BACKUP: return destinations.backupRow;
            case HELP:
                if (!ui.showCloud()) return destinations.helpRow;
                dock.showHelp(true);
                return dock.help();
            default: throw new AssertionError(step);
        }
    }

    @Override public void finishTour(boolean tip, boolean skipped) {
        if (tour == null) return;
        prefs.edit().putBoolean("tour_v4_complete", true).putBoolean("tour_v3_complete", true)
                .putBoolean("code_tips_complete", hasEntries() || tip || skipped
                        || prefs.getBoolean("code_tips_complete", false)).apply();
        stage.removeView(tour);
        tour = null;
        dock.parkCloud(false);
        dock.showHelp(ui.showCloud());
        select(CODES, true);
        if (ui.motion()) ui.appear(pages, 5, 200);
    }

    @Override public void addCode() {
        if (!available()) return;
        codes.closeSearch();
        editor.add();
    }

    @Override public void options(Entry entry) {
        if (!available()) return;
        codes.closeSearch();
        editor.options(entry);
    }

    void closeActions() { if (codes != null) codes.cancelGesture(); }

    @Override public void quick(Entry entry, boolean delete) {
        if (!available() || !entries.contains(entry)) return;
        codes.closeSearch();
        if (delete) editor.delete(entry);
        else editor.edit(entry, true);
    }

    @Override public void reorder(List<Entry> source, List<Entry> visible, int from, int to) {
        if (!available() || entries != source) return;
        save(Codes.move(source, visible, from, to), false, false, null, Codes.MANUAL);
    }

    void store(Entry before, Entry after, String message) {
        if (!available()) return;
        List<Entry> updated = new ArrayList<>(entries);
        if (before == null) updated.add(after);
        else if (after == null) updated.remove(before);
        else {
            int position = updated.indexOf(before);
            if (position < 0) return;
            updated.set(position, after);
        }
        save(updated, before == null, false, message);
    }

    void organize(List<Entry> original, List<Entry> updated, Integer sort) {
        if (!available() || entries != original) return;
        if (updated.equals(original)) {
            if (sort == null) return;
            query.sort = sort;
            applyFilter(true);
            notice("Reihenfolge geändert");
            return;
        }
        save(updated, false, false, "Codes organisiert", sort);
    }

    void save(List<Entry> updated, boolean added, boolean imported, String message) {
        save(updated, added, imported, message, null);
    }

    private void save(List<Entry> updated, boolean added, boolean imported, String message, Integer sort) {
        if (!available()) return;
        boolean first = entries.isEmpty() && !updated.isEmpty();
        int generation = loadGeneration;
        boolean dragging = message == null && Integer.valueOf(Codes.MANUAL).equals(sort);
        int previous = query.sort;
        int row = dragging ? codes.first() : 0, offset = dragging ? codes.offset() : 0;
        if (dragging) {
            busy = true;
            codes.setEnabled(false);
            query.sort = Codes.MANUAL;
            codes.update(updated, false);
            codes.position(row, offset);
        } else busy(true, "Speichern …");
        IO.execute(() -> {
            boolean ok = false;
            try {
                vault.save(updated);
                SharedPreferences.Editor change = prefs.edit().putBoolean("changed", true);
                if (imported) change.putLong("import_time", System.currentTimeMillis());
                if (sort != null) change.putInt("sort", sort);
                change.apply();
                ok = true;
            } catch (Exception issue) {
                // AtomicFile preserves the previous vault.
            }
            boolean saved = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                busy(false, null);
                if (dragging) {
                    if (codes != null) codes.setEnabled(true);
                    if (!saved) query.sort = previous;
                }
                if (saved && sort != null) query.sort = sort;
                if (!unlocked || generation != loadGeneration) return;
                if (!saved) {
                    if (dragging) refreshHome(false);
                    notice("Speichern fehlgeschlagen. Prüfe den freien Speicher.");
                    return;
                }
                sheets.closeNow();
                entries = updated;
                if (added || imported) query.clearFilters();
                refreshHome(added || imported || (sort != null && !dragging));
                if (dragging) codes.position(row, offset);
                if (added || imported) select(CODES, true);
                if (first && !prefs.getBoolean("code_tips_complete", false)) openTour(true);
                else if (message != null) notice(message);
                resumeActions();
            });
        });
    }

    void busy(boolean now, String title) {
        busy = now;
        if (blocker != null) stage.removeView(blocker);
        blocker = null;
        if (!now) return;
        blocker = new FrameLayout(this);
        blocker.setBackgroundColor(0x9a000000);
        blocker.setClickable(true);
        blocker.setFocusableInTouchMode(true);
        LinearLayout box = ui.col();
        ui.pad(box, 26, 22, 26, 22);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(ui.shape(SURFACE, 24));
        box.addView(new ProgressBar(this), ui.dp(32), ui.dp(32));
        TextView status = ui.center(title, 15, WHITE, 550);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(box, status, 13);
        blocker.addView(box, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        stage.addView(blocker, full());
        blocker.requestFocus();
        ui.appear(box, 6, 185);
    }

    void exported() {
        if (destinations == null) return;
        destinations.invalidate();
        destinations.prepare(screen, entries, linking);
    }

    void chooseFile(int operation) {
        if (!available() || (operation == IMPORT && !linked())) return;
        if (operation == EXPORT && !hasEntries()) {
            notice("Füge zuerst einen Code hinzu.");
            return;
        }
        Intent intent = new Intent(operation == EXPORT ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .setType(operation == EXPORT ? "application/octet-stream" : operation == IMAGE ? "image/*" : "*/*");
        if (operation == EXPORT) intent.putExtra(Intent.EXTRA_TITLE,
                "Fuff-Codes-" + android.text.format.DateFormat.format("yyyy-MM-dd-HHmm", System.currentTimeMillis())
                        + ".fuffbackup");
        try {
            sheets.closeNow();
            startActivityForResult(intent, operation);
        } catch (ActivityNotFoundException error) {
            notice("Dateiauswahl nicht verfügbar.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == OFFICIAL_LOGIN) {
            if (result == RESULT_OK && data != null && account.pending(data.getData())) {
                pendingLogin = data.getData();
            } else if (pendingLogin == null && !linking && prefs.contains("oauth_state")) {
                // Android reports both a closed activity and a lost process as RESULT_CANCELED.
                // Never send a declined request to another application automatically.
                account.cancel();
                pending = this::offerLoginRetry;
            }
            if (active && unlocked) resumeActions();
            return;
        }
        if (request != EXPORT && request != IMPORT && request != VERIFY && request != IMAGE) return;
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            notice("Wähle eine lokale Datei aus.");
            return;
        }
        pending = () -> {
            if (request == IMAGE) files.readImage(uri);
            else files.selected(uri, request);
        };
        if (active) {
            if (!unlocked && locked()) authenticate(this::unlock);
            else resumeActions();
        }
    }

    void manualCode() { if (available()) editor.edit(null, false); }

    void askCamera() {
        sheets.closeNow();
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startScanner();
        else requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA);
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != CAMERA) return;
        if (results.length != 1 || results[0] != PackageManager.PERMISSION_GRANTED) {
            if (unlocked) {
                editor.add();
                notice("Ohne Kamera kannst du ein Bild oder den Schlüssel nutzen.");
            }
            return;
        }
        pending = this::startScanner;
        if (active && !unlocked && locked()) authenticate(this::unlock);
        else resumeActions();
    }

    private void startScanner() {
        if (!available() || codes == null) return;
        scanner = new Scanner(this, ui, this::scanned, () -> {
            if (!available()) return;
            editor.add();
            notice("Kamera nicht verfügbar. Wähle eine andere Methode.");
        });
        scanner.show();
        scanner.getWindow().setLayout(MATCH, MATCH);
    }

    void scanned(String value) {
        if (!available() || codes == null) return;
        try {
            editor.edit(Entry.scan(value), false);
        } catch (IllegalArgumentException issue) {
            editor.add();
            notice("Kein gültiger QR-Code für zeitbasierte Einmalcodes.");
        }
    }

    void runWorker(Runnable task) { IO.execute(task); }

    private void offerLoginRetry() {
        if (!available() || linking || tour != null) return;
        LinearLayout form = sheets.open("Anmeldung unterbrochen");
        ui.note(form, "Versuche es erneut oder melde dich bei Fuff ID im Browser an.", 13);
        ui.add(form, ui.action("Erneut versuchen", 0, true, this::startLink), 22);
        ui.add(form, ui.quiet("Im Browser anmelden", () -> startLink(true)), 5);
    }

    void startLink() { startLink(false); }

    private void startLink(boolean browserOnly) {
        if (linking || !available()) return;
        sheets.closeNow();
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, account.start()).addCategory(Intent.CATEGORY_BROWSABLE);
            PackageManager manager = getPackageManager();
            if (!browserOnly) try {
                if (manager.getPackageInfo("id.fuff.account", 0).getLongVersionCode() >= 29
                        && manager.checkSignatures(getPackageName(), "id.fuff.account") == PackageManager.SIGNATURE_MATCH) {
                    intent.setPackage("id.fuff.account");
                    startActivityForResult(intent, OFFICIAL_LOGIN);
                    return;
                }
            } catch (PackageManager.NameNotFoundException | ActivityNotFoundException | SecurityException missing) {
                intent.setPackage(null);
            }
            startActivity(browserIntent(manager, intent));
        } catch (ActivityNotFoundException missing) {
            account.cancel();
            notice("Kein Browser verfügbar. Installiere Fuff ID oder einen Browser.");
        } catch (RuntimeException error) {
            account.cancel();
            notice("Fuff ID konnte nicht geöffnet werden.");
        }
    }

    // Resolve a generic HTTPS URL locally. Resolving /authorize/ would route an explicit
    // browser retry right back to the verified App Link in Fuff ID.
    static Intent browserIntent(PackageManager manager, Intent request) {
        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/"))
                .addCategory(Intent.CATEGORY_BROWSABLE);
        ResolveInfo preferred = manager.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY);
        ArrayList<Intent> choices = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (ResolveInfo handler : manager.queryIntentActivities(web, PackageManager.MATCH_DEFAULT_ONLY)) {
            if (handler.activityInfo == null || !handler.activityInfo.exported) continue;
            String pkg = handler.activityInfo.packageName;
            if ("id.fuff.account".equals(pkg) || !seen.add(pkg)) continue;
            Intent choice = new Intent(request).setPackage(pkg);
            if (preferred != null && preferred.activityInfo != null &&
                    pkg.equals(preferred.activityInfo.packageName)) return choice;
            choices.add(choice);
        }
        if (choices.isEmpty()) throw new ActivityNotFoundException();
        if (choices.size() == 1) return choices.get(0);
        Intent chooser = Intent.createChooser(choices.remove(0), "Browser auswählen");
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, choices.toArray(new Intent[0]));
        return chooser;
    }

    private void finishLink(Uri uri) {
        if (linking || !account.pending(uri)) return;
        linking = true;
        render();
        IO.execute(() -> {
            AccountLink.Profile result = null;
            boolean failed = false;
            try {
                result = account.finish(uri);
                if (result != null && !prefs.edit().putString("linked_name", result.name)
                        .putString("linked_picture", result.picture)
                        .putLong("profile_time", System.currentTimeMillis())
                        .putBoolean("onboarding_complete", true).commit()) throw new IllegalStateException();
            } catch (Exception problem) {
                failed = true;
            }
            String text = failed ? "Anmeldung fehlgeschlagen. Versuche es erneut."
                    : result == null ? "Anmeldung abgebrochen" : "Fuff ID verbunden";
            runOnUiThread(() -> {
                linking = false;
                if (isDestroyed() || isFinishing()) return;
                if (unlocked) {
                    render();
                    if (tour == null) notice(text);
                    resumeActions();
                } else pendingNotice = text;
            });
        });
    }

    void disconnect() {
        if (linking) return;
        sheets.confirm("Verbindung trennen?", "Dein Profil wird entfernt. Die Einmalcodes bleiben auf diesem Gerät verfügbar.",
                "Trennen", () -> {
                    prefs.edit().remove("linked_name").remove("linked_picture").remove("profile_time").remove("oauth_state")
                            .remove("oauth_verifier").remove("oauth_started").apply();
                    render();
                    notice("Verbindung getrennt");
                });
    }

    void manageAccount() {
        open(new Intent(Intent.ACTION_VIEW, Uri.parse(AccountLink.ORIGIN + "/account/profil/")));
    }

    void clockSettings() { open(new Intent(Settings.ACTION_DATE_SETTINGS)); }

    private void open(Intent intent) {
        sheets.closeNow();
        try { startActivity(intent); }
        catch (ActivityNotFoundException error) { notice("Diese Ansicht ist nicht verfügbar."); }
    }

    void notice(String message) {
        if (isFinishing() || isDestroyed()) return;
        if (!active) { pendingNotice = message; return; }
        if (banner != null) stage.removeView(banner);
        TextView toast = ui.center(message, 15, WHITE, 540);
        toast.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        toast.setBackground(ui.shape(0xff303038, 23, 0x30ffffff));
        ui.pad(toast, 19, 13, 19, 13);
        int gravity = sheets.showing() ? Gravity.TOP : Gravity.BOTTOM;
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(WRAP, WRAP, gravity | Gravity.CENTER_HORIZONTAL);
        p.setMargins(ui.dp(15), ui.dp(10), ui.dp(15), ui.dp(12) + (dock == null ? 0 : dock.getHeight()));
        banner = toast;
        stage.addView(toast, p);
        ui.appear(toast, sheets.showing() ? -14 : 22, 255);
        android.view.accessibility.AccessibilityManager am = getSystemService(android.view.accessibility.AccessibilityManager.class);
        int ms = am.getRecommendedTimeoutMillis(message.length() > 35 ? 3800 : 2100,
                android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
        timer.postDelayed(() -> {
            if (toast != banner) return;
            Runnable remove = () -> { stage.removeView(toast); if (banner == toast) banner = null; };
            if (ui.motion()) toast.animate().alpha(0).translationY(ui.dp(8)).setInterpolator(EXIT)
                    .setDuration(160).withEndAction(remove).start();
            else remove.run();
        }, ms);
    }
}
