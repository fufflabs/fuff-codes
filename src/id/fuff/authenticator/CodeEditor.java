package id.fuff.authenticator;

import android.text.InputType;
import android.hardware.fingerprint.FingerprintManager;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import static id.fuff.authenticator.FuffUi.*;

/** The setup key is entered only on manual creation. It is never shown when editing. */
final class CodeEditor {
    private final MainActivity host;
    private final FuffUi ui;
    private final Sheets sheets;

    CodeEditor(MainActivity host, FuffUi ui, Sheets sheets) {
        this.host = host;
        this.ui = ui;
        this.sheets = sheets;
    }

    void add() {
        LinearLayout form = sheets.open("Code hinzufügen");
        LinearLayout menu = ui.group(form, 19);
        menu.setBackground(ui.shape(RAISED, 19));
        ui.item(menu, R.drawable.ic_scan_line, "QR-Code scannen", "Mit der Kamera", host::askCamera);
        ui.item(menu, R.drawable.ic_image, "Bild auswählen", "QR-Code aus einem Bild lesen",
                () -> host.chooseFile(MainActivity.IMAGE));
        ui.item(menu, R.drawable.ic_keyboard, "Schlüssel eingeben", "Manuell einrichten", () -> edit(null, false));
        ui.note(form, "Verwende nur den Einrichtungscode deines Dienstes.", 16);
    }

    void options(Entry entry) {
        LinearLayout form = sheets.open(entry.service);
        if (!entry.account.isEmpty() && !ui.preferences.getBoolean("hide_accounts", false)) ui.note(form, entry.account, 8);
        LinearLayout menu = ui.group(form, 18);
        menu.setBackground(ui.shape(RAISED, 19));
        ui.item(menu, R.drawable.ic_maximize_2, "Groß anzeigen", null, () -> expand(entry));
        ui.item(menu, R.drawable.ic_star, entry.favorite ? "Aus Favoriten entfernen" : "Als Favorit markieren",
                null, () -> host.store(entry, entry.named(entry.service, entry.account, !entry.favorite),
                        entry.favorite ? "Aus Favoriten entfernt" : "Als Favorit markiert"));
        ui.item(menu, R.drawable.ic_pencil, "Eintrag bearbeiten", null, () -> edit(entry, true));
        ui.item(menu, R.drawable.ic_trash_2, "Eintrag löschen", null, () -> delete(entry), RED, null);
        ui.note(form, parameters(entry), 14);
    }

    private void expand(Entry entry) {
        LinearLayout form = sheets.open(entry.service, () -> options(entry));
        CodeFace single = new CodeFace(ui, host, true);
        single.bind(entry);
        ui.add(form, single, 14);
        if (!entry.account.isEmpty() && !ui.preferences.getBoolean("hide_accounts", false))
            ui.note(form, entry.account, 4);
        ui.note(form, host.hidden() ? "Tippe zum Anzeigen. Tippe erneut, um den Code zu kopieren."
                : "Tippe auf die Zahl, um sie zu kopieren.", 14);
        host.focusedCode(single);
        sheets.onClose(() -> {
            single.reset();
            host.focusedCode(null);
        });
    }

    private CancellationSignal deletion;

    void cancelDeletion() {
        if (deletion != null) sheets.closeNow();
    }

    void delete(Entry entry) {
        String who = entry.service;
        if (!entry.account.isEmpty() && !ui.preferences.getBoolean("hide_accounts", false))
            who += " (" + entry.account + ")";
        sheets.confirm("Eintrag löschen?", "Der Code für " + who
                + " wird von diesem Gerät entfernt. Bestätige anschließend mit deinem Fingerabdruck.",
                "Löschen", () -> fingerprint(entry));
        sheets.onClose(host::closeActions);
    }

