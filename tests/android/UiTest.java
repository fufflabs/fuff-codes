package id.fuff.authenticator;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;

import java.io.*;
import java.util.*;

/** Runs only in the isolated emulator package produced by run.sh. */
public final class UiTest extends Instrumentation {
    Bundle args;
    MainActivity a;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        args = b;
        start();
    }

    void report(String text) {
        Bundle b = new Bundle();
        b.putString("stream", text + "\n");
        sendStatus(1, b);
    }

    void waitStable() {
        waitForIdleSync();
        SystemClock.sleep(720);
        waitForIdleSync();
    }

    String name(View v) {
        return v instanceof TextView
                ? ((TextView) v).getText().toString()
                : String.valueOf(v.getContentDescription());
    }

    View find(View view, String text) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() == 0) return null;
        if (text.equals(name(view)) || text.equals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = parent.getChildCount() - 1; i >= 0; i--) {
                View found = find(parent.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    View root() {
        return a.getWindow().getDecorView();
    }

    void press(String text) {
        runOnMainSync(
                () -> {
                    View v = find(root(), text);
                    if (v == null) throw new AssertionError("Missing " + text);
                    while (!v.isClickable() && v.getParent() instanceof View)
                        v = (View) v.getParent();
                    if (!v.performClick() && !(v instanceof CheckBox))
                        throw new AssertionError("No click " + text);
                });
    }

    void shot(String text) throws Exception {
        waitStable();
        if (!"true".equals(args.getString("capture"))) return;
        Bitmap[] bmp = new Bitmap[1];
        runOnMainSync(
                () -> {
                    View v = root();
                    bmp[0] =
                            Bitmap.createBitmap(
                                    v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
                    v.draw(new Canvas(bmp[0]));
                });
        try (FileOutputStream stream =
                new FileOutputStream(new File(a.getFilesDir(), text + ".png"))) {
            bmp[0].compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
        bmp[0].recycle();
        report(text);
    }

    void launch() {
        Intent i =
                new Intent(getTargetContext(), MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        a = (MainActivity) startActivitySync(i);
    }

    void seed(int count, boolean tour) throws Exception {
        Context context = getTargetContext();
        SharedPreferences p = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        p.edit()
                .clear()
                .putString("linked_name", "Mika")
                .putBoolean("onboarding_complete", true)
                .putBoolean("tour_v3_complete", !tour)
                .putBoolean("tour_v4_complete", !tour)
                .commit();
        ArrayList<Entry> list = new ArrayList<>();
        String[] names = {"GitHub", "Google", "Proton Mail", "Fuff ID", "GitLab", "Discord"};
        for (int i = 0; i < count; i++)
            list.add(
                    new Entry(
                            UUID.randomUUID().toString(),
                            i >= names.length ? "Dienst " + i : names[i],
                            i % 2 == 0 ? "mika@example.org" : "Privat",
                            "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQO"
                                    + "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".charAt(i % 32)
                                    + "Q",
                            i == 2 ? "SHA256" : "SHA1",
                            i == 2 ? 8 : 6,
                            i == 2 ? 60 : 30,
                            i == 0 || i == 1,
                            i == 1 ? "Arbeit" : ""));
        new Vault(context).save(list);
    }

    void until(String text) {
        long end =
                SystemClock.uptimeMillis()
                        + (text.equals("Backup geprüft") || text.equals("1 neuer Code")
                                ? 1800000
                                : 75000);
        boolean[] found = {false};
        while (!found[0] && SystemClock.uptimeMillis() < end) {
            runOnMainSync(() -> found[0] = find(root(), text) != null);
            if (!found[0]) SystemClock.sleep(120);
        }
        if (!found[0]) {
            try {
                shot("fail");
            } catch (Exception e) {
            }
            throw new AssertionError("Missing: " + text);
        }
    }

    void close() {
        runOnMainSync(() -> a.finish());
        waitForIdleSync();
    }

    void page(String tap, String screenshot) throws Exception {
        until(tap);
        press(tap);
        shot(screenshot);
    }

    void check(boolean pass, String info) {
        if (!pass) throw new AssertionError(info);
    }

    boolean visible(String t) {
        boolean[] found = {false};
        runOnMainSync(() -> found[0] = find(root(), t) != null);
        return found[0];
    }

    void input(String title, String value) {
        runOnMainSync(
                () -> {
                    View v = find(root(), title);
                    if (v == null) throw new AssertionError(title);
                    EditText field =
                            v instanceof EditText
                                    ? (EditText) v
                                    : root().findViewById(v.getLabelFor());
                    if (field == null) throw new AssertionError(title);
                    field.setText(value);
                });
    }

    void tap(String what) {
        until(what);
        press(what);
        waitStable();
    }

    void checkNavigationClearance(String visibleAction) {
        runOnMainSync(
                () -> {
                    View action = find(root(), visibleAction);
                    check(action != null, "missing " + visibleAction);
                    View container = action;
                    while (!(container instanceof ScrollView)
                            && !(container instanceof ListView)
                            && container.getParent() instanceof View) {
                        container = (View) container.getParent();
                    }
                    View bar = find(root(), "Fuffel-Hilfe öffnen");
                    check(bar != null && bar.getParent() instanceof Dock, "navigation");
                    Dock dock = (Dock) bar.getParent();
                    Rect viewport = new Rect(), lower = new Rect();
                    check(
                            container.getGlobalVisibleRect(viewport)
                                    && dock.getGlobalVisibleRect(lower)
                                    && viewport.bottom <= lower.top,
                            "navigation covers " + visibleAction);
                });
    }

    void checkLastRow(String label) {
        checkNavigationClearance(label);
        runOnMainSync(
                () -> {
                    View row = find(root(), label);
                    while (!row.isClickable() && row.getParent() instanceof View)
                        row = (View) row.getParent();
                    check(row.isClickable(), "no action on " + label);
                    row.requestRectangleOnScreen(
                            new Rect(0, 0, row.getWidth(), row.getHeight()), true);
                    Rect shown = new Rect();
                    check(
                            row.getGlobalVisibleRect(shown)
                                    && shown.height() >= row.getHeight() - 1,
                            "partially covered " + label);
                });
    }

    void flows() throws Exception {
        seed(0, false);
        launch();
        until("Dein erster Code");
        tap("Code hinzufügen");
        tap("Schlüssel eingeben");
        input("Dienst", "Büro");
        input("Konto (optional)", "alice@example.org");
        input("Geheimer Schlüssel", "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        input("Gruppe (optional)", "Arbeit");
        tap("Als Favorit markieren");
        tap("Erweiterte Optionen");
        tap("SHA256");
        tap("8");
        input("Intervall in Sekunden", "60");
        tap("Speichern");
        until("Dein Einmalcode");
        shot("tip1");
        page("Weiter", "tip2");
        tap("Zu meinen Codes");
        until("Büro");
        List<Entry> list = new Vault(a).load();
        check(list.size() == 1, "added");
        Entry e = list.get(0);
        check(
                e.favorite
                        && "SHA256".equals(e.algorithm)
                        && e.digits == 8
                        && e.period == 60
                        && "Arbeit".equals(e.group),
                "entry fields");
        report("added and read from encrypted vault");
        tap("Codes verdecken");
        until("Code für Büro anzeigen");
        tap("Code für Büro anzeigen");
        check(!visible("Code für Büro anzeigen"), "temporarily reveal");
        tap("Profil");
        tap("Codes");
        until("Code für Büro anzeigen");
        tap("Einstellungen");
        tap("Privatsphäre");
        tap("Kontonamen verbergen");
        tap("Schließen");
        tap("Codes");
        until("Optionen für Büro");
        check(!visible("alice@example.org  ·  Arbeit"), "account name masked");
        tap("Codes anzeigen");
        input("Dienst, Konto oder Gruppe suchen", "buro arbeit");
        until("Büro");
        input("Dienst, Konto oder Gruppe suchen", "xyz");
        until("Keine Treffer");
        tap("Codes");
        until("Keine Treffer");
        input("Dienst, Konto oder Gruppe suchen", "Büro");
        until("Büro");
        input("Dienst, Konto oder Gruppe suchen", "xyz");
        until("Keine Treffer");
        tap("Alles zurücksetzen");
        until("Büro");
        report("empty search, active tab, new query and reset OK");
        tap("Filtern und sortieren");
        tap("Gruppe");
        tap("Arbeit");
        until("Büro");
        shot("group");
        tap("Optionen für Büro");
        tap("Eintrag bearbeiten");
        input("Dienst", "Cloud");
        tap("Speichern");
        until("Cloud");
        check(new Vault(a).load().get(0).key.equals(e.key), "edit preserves key");
        tap("Optionen für Cloud");
        tap("Eintrag löschen");
        tap("Abbrechen");
        until("Cloud");
        check(new Vault(a).load().size() == 1, "cancel delete");
        tap("Optionen für Cloud");
        tap("Eintrag löschen");
        tap("Löschen");
        check(new Vault(a).load().size() == 1, "no deletion without fingerprint");
        close();
        seed(0, false);
        launch();
        until("Dein erster Code");
        tap("Codes");
        until("Dein erster Code");
        check(new Vault(a).load().isEmpty(), "delete");
        tap("Einstellungen");
        tap("Darstellung und Bewegung");
        tap("Fuffel anzeigen");
        tap("Bewegung reduzieren");
        tap("Haptik");
        tap("Schließen");
        check(!visible("Fuffel-Hilfe öffnen"), "no cloud");
        tap("Hilfe und Einführung");
        tap("Einführung starten");
        until("Weiter");
        tap("Überspringen");
        until("Dein erster Code");
        tap("Profil");
        tap("Verbindung trennen");
        tap("Trennen");
        until("Lokales Profil");
        tap("Codes");
        check(!visible("Datei importieren"), "import requires login");
        close();
        launch();
        until("Dein erster Code");
        report("hidden codes, tabs, filter, edit, delete, settings, skip, unlink and relaunch");
    }

    void compact() throws Exception {
        seed(6, false);
        launch();
        until("GitHub");
        shot("narrow-codes");
        checkNavigationClearance("GitHub");
        page("Einstellungen", "narrow-settings");
        checkLastRow("Über Fuff Codes");
        tap("Einstellungen");
        page("Privatsphäre", "narrow-privacy");
        tap("Schließen");
        page("Profil", "narrow-profile");
        checkLastRow("Verbindung trennen");
        tap("Profil");
        page("Fuffel-Hilfe öffnen", "narrow-help");
        page("Einführung starten", "narrow-tour1");
        page("Weiter", "narrow-tour2");
        for (int i = 3; i <= 7; i++) {
            runOnMainSync(
                    () -> {
                        for (String label : new String[] {"Weiter", "Überspringen"}) {
                            View v = find(root(), label);
                            Rect rect = new Rect();
                            check(
                                    v != null
                                            && v.getGlobalVisibleRect(rect)
                                            && rect.height() >= v.getHeight() - 1,
                                    "obscured " + label);
                        }
                    });
            page("Weiter", "narrow-tour" + i);
        }
        tap("Zu meinen Codes");
        page("Code hinzufügen", "narrow-add");
        page("Schlüssel eingeben", "narrow-form");
    }

    void receive(int event, android.net.Uri uri) {
        runOnMainSync(
                () -> a.onActivityResult(event, Activity.RESULT_OK, new Intent().setData(uri)));
    }

    void files() throws Exception {
        seed(0, false);
        getTargetContext()
                .getSharedPreferences("settings", 0)
                .edit()
                .putBoolean("code_tips_complete", true)
                .commit();
        launch();
        until("Dein erster Code");
        String payload =
                "otpauth://totp/Beispiel%3Amika?issuer=Beispiel&secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&algorithm=SHA256&digits=8&period=60";
        com.google.zxing.common.BitMatrix qr =
                new com.google.zxing.qrcode.QRCodeWriter()
                        .encode(payload, com.google.zxing.BarcodeFormat.QR_CODE, 320, 320);
        int[] pixels = new int[320 * 320];
        for (int i = 0; i < pixels.length; i++)
            pixels[i] = qr.get(i % 320, i / 320) ? Color.BLACK : Color.WHITE;
        Bitmap image = Bitmap.createBitmap(pixels, 320, 320, Bitmap.Config.ARGB_8888);
        try (OutputStream s = a.getContentResolver().openOutputStream(LocalFiles.IMAGE, "wt")) {
            image.compress(Bitmap.CompressFormat.PNG, 100, s);
        }
        image.recycle();
        receive(MainActivity.IMAGE, LocalFiles.IMAGE);
        until("Code einrichten");
        until("Beispiel");
        shot("qr");
        tap("Speichern");
        until("Optionen für Beispiel, mika");
        Entry entry = new Vault(a).load().get(0);
        check(
                entry.digits == 8 && entry.period == 60 && entry.algorithm.equals("SHA256"),
                "read image parameters");
        report("image -> confirm -> vault OK");
        runOnMainSync(() -> a.copy(entry));
        runOnMainSync(
                () -> {
                    ClipboardManager cm = a.getSystemService(ClipboardManager.class);
                    ClipData clip = cm.getPrimaryClip();
                    check(
                            clip != null
                                    && clip.getDescription()
                                            .getExtras()
                                            .getBoolean("android.content.extra.IS_SENSITIVE"),
                            "marked sensitive");
                    check(clip.getItemAt(0).getText().length() == 8, "raw length");
                    cm.setPrimaryClip(ClipData.newPlainText("Independent", "Other content"));
                });
        report("copy OK");
        String p = UUID.randomUUID().toString();
        receive(MainActivity.EXPORT, LocalFiles.BACKUP);
        until("Backup-Passwort");
        waitStable();
        input("Backup-Passwort", p);
        input("Wiederholen", p);
        tap("Verschlüsselt speichern");
        long expiry = SystemClock.uptimeMillis() + 1800000;
        while (a.getSharedPreferences("settings", 0).getLong("export_time", 0) == 0
                && SystemClock.uptimeMillis() < expiry
                && !visible("Speichern fehlgeschlagen")) SystemClock.sleep(200);
        check(a.getSharedPreferences("settings", 0).getLong("export_time", 0) > 0, "export");
        check(new File(a.getCacheDir(), "backup").length() > 49, "bytes encrypted");
        waitStable();
        report("exported");
        receive(MainActivity.VERIFY, LocalFiles.BACKUP);
        until("Backup-Passwort");
        waitStable();
        input("Backup-Passwort", p);
        tap("Datei prüfen");
        until("Backup geprüft");
        until("Die Einträge stimmen mit deinem Tresor überein.");
        shot("verified");
        tap("Fertig");
        report("verification matches");
        tap("Optionen für Beispiel, mika");
        tap("Eintrag löschen");
        tap("Löschen");
        check(new Vault(a).load().size() == 1, "no deletion without fingerprint");
        close();
        seed(0, false);
        launch();
        until("Dein erster Code");
        receive(MainActivity.IMPORT, LocalFiles.BACKUP);
        until("Backup-Passwort");
        waitStable();
        input("Backup-Passwort", p);
        tap("Vorschau öffnen");
        until("1 neuer Code");
        shot("preview");
        check(new Vault(a).load().isEmpty(), "preview makes no changes");
        tap("Importieren");
        until("Optionen für Beispiel, mika");
        check(
                Codes.sameContent(Collections.singletonList(entry), new Vault(a).load()),
                "restore data");
        runOnMainSync(
                () -> {
                    ClipboardManager cm = a.getSystemService(ClipboardManager.class);
                    check(
                            "Other content"
                                    .contentEquals(cm.getPrimaryClip().getItemAt(0).getText()),
                            "other clipboard preserved");
                    cm.clearPrimaryClip();
                });
        report("restored after preview and confirmation");
        close();
    }

    void authentication() throws Exception {
        seed(1, false);
        launch();
        until("GitHub");
        SharedPreferences p = a.getSharedPreferences("settings", 0);
        check(
                (a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0,
                "secure window");
        tap("Einstellungen");
        tap("App-Sperre");
        report("confirm-enable");
        until("Jetzt sperren");
        check(p.getBoolean("lock", false), "app lock enabled");
        tap("Jetzt sperren");
        until("App gesperrt");
        check(!visible("GitHub") && !visible("Profil"), "vault hidden");
        shot("locked");
        tap("Entsperren");
        report("confirm-unlock");
        until("Jetzt sperren");
        tap("Codes");
        until("GitHub");
        close();
        launch();
        until("App gesperrt");
        check(!visible("GitHub"), "locked on relaunch");
        tap("Entsperren");
        report("confirm-return");
        until("GitHub");
        runOnMainSync(() -> a.lockNow());
        receive(MainActivity.VERIFY, LocalFiles.BACKUP);
        report("confirm-file");
        until("Backup-Passwort");
        tap("Schließen");
        tap("Einstellungen");
        tap("App-Sperre");
        report("confirm-disable");
        until("Mit der Gerätesperre schützen");
        check(!p.getBoolean("lock", true), "app lock disabled");
        close();
        launch();
        until("GitHub");
        report("lock, resume, file and disable OK");
    }

    void gesture(float dx, float dy, boolean hold) {
        long start = SystemClock.uptimeMillis();
        int[] pos = new int[2];
        runOnMainSync(() -> {
            View v = find(root(), "GitHub");
            v.getLocationOnScreen(pos);
            pos[0] += v.getWidth() / 2;
            pos[1] += v.getHeight() / 2;
        });
        for (int i = 0; i <= 11; i++) {
            float f = Math.min(1, i / 10f);
            int type = i == 0 ? MotionEvent.ACTION_DOWN : i == 11 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), type,
                    pos[0] + dx*f, pos[1] + dy*f, 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            sendPointerSync(event);
            event.recycle();
            SystemClock.sleep(hold && i == 0 ? ViewConfiguration.getLongPressTimeout() + 200 : 20);
        }
        waitStable();
    }

    void gestures() throws Exception {
        seed(3, false);
        launch();
        until("GitHub");
        waitStable();
        float dp = a.getResources().getDisplayMetrics().density;
        gesture(-85*dp, 0, false);
        tap("Löschen");
        until("Eintrag löschen?");
        tap("Abbrechen");
        check(new Vault(a).load().size() == 3, "cancel swipe delete");
        gesture(85*dp, 0, false);
        tap("Bearbeiten");
        until("Eintrag bearbeiten");
        tap("Schließen");
        gesture(0, 123*dp, true);
        Codes q = new Codes();
        q.sort = Codes.MANUAL;
        check(q.select(new Vault(a).load()).get(1).service.equals("GitHub"), "saved drag");
        close();
        launch();
        until("GitHub");
        check(getTargetContext().getSharedPreferences("settings", 0).getInt("sort", -1)
                == Codes.MANUAL, "manual sort restored");
        report("swipe left, cancel, edit and drag OK");
    }

    void organize() throws Exception {
        seed(6, false);
        launch();
        until("GitHub");
        tap("Einstellungen");
        page("Gruppen", "groups");
        page("Arbeit", "group-edit");
        input("Gruppenname", "Beruf");
        tap("Speichern");
        until("Einstellungen");
        check(Codes.members(new Vault(a).load(), "Beruf") == 1, "group name");
        tap("Gruppen");
        tap("Beruf");
        tap("Gruppe auflösen");
        tap("Auflösen");
        until("Einstellungen");
        tap("Codes");
        until("GitHub");
        List<Entry> all = new Vault(a).load();
        check(all.size() == 6 && Codes.groups(all).isEmpty(), "remove only metadata");
        tap("Filtern und sortieren");
        tap("Nur Favoriten");
        tap("Ergebnisse anzeigen");
        until("GitHub");
        check(!visible("Proton Mail"), "favorites only");
        tap("Filter entfernen, Favoriten");
        until("Proton Mail");
        tap("Einstellungen");
        tap("Darstellung und Bewegung");
        tap("Fuffel anzeigen");
        tap("Fuffel anzeigen");
        tap("Bewegung reduzieren");
        tap("Schließen");
        until("Fuffel-Hilfe öffnen");
        tap("Fuffel-Hilfe öffnen");
        tap("Einführung starten");
        until("Weiter");
        tap("Überspringen");
        until("GitHub");
        check(
                a.getSharedPreferences("settings", 0).getBoolean("code_tips_complete", false),
                "skip remembered");
        for (int i = 0; i < 20; i++)
            runOnMainSync(
                    () -> {
                        for (String tab : new String[] {"Profil", "Einstellungen", "Codes"}) {
                            View button = find(root(), tab);
                            if (button == null || !button.isClickable())
                                throw new AssertionError(tab);
                            button.performClick();
                        }
                    });
        until("GitHub");
        report("groups, favorites, switches, skip and repeated tab changes OK");

        String organize = "Codes sortieren und Gruppen erstellen";
        tap("Profil");
        tap("Fuffel-Hilfe öffnen");
        check(!visible(organize), "organizer is absent in Profile");
        tap("Schließen");
        tap("Einstellungen");
        tap("Fuffel-Hilfe öffnen");
        check(!visible(organize), "organizer is absent in Settings");
        tap("Schließen");
        tap("Codes");
        tap("Fuffel-Hilfe öffnen");
        tap(organize);
        tap("Gruppen zuweisen oder erstellen");
        until("Vorgeschlagene Änderungen");
        tap("Schließen");
        check(Codes.groups(new Vault(a).load()).isEmpty(), "dismiss discards suggestions");
        tap("Fuffel-Hilfe öffnen");
        tap(organize);
        tap("Gruppen zuweisen oder erstellen");
        tap("Reihenfolge ändern");
        tap("Nach Gruppe sortieren");
        tap("Auswahl übernehmen");
        until("Codes organisiert");
        check(Codes.members(new Vault(a).load(), "Entwicklung") > 0, "saved proposed groups");
        check(a.getSharedPreferences("settings", 0).getInt("sort", -1) == Codes.GROUP,
                "saved proposed order");
        report("organizer context, preview, discard and confirmation OK");
    }

    void motion() throws Exception {
        seed(5, false);
        SharedPreferences settings = getTargetContext().getSharedPreferences("settings", 0);
        settings.edit().putBoolean("reduce_motion", true).commit();
        launch();
        until("GitHub");
        long deadline = SystemClock.elapsedRealtime() + 90000;
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            report("Enable Android animators now");
            while (!android.animation.ValueAnimator.areAnimatorsEnabled()
                    && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(120);
        }
        check(android.animation.ValueAnimator.areAnimatorsEnabled(), "enable Android animators");
        tap("Einstellungen");
        tap("Darstellung und Bewegung");
        tap("Bewegung reduzieren");
        check(!settings.getBoolean("reduce_motion", true), "motion enabled in the app");
        tap("Schließen");
        tap("Codes");
        until("GitHub");
        // Interrupt a transition without creating a new activity. The final destination,
        // nav highlight and accessibility selection must agree after the motion settles.
        for (String end : new String[] {"Profil", "Einstellungen", "Codes"}) {
            runOnMainSync(
                    () -> {
                        for (String tab : new String[] {"Einstellungen", "Codes", "Profil", end}) {
                            View button = find(root(), tab);
                            check(button != null && button.isClickable(), "tab " + tab);
                            button.performClick();
                        }
                    });
            waitStable();
            runOnMainSync(
                    () -> {
                        for (String tab : Dock.TITLES) {
                            View button = find(root(), tab);
                            check(button != null && button.isSelected() == end.equals(tab),
                                    "selected tab " + tab);
                            check(Math.abs(button.getScaleX() - 1f) < .01f
                                            && Math.abs(button.getScaleY() - 1f) < .01f,
                                    "resting tab scale " + tab);
                        }
                    });
            until(end.equals("Profil") ? "Mika" : end.equals("Codes") ? "GitHub" : "App-Sperre");
            shot("motion-" + end);
        }
        report("interrupted tab transitions and final selection OK");
        tap("Fuffel-Hilfe öffnen");
        tap("Einführung starten");
        until("Schritt 1 von 7");
        tap("Weiter");
        until("Schritt 2 von 7");
        tap("Weiter");
        until("Schritt 3 von 7");
        shot("motion-tour");
        tap("Überspringen");
        tap("Einstellungen");
        tap("Darstellung und Bewegung");
        tap("Bewegung reduzieren");
        check(settings.getBoolean("reduce_motion", false), "motion disabled in the app");
        tap("Schließen");
        tap("Codes");
        until("GitHub");
        report("tour, skip and reduced motion in the same window OK");
        close();
    }

    void dragHeader(String title, int dp) {
        runOnMainSync(
                () -> {
                    View heading = find(root(), title);
                    int[] position = new int[2];
                    heading.getLocationInWindow(position);
                    float x = position[0] + heading.getWidth() / 2f;
                    float y = position[1] + heading.getHeight() / 2f;
                    float distance = dp * a.getResources().getDisplayMetrics().density;
                    long start = SystemClock.uptimeMillis();
                    for (int i = 0; i <= 5; i++) {
                        int what =
                                i == 0
                                        ? MotionEvent.ACTION_DOWN
                                        : i == 5 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
                        MotionEvent event =
                                MotionEvent.obtain(
                                        start, start + i * 18L, what, x, y + distance * i / 5f, 0);
                        root().dispatchTouchEvent(event);
                        event.recycle();
                    }
                });
        waitStable();
    }

    void sheets() throws Exception {
        seed(1, false);
        launch();
        until("GitHub");
        tap("Fuffel-Hilfe öffnen");
        dragHeader("Hilfe", 36);
        check(visible("Einführung starten"), "small drag returns to help");
        dragHeader("Hilfe", 172);
        check(!visible("Einführung starten"), "long drag closes the sheet");
        tap("Code hinzufügen");
        tap("Schlüssel eingeben");
        tap("Erweiterte Optionen");
        until("SHA512");
        tap("Zurück");
        until("Bild auswählen");
        tap("Schließen");
        check(!visible("Bild auswählen"), "dismiss on close");
        until("GitHub");
        close();
        report("short pull, dismissal, form back and close OK");
    }

    void privacy() throws Exception {
        seed(1, false);
        launch();
        until("GitHub");
        tap("Einstellungen");
        tap("Privatsphäre");
        tap("Zwischenablage");
        tap("10 Sekunden");
        tap("Schließen");
        tap("Codes");
        tap("Codes verdecken");
        tap("Code für GitHub anzeigen");
        Entry entry = new Vault(a).load().get(0);
        runOnMainSync(
                () -> {
                    check(a.revealed(entry), "revealed");
                    a.copy(entry);
                    ClipboardManager cm = a.getSystemService(ClipboardManager.class);
                    check(cm.hasPrimaryClip(), "copied");
                });
        until("Code für GitHub anzeigen");
        // The visibility timer starts on reveal. The clipboard timer starts later, on copy.
        check(!a.revealed(entry), "temporary reveal expired");
        long limit = SystemClock.elapsedRealtime() + 6000;
        ClipboardManager cm = a.getSystemService(ClipboardManager.class);
        while (cm.hasPrimaryClip() && SystemClock.elapsedRealtime() < limit) SystemClock.sleep(120);
        check(!cm.hasPrimaryClip(), "clipboard expired");
        tap("Einstellungen");
        tap("Privatsphäre");
        tap("Codes verdecken");
        tap("Codes verdecken");
        tap("Schließen");
        close();
        launch();
        until("Code für GitHub anzeigen");
        close();
        report("temporary reveal, expiry, copy and persistence OK");
    }

    void links() throws Exception {
        seed(1, false);
        launch();
        until("GitHub");
        SharedPreferences p = a.getSharedPreferences("settings", 0);
        AccountLink link = new AccountLink(p);
        android.net.Uri request = link.start();
        check("S256".equals(request.getQueryParameter("code_challenge_method")), "PKCE");
        check("openid profile".equals(request.getQueryParameter("scope")), "minimal scopes");
        android.net.Uri callback = android.net.Uri.parse(request.getQueryParameter("redirect_uri"));
        check(
                !AccountLink.callback(android.net.Uri.parse("fuffcodes:opaque")),
                "filter non-hierarchical");
        check(
                !link.pending(callback.buildUpon().appendQueryParameter("state", "old").build()),
                "stale request");
        android.net.Uri response =
                callback.buildUpon()
                        .appendQueryParameter("state", request.getQueryParameter("state"))
                        .appendQueryParameter("error", "access_denied")
                        .build();
        check(
                !link.pending(
                        response.buildUpon().appendQueryParameter("state", "ambiguous").build()),
                "unique state");
        check(
                link.pending(response) && link.finish(response) == null && !link.pending(response),
                "consume only once");
        check(!p.contains("oauth_verifier"), "no verifier retained");
        android.net.Uri interrupted = link.start();
        android.net.Uri late =
                callback.buildUpon()
                        .appendQueryParameter("state", interrupted.getQueryParameter("state"))
                        .appendQueryParameter("error", "access_denied")
                        .build();
        check(link.pending(late), "before interruption");
        runOnMainSync(
                () ->
                        a.onActivityResult(
                                MainActivity.OFFICIAL_LOGIN, Activity.RESULT_CANCELED, null));
        until("Anmeldung unterbrochen");
        shot("retry");
        check(
                visible("Im Browser anmelden")
                        && !link.pending(late)
                        && !p.contains("oauth_verifier"),
                "interrupted request invalidated");
        check("Mika".equals(p.getString("linked_name", "")), "keep local profile");
        tap("Schließen");
        android.net.Uri next = link.start();
        check(
                !next.getQueryParameter("code_challenge")
                                .equals(interrupted.getQueryParameter("code_challenge"))
                        && !link.pending(late),
                "fresh PKCE after cancellation");
        link.cancel();
        report("PKCE, cancellation and retry OK");
        close();
    }

    void runTest() throws Exception {
        if (!getTargetContext().getPackageName().equals("id.fuff.tests.codes")
                || (getTargetContext().getApplicationInfo().flags
                                & android.content.pm.ApplicationInfo.FLAG_TEST_ONLY)
                        == 0) {
            throw new IllegalStateException(
                    "Use tests/android/run.sh to build a disposable test APK.");
        }
        if ("links".equals(args.getString("type"))) {
            links();
            return;
        }
        if ("privacy".equals(args.getString("type"))) {
            privacy();
            return;
        }
        if ("sheets".equals(args.getString("type"))) {
            sheets();
            return;
        }
        if ("motion".equals(args.getString("type"))) {
            motion();
            return;
        }
        if ("auth".equals(args.getString("type"))) {
            authentication();
            return;
        }
        if ("gestures".equals(args.getString("type"))) { gestures(); return; }
        if ("organize".equals(args.getString("type"))) {
            organize();
            return;
        }
        if ("files".equals(args.getString("type"))) {
            files();
            return;
        }
        if ("flows".equals(args.getString("type"))) {
            flows();
            return;
        }
        if ("compact".equals(args.getString("type"))) {
            compact();
            return;
        }

        getTargetContext().getSharedPreferences("settings", 0).edit().clear().commit();
        new Vault(getTargetContext()).save(new ArrayList<>());
        launch();
        until("Mit Fuff ID anmelden");
        shot("login");
        close();
        seed(0, true);
        launch();
        until("Weiter");
        shot("tour1");
        for (int i = 2; i <= 5; i++) page("Weiter", "tour" + i);
        page("Zu meinen Codes", "empty");
        page("Code hinzufügen", "add");
        page("Schlüssel eingeben", "manual");
        close();
        seed(5, false);
        launch();
        until("GitHub");
        shot("codes");
        checkNavigationClearance("GitHub");
        page("Profil", "profile");
        checkLastRow("Verbindung trennen");
        page("Einstellungen", "settings");
        checkLastRow("Über Fuff Codes");
        tap("Einstellungen");
        page("Backups", "backups");
        press("Schließen");
        waitStable();
        page("Fuffel-Hilfe öffnen", "help");
        press("Schließen");
        waitStable();
        press("Codes");
        waitStable();
        page("Optionen für GitHub, mika@example.org", "options");
        page("Groß anzeigen", "large");
        press("Schließen");
        waitStable();
        page("Filtern und sortieren", "filters");
        press("Schließen");
        waitStable();
        page("Codes verdecken", "hidden");
    }

    @Override
    public void onStart() {
        try {
            runTest();
            report("PASSED");
            finish(Activity.RESULT_OK, new Bundle());
        } catch (Throwable e) {
            report(android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, new Bundle());
        }
    }
}
