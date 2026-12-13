package id.fuff.authenticator;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import static id.fuff.authenticator.FuffUi.*;

/** Signed-in destinations, grouped by the user's task. */
final class HomePages {
    private final MainActivity host;
    private final FuffUi ui;
    private final SharedPreferences prefs;
    private final Sheets sheets;
    final ScrollView profile, settings;
    private final LinearLayout account, options;
    View lockRow, backupRow, helpRow, userRow;

    HomePages(MainActivity host, FuffUi ui, Sheets sheets) {
        this.host = host;
        this.ui = ui;
        this.sheets = sheets;
        this.prefs = ui.preferences;
        account = content();
        options = content();
        profile = ui.scroll(account);
        settings = ui.scroll(options);
    }

    private LinearLayout content() {
        LinearLayout l = ui.col();
        ui.pad(l, ui.margin, 9, ui.margin, 12);
        l.setHorizontalGravity(Gravity.CENTER_HORIZONTAL);
        return l;
    }

    private void heading(LinearLayout page, String title) {
        page.removeAllViews();
        TextView heading = ui.center(title, ui.compact || ui.large ? 26 : 30, WHITE, 720);
        heading.setMinimumHeight(ui.dp(48));
        ui.add(page, heading, 0);
    }

    static String date(long timestamp) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.GERMANY)
                .format(new Date(timestamp));
    }

    private String backupTitle() {
        long time = prefs.getLong("export_time", 0);
        if (time == 0) return "Noch kein Backup erstellt";
        if (prefs.getBoolean("changed", true)) return "Änderungen seit dem Backup";
        return "Gesichert am " + date(time);
    }

    private boolean profileStale = true;
    private boolean settingsStale = true;

    void invalidate() {
        profileStale = true;
        settingsStale = true;
    }

    void prepare(int tab, List<Entry> entries, boolean linking) {
        if (tab == Dock.PROFILE && profileStale) {
            profileStale = false;
            buildProfile(entries, linking);
        } else if (tab == Dock.SETTINGS && settingsStale) rebuildSettings();
    }

    private void buildProfile(List<Entry> entries, boolean linking) {
        String name = prefs.getString("linked_name", "");
        boolean linked = host.linked();
        heading(account, "Profil");
        LinearLayout id = ui.col();
        id.setGravity(Gravity.CENTER_HORIZONTAL);
        userRow = ui.add(account, id, 12);
        if (linked) {
            String initials = name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
            TextView avatar = ui.center(initials, 32, 0xff241933, 700);
            avatar.setBackground(ui.gradient(0xffe6d9fc, 0xffb392fa, 42));
            avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            View portrait = avatar;
            String encoded = prefs.getString("linked_picture", null);
            if (encoded != null && encoded.length() < 350000) {
                try {
                    byte[] data = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT);
                    android.graphics.BitmapFactory.Options info = new android.graphics.BitmapFactory.Options();
                    info.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, info);
                    if (info.outWidth > 0 && info.outHeight > 0 && info.outWidth <= 1024 && info.outHeight <= 1024) {
                        android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (bitmap != null) {
                            ImageView image = new ImageView(host);
                            image.setImageBitmap(bitmap);
                            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            image.setBackground(ui.shape(SURFACE, 35));
                            image.setClipToOutline(true);
                            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                            portrait = image;
                        }
                    }
                } catch (IllegalArgumentException ignored) { }
            }
            id.addView(portrait, ui.dp(70), ui.dp(70));
            TextView title = ui.center(name, 25, WHITE, 680);
            title.setMaxLines(3);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ui.add(id, title, 9);
            LinearLayout status = ui.row();
            status.setGravity(Gravity.CENTER);
            status.addView(ui.icon(R.drawable.ic_check, MINT, 17));
            ui.gapHorizontal(status, 5);
            status.addView(ui.label("Mit Fuff ID verbunden", 14, MINT, 500));
            ui.add(id, status, 6);
        } else {
            id.addView(ui.icon(R.drawable.ic_circle_user_round, LILAC, 62));
            ui.add(id, ui.center("Lokales Profil", 22, WHITE, 660), 14);
            ui.note(id, "Verbinde Fuff ID, um ein Backup zu importieren.", 6);
        }
        if (linking) ui.note(account, "Anmeldung wird geprüft …", 12);
        else if (!linked) ui.add(account, ui.action("Mit Fuff ID anmelden", 0, true, host::startLink), 16);

        ui.section(account, "Auf diesem Gerät");
        LinearLayout summary = ui.group(account, 8);
        LinearLayout counts = ui.row();
        ui.pad(counts, 4, 11, 4, 11);
        stat(counts, entries.size(), "Codes", () -> host.showList(false));
        stat(counts, Codes.favorites(entries), "Favoriten", () -> host.showList(true));
        ui.add(summary, counts, 0);
        ui.item(summary, R.drawable.ic_file_key, "Backups", backupTitle(), this::backupMenu);

        if (linked) {
            ui.section(account, "Fuff ID");
            LinearLayout connection = ui.group(account, 8);
            ui.item(connection, R.drawable.ic_user_round, "Konto verwalten", "Im Browser öffnen", host::manageAccount);
            long last = prefs.getLong("profile_time", 0);
            ui.item(connection, R.drawable.ic_refresh_cw, "Profil aktualisieren",
                    last > 0 ? "Zuletzt am " + date(last) : null, host::startLink);
            ui.item(connection, R.drawable.ic_unlink, "Verbindung trennen", null, host::disconnect, RED, null);
        }
        ui.note(account, "Deine Codes bleiben auf diesem Gerät.", 12);
    }

    private void stat(LinearLayout row, int count, String what, Runnable action) {
        if (row.getChildCount() > 0) {
            View line = new View(host);
            line.setBackgroundColor(HAIRLINE);
            row.addView(line, Math.max(1, ui.dp(.5f)), ui.dp(38));
        }
        LinearLayout stat = ui.col();
        stat.setGravity(Gravity.CENTER);
        stat.setMinimumHeight(ui.dp(56));
        stat.setBackground(ui.ripple(TRANSPARENT, 15));
        stat.setOnClickListener(v -> action.run());
        stat.setFocusable(true);
        stat.setContentDescription(what + " anzeigen, " + count);
        ui.add(stat, ui.center(Integer.toString(count), 26, WHITE, 700), 0);
        ui.add(stat, ui.center(what, 14, SECONDARY, 450), 3);
        row.addView(stat, weight());
    }

    void rebuildSettings() {
        settingsStale = false;
        heading(options, "Einstellungen");
        ui.section(options, "Sicherheit");
        LinearLayout security = ui.group(options, 8);
        lockRow = ui.toggle(security, R.drawable.ic_lock_keyhole, "App-Sperre",
                prefs.getBoolean("lock", false) ? "Beim Verlassen sperren" : "Mit der Gerätesperre schützen",
                prefs.getBoolean("lock", false), host::toggleLock, true);
        ui.item(security, R.drawable.ic_eye_off, "Privatsphäre", "Anzeige und Zwischenablage", this::privacy);
        if (prefs.getBoolean("lock", false)) ui.item(security, R.drawable.ic_lock_keyhole_open,
                "Jetzt sperren", null, host::lockNow);

        ui.section(options, "Daten");
        LinearLayout transfer = ui.group(options, 8);
        backupRow = ui.item(transfer, R.drawable.ic_file_key, "Backups", backupTitle(), this::backupMenu);
        ui.item(transfer, R.drawable.ic_folder, "Gruppen", "Codes organisieren", this::manageGroups);

        ui.section(options, "App");
        LinearLayout app = ui.group(options, 8);
        ui.item(app, R.drawable.ic_sliders_horizontal, "Darstellung und Bewegung", null, this::appearance);
        helpRow = ui.item(app, R.drawable.ic_circle_help, "Hilfe und Einführung", null, this::help);
        ui.item(app, R.drawable.ic_info, "Über Fuff Codes", null, this::about);
    }

    private void manageGroups() {
        LinearLayout form = sheets.open("Gruppen");
        List<Entry> entries = host.entries();
        List<String> groups = Codes.groups(entries);
        if (groups.isEmpty()) {
            form.addView(ui.icon(R.drawable.ic_folder, LILAC, 40));
            ui.add(form, ui.center("Codes ordnen", 22, WHITE, 660), 14);
            ui.note(form, "Gib beim Hinzufügen oder Bearbeiten eines Codes eine Gruppe ein, zum Beispiel „Arbeit“.", 10);
            if (entries.isEmpty()) ui.add(form, ui.action("Code hinzufügen", 0, true, host::addCode), 22);
            else ui.add(form, ui.action("Zu meinen Codes", 0, true, () -> {
                sheets.closeNow();
                host.showList(false);
            }), 22);
            return;
        }
        ui.note(form, "Wähle eine Gruppe, um ihren Namen zu ändern oder die Zuordnung aufzuheben.", 12);
        LinearLayout list = ui.group(form, 18);
        list.setBackground(ui.shape(RAISED, 19));
        for (String label : groups) {
            int count = Codes.members(entries, label);
            ui.item(list, R.drawable.ic_folder, label, count + (count == 1 ? " Code" : " Codes"),
                    () -> changeGroup(label));
        }
    }

    private void changeGroup(String from) {
        LinearLayout form = sheets.open("Gruppe bearbeiten", this::manageGroups);
        EditText name = ui.field(form, "Gruppenname", "z. B. Arbeit", from, 40, false);
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        ui.note(form, "Die Änderung gilt für alle Codes dieser Gruppe.", 12);
        ui.add(form, ui.action("Speichern", 0, true, () -> {
            String to = name.getText().toString().trim();
            if (to.isEmpty()) {
                name.setError("Gib der Gruppe einen Namen.");
                ui.keyboard(name, true);
            } else if (from.equals(to)) {
                sheets.dismiss();
            } else if (!from.equalsIgnoreCase(to) && Codes.members(host.entries(), to) != 0) {
                name.setError("Diese Gruppe gibt es bereits.");
                ui.keyboard(name, true);
            } else host.regroup(from, to);
        }), 20);
        Button remove = ui.quiet("Gruppe auflösen", () -> sheets.confirm("Gruppe auflösen?",
                "Alle Codes bleiben erhalten. Nur die Zuordnung zu „" + from + "“ wird entfernt.",
                "Auflösen", () -> host.regroup(from, "")));
        remove.setTextColor(RED);
        ui.add(form, remove, 5);
    }

    void backupMenu() {
        LinearLayout panel = sheets.open("Backups");
        ui.add(panel, ui.center("Gerätewechsel", 22, WHITE, 650), 18);
        ui.note(panel, "Du brauchst die verschlüsselte Datei und dein Backup-Passwort. Bewahre beides getrennt auf.", 9);
        LinearLayout actions = ui.group(panel, 19);
        actions.setBackground(ui.shape(RAISED, 19));
        ui.item(actions, R.drawable.ic_file_up, "Backup erstellen", "Alle Codes als Datei sichern",
                () -> host.chooseFile(MainActivity.EXPORT));
        if (host.linked()) ui.item(actions, R.drawable.ic_file_down, "Datei importieren", "Fuff Codes oder Proton Authenticator",
                () -> host.chooseFile(MainActivity.IMPORT));
        else ui.item(actions, R.drawable.ic_user_round, "Für Import anmelden", "Mit Fuff ID verbinden", host::startLink);
        ui.item(actions, R.drawable.ic_file_check_2, "Backup prüfen", "Datei und Passwort testen",
                () -> host.chooseFile(MainActivity.VERIFY));
        long exported = prefs.getLong("export_time", 0);
        long imported = prefs.getLong("import_time", 0);
        if (exported != 0) ui.note(panel, "Zuletzt exportiert am " + date(exported), 17);
        if (imported != 0) ui.note(panel, "Zuletzt importiert am " + date(imported), 10);
        if (exported != 0 && prefs.getBoolean("changed", true))
            ui.note(panel, "Seitdem hat sich dein Tresor geändert.", 8);
    }

    private void privacy() {
        LinearLayout panel = sheets.open("Privatsphäre");
        LinearLayout group = ui.group(panel, 17);
        group.setBackground(ui.shape(RAISED, 19));
        option(group, R.drawable.ic_eye_off, "Codes verdecken", "Tippen zeigt einen Code zehn Sekunden lang.", "masked", false);
        option(group, R.drawable.ic_user_round, "Kontonamen verbergen", "In der Liste nur den Dienst zeigen.",
                "hide_accounts", false);
        int limit = prefs.getInt("clip_seconds", 30);
        ui.item(group, R.drawable.ic_clipboard_check, "Zwischenablage", limit + " Sekunden", this::clipboard);
        ui.note(panel, "Beim App-Wechsel werden eingeblendete Codes wieder verdeckt.", 15);
    }

    private void clipboard() {
        LinearLayout panel = sheets.open("Zwischenablage", this::privacy);
        ui.note(panel, "Fuff Codes löscht den kopierten Code spätestens beim Ablauf, solange Android den Zugriff erlaubt. Andere Inhalte bleiben erhalten.", 12);
        LinearLayout group = ui.group(panel, 18);
        group.setBackground(ui.shape(RAISED, 19));
        for (int delay : new int[]{10, 20, 30}) {
            boolean chosen = prefs.getInt("clip_seconds", 30) == delay;
            ui.item(group, 0, delay + " Sekunden", null, () -> {
                prefs.edit().putInt("clip_seconds", delay).apply();
                privacy();
            }, WHITE, chosen ? ui.icon(R.drawable.ic_check, MINT, 21) : new Space(host));
        }
    }

    void appearance() {
        LinearLayout panel = sheets.open("Darstellung");
        LinearLayout group = ui.group(panel, 17);
        group.setBackground(ui.shape(RAISED, 19));
        option(group, R.drawable.ic_cloud, "Fuffel anzeigen", "Hilfe neben den Tabs", "fuffel", true);
        option(group, R.drawable.ic_accessibility, "Bewegung reduzieren", "Ohne Gleiten und Schweben",
                "reduce_motion", false);
        option(group, R.drawable.ic_vibrate, "Haptik", "Kurzes Feedback beim Kopieren", "haptics", true);
        ui.note(panel, "Schriftgröße und Systemanimationen kannst du auch direkt in Android einstellen.", 16);
    }

    private void option(LinearLayout group, int icon, String name, String note, String key, boolean def) {
        ui.toggle(group, icon, name, note, prefs.getBoolean(key, def), () -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
            host.preferencesChanged(key);
        });
    }

    void help() { help(false); }

    void help(boolean fromCodes) {
        LinearLayout panel = sheets.open("Hilfe");
        if (ui.showCloud()) {
            ImageView image = ui.cloud(HAPPY);
            panel.addView(image, ui.dp(92), ui.dp(66));
            ui.appear(image, 6, 235);
        }
        LinearLayout group = ui.group(panel, 12);
        group.setBackground(ui.shape(RAISED, 19));
        ui.item(group, R.drawable.ic_circle_play, "Einführung starten", null, host::startTour);
        ui.item(group, R.drawable.ic_scan_line, "Wie füge ich Codes hinzu?", null,
                () -> answer("Code hinzufügen", "Öffne beim Dienst die Zwei-Faktor-Anmeldung. Wähle dort die Authentifizierungs-App und scanne den QR-Code. Alternativ kannst du den Schlüssel eingeben.", "Code hinzufügen", host::addCode));
        ui.item(group, R.drawable.ic_timer, "Ein Code wird abgelehnt", null,
                () -> answer("Code prüfen", "Prüfe Dienst und Konto. Warte auf den nächsten Code und gib ihn direkt ein. Stimmen Uhrzeit und Zeitzone deines Geräts? Stelle sie in Android auf automatisch.", "Uhrzeit prüfen", host::clockSettings));
        ui.item(group, R.drawable.ic_shield_check, "Was bleibt auf dem Gerät?", null,
                () -> answer("Deine Daten", "Bei der Anmeldung erhält Fuff Codes deine Konto-ID und deinen Nutzernamen. Nur der Name bleibt im Profil. Deine Schlüssel und Gruppennamen bleiben im lokalen Tresor. Gib Codes nur direkt beim richtigen Dienst ein.", null, null));
        ui.item(group, R.drawable.ic_smartphone, "Ich wechsle mein Handy", null, this::backupMenu);
        if (fromCodes) {
            LinearLayout tools = ui.group(panel, 12);
            ui.item(tools, R.drawable.ic_sliders_horizontal, "Codes sortieren und Gruppen erstellen",
                    "Vorschläge prüfen", () -> new OrganizationSheet(host, ui, sheets).open(() -> help(true)));
        }
    }

    private void answer(String title, String info, String action, Runnable next) {
        LinearLayout panel = sheets.open(title, this::help);
        ui.note(panel, info, 18);
        if (next != null) ui.add(panel, ui.action(action, 0, true, next), 22);
    }

    void about() {
        LinearLayout panel = sheets.open("Fuff Codes");
        String version;
        try {
            version = host.getPackageManager().getPackageInfo(host.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            version = "";
        }
        panel.addView(new Emblem(ui, true), ui.dp(124), ui.dp(96));
        ui.add(panel, ui.center("Version " + version, 19, WHITE, 630), 12);
        ui.note(panel, "Zeitbasierte Einmalcodes für Android. Nach dem Einrichten funktionieren deine Codes auch offline.", 8);
        ui.section(panel, "Lizenzen");
        LinearLayout licenses = ui.group(panel, 8);
        licenses.setBackground(ui.shape(RAISED, 19));
        for (String name : new String[]{"Lucide", "ZXing", "Bouncy Castle"}) {
            ui.item(licenses, R.drawable.ic_book_open, name, null, () -> {
                try (java.io.InputStream input = host.getAssets().open("licenses/" + name + "-LICENSE.txt");
                     java.util.Scanner reader = new java.util.Scanner(input, "UTF-8")) {
                    String license = reader.useDelimiter("\\A").next();
                    LinearLayout page = sheets.open(name, this::about);
                    ui.add(page, ui.label(license, 14, SECONDARY, 400), 16);
                } catch (java.io.IOException error) {
                    host.notice("Lizenz konnte nicht geöffnet werden.");
                }
            });
        }
    }
}