    // BiometricPrompt cannot restrict the modality to fingerprints on Android.
    @SuppressWarnings("deprecation")
    private void fingerprint(Entry entry) {
        FingerprintManager manager = host.getSystemService(FingerprintManager.class);
        if (manager == null || !manager.isHardwareDetected() || !manager.hasEnrolledFingerprints()) {
            host.notice("Zum Löschen ist ein eingerichteter Fingerabdruck erforderlich.");
            return;
        }
        LinearLayout form = sheets.open("Mit Fingerabdruck bestätigen");
        TextView hint = ui.note(form, "Lege den Finger auf den Sensor, um den Code für "
                + entry.service + " zu löschen.", 20);
        ui.add(form, ui.quiet("Abbrechen", sheets::closeNow), 14);
        CancellationSignal request = new CancellationSignal();
        deletion = request;
        sheets.onClose(() -> {
            deletion = null;
            request.cancel();
        });
        manager.authenticate(null, request, 0, new FingerprintManager.AuthenticationCallback() {
            @Override public void onAuthenticationFailed() {
                if (deletion == request) hint.setText("Nicht erkannt. Versuche es erneut.");
            }
            @Override public void onAuthenticationHelp(int code, CharSequence text) {
                if (deletion == request) hint.setText(text);
            }
            @Override public void onAuthenticationError(int code, CharSequence text) {
                if (deletion != request) return;
                sheets.closeNow();
                host.notice(text.toString());
            }
            @Override public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult result) {
                if (deletion != request || request.isCanceled() || !sheets.acceptingInput()) return;
                sheets.closeNow();
                if (host.available() && host.entries().contains(entry))
                    host.store(entry, null, "Eintrag gelöscht");
            }
        }, null);
    }

    private static String parameters(Entry entry) {
        return entry.digits + " Stellen  ·  " + entry.period + " Sekunden  ·  " + entry.algorithm;
    }

    void edit(Entry source, boolean existing) {
        boolean manual = source == null;
        LinearLayout form = sheets.open(existing ? "Eintrag bearbeiten" : "Code einrichten",
                existing ? () -> options(source) : this::add);
        EditText service = ui.field(form, "Dienst", "z. B. GitHub", manual ? "" : source.service, 100, false);
        EditText account = ui.field(form, "Konto (optional)", "name@beispiel.de", manual ? "" : source.account, 100, false);
        EditText secret = manual ? ui.field(form, "Geheimer Schlüssel", "Base32-Schlüssel", "", 0, true) : null;
        if (secret != null && ui.showCloud()) {
            ImageView closed = ui.cloud(PRIVATE);
            closed.setVisibility(View.GONE);
            form.addView(closed, ui.dp(68), ui.dp(48));
            secret.setOnFocusChangeListener((v, focus) -> {
                v.setBackground(ui.shape(RAISED, 15, focus ? MINT : TRANSPARENT));
                closed.setVisibility(focus ? View.VISIBLE : View.GONE);
                if (focus) ui.appear(closed, 4, 150);
            });
        }
        EditText group = ui.field(form, "Gruppe (optional)", "z. B. Arbeit", manual ? "" : source.group, 40, false);
        group.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        List<String> groups = Codes.groups(host.entries());
        if (!groups.isEmpty()) {
            HorizontalScrollView choices = new HorizontalScrollView(host);
            choices.setHorizontalScrollBarEnabled(false);
            LinearLayout row = ui.row();
            for (String saved : groups) {
                Button pick = ui.quiet(saved, () -> {
                    group.setText(saved);
                    group.setSelection(saved.length());
                });
                pick.setTextColor(LILAC);
                row.addView(pick);
            }
            choices.addView(row);
            ui.add(form, choices, 2);
        }

        CheckBox favorite = new CheckBox(host);
        favorite.setText("Als Favorit markieren");
        favorite.setTextSize(15);
        favorite.setTextColor(WHITE);
        favorite.setGravity(Gravity.CENTER_VERTICAL);
        favorite.setMinHeight(ui.dp(48));
        favorite.setChecked(!manual && source.favorite);
        ui.pad(favorite, 8, 0, 0, 0);
        ui.add(form, favorite, 5);
        Details details = manual ? new Details(form) : null;
        if (!manual) ui.note(form, parameters(source), 6);
        Button save = ui.action("Speichern", 0, true, () -> {
            String title = service.getText().toString().trim();
            if (title.isEmpty()) {
                error(service, "Gib einen Dienst ein.");
                return;
            }
            String user = account.getText().toString();
            String category = group.getText().toString();
            int period = manual ? details.period() : source.period;
            if (period < 15 || period > 120) {
                details.expand();
                error(details.period, "Wähle 15 bis 120 Sekunden.");
                return;
            }
            try {
                Entry saved = new Entry(manual ? UUID.randomUUID().toString() : source.id,
                        title, user, manual ? secret.getText().toString() : source.key,
                        manual ? details.algorithm : source.algorithm, manual ? details.digits : source.digits,
                        period, favorite.isChecked(), category, existing ? source.rank : Integer.MAX_VALUE);
                if (!existing && Codes.additions(host.entries(), Collections.singletonList(saved)).isEmpty()) {
                    host.notice("Dieser Schlüssel ist schon eingerichtet.");
                    return;
                }
                host.store(existing ? source : null, saved, existing ? "Änderungen gespeichert" : "Code hinzugefügt");
            } catch (IllegalArgumentException issue) {
                if (manual) error(secret, "Prüfe den vollständigen Base32-Schlüssel.");
                else host.notice("Prüfe die Namen des Eintrags.");
            }
        });
        ui.add(form, save, 16);
        if (manual) sheets.onClose(() -> secret.setText(""));
    }

    private void error(EditText field, String message) {
        field.setError(message);
        ui.keyboard(field, true);
        sheets.reveal(field);
    }

    private final class Details {
        String algorithm = "SHA1";
        int digits = 6;
        final EditText period;
        final LinearLayout body;
        final Button show;
        Details(LinearLayout form) {
            show = ui.quiet("Erweiterte Optionen", this::toggle);
            show.setTextColor(LILAC);
            ui.add(form, show, 0);
            body = ui.col();
            body.setVisibility(View.GONE);
            ui.add(form, body, 1);
            ui.note(body, "Ändere diese Werte nur, wenn der Dienst sie vorgibt.", 3);
            segment(body, "Algorithmus", new String[]{"SHA1", "SHA256", "SHA512"}, v -> algorithm = v);
            segment(body, "Stellen", new String[]{"6", "8"}, v -> digits = Integer.parseInt(v));
            period = ui.field(body, "Intervall in Sekunden", "15 bis 120", "30", 3, false);
            period.setInputType(InputType.TYPE_CLASS_NUMBER);
            period.setImeOptions(EditorInfo.IME_ACTION_DONE);
        }

        private void toggle() {
            if (body.getVisibility() == View.GONE) expand();
            else {
                ui.keyboard(period, false);
                body.setVisibility(View.GONE);
                show.setText("Erweiterte Optionen");
            }
        }

        void expand() {
            body.setVisibility(View.VISIBLE);
            show.setText("Optionen ausblenden");
            ui.appear(body, 6, 185);
            sheets.reveal(period);
        }

        int period() {
            try {
                return Integer.parseInt(period.getText().toString());
            } catch (NumberFormatException e) {
                return 0;
            }
        }

        private void segment(LinearLayout parent, String label, String[] choices,
                             java.util.function.Consumer<String> update) {
            ui.section(parent, label);
            LinearLayout row = ui.row();
            row.setBackground(ui.shape(RAISED, 15));
            ui.add(parent, row, 6);
            for (String value : choices) {
                Button select = ui.quiet(value, () -> {
                    update.accept(value);
                    for (int i = 0; i < row.getChildCount(); i++)
                        tint((Button)row.getChildAt(i), value.equals(choices[i]));
                });
                tint(select, row.getChildCount() == 0);
                ui.pad(select, 2, 4, 2, 4);
                row.addView(select, weight());
            }
        }

        private void tint(Button item, boolean chosen) {
            item.setTextColor(chosen ? WHITE : SECONDARY);
            item.setSelected(chosen);
            item.setBackground(ui.ripple(chosen ? 0xff43434e : TRANSPARENT, 15));
        }
    }

    void filters(Codes query) {
        LinearLayout form = sheets.open("Filtern und sortieren");
        LinearLayout options = ui.group(form, 16);
        options.setBackground(ui.shape(RAISED, 19));
        ui.toggle(options, R.drawable.ic_star, "Nur Favoriten", null, query.favoritesOnly, () -> {
            query.favoritesOnly = !query.favoritesOnly;
            host.applyFilter(false);
        });
        List<String> groups = Codes.groups(host.entries());
        if (!groups.isEmpty()) ui.item(options, R.drawable.ic_folder, "Gruppe",
                query.group.isEmpty() ? "Alle Gruppen" : query.group, () -> groups(query, groups));
        ui.section(form, "Sortieren");
        LinearLayout sorts = ui.group(form, 8);
        sorts.setBackground(ui.shape(RAISED, 19));
        for (int i = 0; i < CodesPage.SORTS.length; i++) {
            int index = i;
            choice(sorts, CodesPage.SORTS[i], i == query.sort, () -> {
                query.sort = index;
                host.applyFilter(true);
            });
        }
        ui.add(form, ui.action("Ergebnisse anzeigen", 0, true, sheets::dismiss), 18);
    }

    private void groups(Codes query, List<String> saved) {
        LinearLayout form = sheets.open("Gruppe", () -> filters(query));
        LinearLayout group = ui.group(form, 14);
        group.setBackground(ui.shape(RAISED, 19));
        saved.add(0, "");
        for (String label : saved) {
            choice(group, label.isEmpty() ? "Alle Gruppen" : label, query.group.equalsIgnoreCase(label), () -> {
                query.group = label;
                host.applyFilter(true);
            });
        }
    }

    private void choice(LinearLayout group, String text, boolean selected, Runnable action) {
        View row = ui.item(group, 0, text, null, action, selected ? MINT : WHITE,
                selected ? ui.icon(R.drawable.ic_check, MINT, 21) : new Space(host));
        row.setSelected(selected);
    }
}
