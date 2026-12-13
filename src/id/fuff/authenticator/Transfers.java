package id.fuff.authenticator;

import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import org.json.JSONObject;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static id.fuff.authenticator.MainActivity.*;
import static id.fuff.authenticator.FuffUi.*;

final class Transfers {
    private final MainActivity host;
    private final FuffUi ui;
    private final Sheets sheets;

    Transfers(MainActivity host, FuffUi ui, Sheets sheets) {
        this.host = host;
        this.ui = ui;
        this.sheets = sheets;
    }

    void readImage(Uri uri) {
        host.busy(true, "Bild wird geprüft …");
        host.runWorker(() -> {
            String result = null;
            try {
                Bitmap image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(host.getContentResolver(), uri),
                        (decoder, info, source) -> {
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                            int side = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            if (side > 20000 || side < 20) throw new IllegalArgumentException();
                            decoder.setTargetSampleSize(Math.max(1, (side + 1599) / 1600));
                        });
                try {
                    int w = image.getWidth(), h = image.getHeight();
                    int[] colors = new int[w * h];
                    try {
                        image.getPixels(colors, 0, w, 0, 0, w, h);
                        result = new QRCodeReader().decode(new BinaryBitmap(
                                new HybridBinarizer(new RGBLuminanceSource(w, h, colors)))).getText();
                    } finally {
                        Arrays.fill(colors, 0);
                    }
                } finally {
                    image.recycle();
                }
            } catch (Exception problem) {
                // Parsing failure gets the same generic message as an unsupported QR.
            }
            String payload = result;
            host.runOnUiThread(() -> {
                if (host.isDestroyed() || host.isFinishing()) return;
                host.busy(false, null);
                if (host.available()) host.scanned(payload);
            });
        });
    }

    void selected(Uri uri, int operation) {
        if (operation == IMPORT && host.available() && host.linked()) process(uri, operation, null);
        else password(uri, operation, false);
    }

    private void password(Uri uri, int operation, boolean proton) {
        if (!host.available() || (operation == IMPORT && !host.linked())) return;
        boolean exporting = operation == EXPORT;
        String title = proton ? "Proton-Export öffnen" : exporting ? "Backup erstellen" : operation == VERIFY ? "Backup prüfen" : "Backup öffnen";
        LinearLayout form = sheets.open(title);
        if (exporting) ui.note(form, "Wähle mindestens zwölf Zeichen. Ohne das Passwort kannst du das Backup nicht öffnen.", 14);
        if (operation == VERIFY) ui.note(form, "Prüft die Datei, ohne Codes zu importieren.", 14);
        EditText first = ui.field(form, proton ? "Export-Passwort" : "Backup-Passwort", exporting ? "Mindestens 12 Zeichen" : "Passwort eingeben",
                "", 0, true);
        EditText confirm = exporting ? ui.field(form, "Wiederholen", "Passwort wiederholen", "", 0, true) : null;
        EditText last = exporting ? confirm : first;
        last.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        sheets.onClose(() -> {
            first.setText("");
            if (confirm != null) confirm.setText("");
        });
        String action = exporting ? "Verschlüsselt speichern" : operation == VERIFY ? "Datei prüfen" : "Vorschau öffnen";
        Button submit = ui.add(form, ui.action(action, 0, true, () -> {
            if (!host.available()) return;
            int length = first.length();
            if (length > 256 || length < (exporting ? 12 : 1)) {
                first.setError(length > 256 ? "Höchstens 256 Zeichen" : exporting ? "Mindestens zwölf Zeichen" : "Passwort eingeben");
                ui.keyboard(first, true);
                return;
            }
            if (confirm != null && !android.text.TextUtils.equals(first.getText(), confirm.getText())) {
                confirm.setError("Die Passwörter stimmen nicht überein.");
                ui.keyboard(confirm, true);
                return;
            }
            char[] chars = new char[length];
            first.getText().getChars(0, length, chars, 0);
            sheets.closeNow();
            process(uri, operation, chars);
        }), 22);
        last.setOnEditorActionListener((v, id, key) -> { submit.performClick(); return true; });
        ui.keyboard(first, true);
    }

    private void process(Uri uri, int operation, char[] password) {
        boolean export = operation == EXPORT;
        List<Entry> snapshot = new ArrayList<>(host.entries());
        host.busy(true, export ? "Backup wird verschlüsselt …" : "Backup wird geprüft …");
        host.runWorker(() -> {
            try {
                if (export) {
                    byte[] data = Vault.backup(snapshot, password);
                    try (OutputStream output = host.getContentResolver().openOutputStream(uri, "wt")) {
                        if (output == null) throw new java.io.IOException();
                        output.write(data);
                        output.flush();
                    } finally {
                        Arrays.fill(data, (byte)0);
                    }
                    ui.preferences.edit().putLong("export_time", System.currentTimeMillis()).putBoolean("changed", false).apply();
                    host.runOnUiThread(() -> {
                        if (!complete()) return;
                        host.exported();
                        host.notice("Backup verschlüsselt gespeichert");
                    });
                } else {
                    readBackup(uri, operation, password, snapshot);
                }
            } catch (Exception problem) {
                host.runOnUiThread(() -> {
                    if (!complete()) return;
                    LinearLayout page = sheets.open(export ? "Speichern fehlgeschlagen" : "Backup nicht geöffnet");
                    if (operation == IMPORT) {
                        ui.note(page, "Wähle ein Fuff-Codes-Backup oder einen JSON-Export aus Proton Authenticator.", 16);
                        ui.note(page, "Microsoft stellt Einmalcodes über sein Cloud-Backup wieder her. Für Fuff Codes richte sie beim jeweiligen Dienst neu ein.", 10);
                        ui.add(page, ui.action("Andere Datei auswählen", 0, true, () -> host.chooseFile(IMPORT)), 20);
                        if (password != null) {
                            ui.add(page, ui.quiet("Passwort erneut eingeben", () -> process(uri, IMPORT, null)), 5);
                        }
                    } else {
                        ui.note(page, export ? "Prüfe den Speicherort und den freien Platz."
                                : "Prüfe das Passwort und die Datei. Dein Tresor bleibt unverändert.", 16);
                        ui.add(page, ui.action("Erneut versuchen", 0, true, () -> password(uri, operation, false)), 20);
                    }
                });
            } finally {
                if (password != null) Arrays.fill(password, '\0');
            }
        });
    }

    private void readBackup(Uri uri, int operation, char[] password, List<Entry> current) throws Exception {
        byte[] data;
        try (InputStream input = host.getContentResolver().openInputStream(uri)) {
            data = Vault.read(input);
        }
        try {
            boolean proton = operation == IMPORT && !Vault.hasHeader(data);
            List<Entry> recovered;
            int skipped = 0;
            if (proton) {
                JSONObject document = ProtonExport.read(data);
                if (ProtonExport.encrypted(document)) {
                    if (password == null) {
                        requestPassword(uri, operation, true);
                        return;
                    }
                    byte[] plain = ProtonExport.decrypt(document, password);
                    try {
                        document = ProtonExport.read(plain);
                    } finally {
                        Arrays.fill(plain, (byte) 0);
                    }
                }
                ProtonExport.Result result = ProtonExport.parse(document);
                recovered = result.entries;
                skipped = result.skipped;
            } else {
                if (password == null) {
                    requestPassword(uri, operation, false);
                    return;
                }
                recovered = Vault.restore(new ByteArrayInputStream(data), password);
            }
            int unsupported = skipped;
            host.runOnUiThread(() -> {
                if (!complete()) return;
                if (operation == VERIFY) verify(recovered.size(), Codes.sameContent(current, recovered));
                else if (host.linked()) {
                    offer(current, Codes.additions(current, recovered), recovered.size(), unsupported, proton);
                }
            });
        } finally {
            Arrays.fill(data, (byte) 0);
        }
    }

    private void requestPassword(Uri uri, int operation, boolean proton) {
        host.runOnUiThread(() -> {
            if (complete()) password(uri, operation, proton);
        });
    }

    private boolean complete() {
        if (host.isDestroyed() || host.isFinishing()) return false;
        host.busy(false, null);
        return host.available();
    }

    private void verify(int size, boolean matches) {
        LinearLayout panel = sheets.open("Backup geprüft");
        ui.gap(panel, 14);
        panel.addView(ui.icon(R.drawable.ic_circle_check, MINT, 44));
        ui.add(panel, ui.center(size + (size == 1 ? " Code lesbar" : " Codes lesbar"), 22, WHITE, 680), 15);
        ui.note(panel, matches ? "Die Einträge stimmen mit deinem Tresor überein."
                : "Die Datei ist gültig. Ihr Inhalt unterscheidet sich von deinem Tresor.", 10);
        ui.add(panel, ui.action("Fertig", 0, true, sheets::dismiss), 22);
    }

    private void offer(List<Entry> current, List<Entry> additions, int total, int skipped, boolean proton) {
        LinearLayout panel = sheets.open(proton ? "Aus Proton importieren" : "Backup importieren");
        int count = additions.size();
        String newItems = total == 0 ? "Keine importierbaren Codes" : count == 0 ? "Alles vorhanden" : count == 1 ? "1 neuer Code" : count + " neue Codes";
        ui.add(panel, ui.center(newItems, 22, WHITE, 670), 18);
        ui.note(panel, (total - count) + " bereits vorhanden. Bestehende Einträge bleiben unverändert.", 9);
        if (skipped > 0) ui.note(panel, skipped + (skipped == 1
                ? " Eintrag wird nicht unterstützt." : " Einträge werden nicht unterstützt."), 6);
        if (count > 0) {
            LinearLayout preview = ui.group(panel, 16);
            preview.setBackground(ui.shape(RAISED, 19));
            for (int i = 0; i < Math.min(5, count); i++) {
                Entry e = additions.get(i);
                ui.item(preview, R.drawable.ic_key_round, e.service,
                        e.account.isEmpty() || ui.preferences.getBoolean("hide_accounts", false) ? null : e.account, null);
            }
            if (count > 5) ui.note(panel, "Und " + (count - 5) + " weitere", 10);
            ui.add(panel, ui.action("Importieren", 0, true, () -> {
                if (!host.available() || !host.linked() || !Codes.sameContent(host.entries(), current)) return;
                List<Entry> updated = new ArrayList<>(current);
                updated.addAll(additions);
                host.save(updated, false, true, "Backup importiert");
            }), 18);
        } else ui.add(panel, ui.action("Fertig", 0, true, sheets::dismiss), 18);
    }
}
