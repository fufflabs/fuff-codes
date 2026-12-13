package id.fuff.authenticator;

import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static id.fuff.authenticator.FuffUi.*;

final class OrganizationSheet {
    private final MainActivity host;
    private final FuffUi ui;
    private final Sheets sheets;
    private final List<Entry> original;
    private final List<CodeOrganization.Suggestion> suggestions;
    private boolean groups;
    private boolean names;
    private boolean order;
    private boolean byGroup;
    private LinearLayout preview;
    private LinearLayout sortOptions;
    private Button apply;
    private int previewLimit = 12;

    OrganizationSheet(MainActivity host, FuffUi ui, Sheets sheets) {
        this.host = host;
        this.ui = ui;
        this.sheets = sheets;
        original = host.entries();
        suggestions = CodeOrganization.suggest(original);
    }

    void open(Runnable back) {
        LinearLayout form = sheets.open("Codes organisieren", back);
        if (original.isEmpty()) {
            ui.note(form, "Füge zuerst einen Code hinzu.", 12);
            ui.add(form, ui.action("Code hinzufügen", 0, true, host::addCode), 16);
            return;
        }

        ui.note(form, "Fuffel nutzt Dienstnamen, Kontonamen und Gruppen auf diesem Gerät.", 12);
        LinearLayout actions = ui.group(form, 16);
        int groupChanges = 0;
        int nameChanges = 0;
        for (int i = 0; i < original.size(); i++) {
            if (!original.get(i).group.equals(suggestions.get(i).group)) groupChanges++;
            if (!original.get(i).service.equals(suggestions.get(i).service)) nameChanges++;
        }
        if (groupChanges > 0) {
            ui.toggle(actions, R.drawable.ic_folder, "Gruppen zuweisen oder erstellen",
                    changes(groupChanges), false, () -> { groups = !groups; refresh(); });
        }
        if (nameChanges > 0) {
            ui.toggle(actions, R.drawable.ic_pencil, "Dienstnamen vereinheitlichen",
                    changes(nameChanges), false, () -> { names = !names; refresh(); });
        }
        ui.toggle(actions, R.drawable.ic_sliders_horizontal, "Reihenfolge ändern", "Nach Dienst oder Gruppe",
                false, () -> { order = !order; refresh(); });
        sortOptions = ui.group(form, 8);
        ui.toggle(sortOptions, R.drawable.ic_folder, "Nach Gruppe sortieren",
                "Wenn aus, gilt Dienst A–Z.", false, () -> { byGroup = !byGroup; refresh(); });
        preview = ui.col();
        ui.add(form, preview, 0);
        apply = ui.add(form, ui.action("Auswahl übernehmen", 0, true, () ->
                host.organize(original, updated(), order ? sortMode() : null)), 16);
        refresh();
    }

    private static String changes(int count) {
        return count == 1 ? "1 Vorschlag" : count + " Vorschläge";
    }

    private int sortMode() {
        return byGroup ? Codes.GROUP : Codes.NAME;
    }

    private List<Entry> updated() {
        return CodeOrganization.apply(original, suggestions, names, groups);
    }

    private void refresh() {
        sortOptions.setVisibility(order ? View.VISIBLE : View.GONE);
        preview.removeAllViews();
        List<Entry> updated = updated();
        apply.setEnabled(order || !updated.equals(original));
        apply.setAlpha(apply.isEnabled() ? 1f : .45f);
        if (!apply.isEnabled()) {
            ui.note(preview, "Wähle aus, was geändert werden soll.", 14);
            return;
        }
        ui.section(preview, order ? "Vorschau aller Codes" : "Vorgeschlagene Änderungen");
        LinearLayout rows = ui.group(preview, 6);
        Map<String, Entry> before = new HashMap<>();
        for (Entry entry : original) before.put(entry.id, entry);
        Codes sort = new Codes();
        sort.sort = sortMode();
        List<Entry> visible = order ? sort.select(updated) : updated;
        int matching = 0;
        for (Entry entry : visible) {
            Entry old = before.get(entry.id);
            if (!order && entry == old) continue;
            if (++matching > previewLimit) continue;
            List<String> details = new ArrayList<>();
            if (!old.service.equals(entry.service)) details.add("Bisher: " + old.service);
            if (!entry.group.isEmpty()) details.add("Gruppe: " + entry.group);
            if (!entry.account.isEmpty() && !ui.preferences.getBoolean("hide_accounts", false)) {
                details.add(entry.account);
            }
            ui.item(rows, R.drawable.ic_key_round, entry.service, details.isEmpty() ? null : String.join("\n", details), null);
        }
        if (matching > previewLimit) {
            ui.add(preview, ui.quiet("Weitere anzeigen (" + (matching - previewLimit) + ")", () -> {
                previewLimit += 12;
                refresh();
            }), 6);
        }
    }
}
