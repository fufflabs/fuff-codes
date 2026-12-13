package id.fuff.authenticator;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import static id.fuff.authenticator.FuffUi.*;

/** The search field and ListView survive tab switches. Only visible rows have a running timer. */
final class CodesPage extends LinearLayout {
    static final String[] SORTS = {"Favoriten zuerst", "Dienst A–Z", "Zuletzt hinzugefügt", "Nach Gruppe", "Eigene Reihenfolge"};
    interface Host extends CodeFace.Actions {
        void addCode();
        void restore();
        void filters();
        void quick(Entry entry, boolean delete);
        void reorder(List<Entry> source, List<Entry> visible, int from, int to);
        void mask();
        boolean linked();
    }
    private final FuffUi ui;
    private final Host host;
    private final Codes query;
    private final ImageButton mask, add;
    final LinearLayout tools;
    final FrameLayout searchBox;
    private final EditText search;
    private final ImageButton filter, clear;
    private final Button activeFilters;
    private final FrameLayout body;
    private final CardList list;
    private final Adapter adapter = new Adapter();
    private List<Entry> all = new ArrayList<>(), shown = new ArrayList<>();
    private View onboardingAdd;
    private boolean ignoreChanges;

    CodesPage(FuffUi ui, Host host, Codes query) {
        super(ui.context);
        this.ui = ui;
        this.host = host;
        this.query = query;
        setOrientation(VERTICAL);
        setFocusableInTouchMode(true);
        requestFocus();
        LinearLayout bar = ui.row();
        ui.pad(bar, ui.margin - 2, 9, ui.margin - 2, 10);
        mask = ui.iconButton("Codes verdecken", R.drawable.ic_eye_off, SURFACE, WHITE, host::mask);
        add = ui.iconButton("Code hinzufügen", R.drawable.ic_plus, WHITE, BLACK, host::addCode);
        TextView heading = ui.center("Codes", 30, WHITE, 720);
        bar.addView(mask, ui.dp(48), ui.dp(48));
        bar.addView(heading, weight());
        bar.addView(add, ui.dp(48), ui.dp(48));
        ui.add(this, bar, 0);

        tools = ui.row();
        ui.pad(tools, ui.margin, 3, ui.margin, 13);
        searchBox = new FrameLayout(getContext());
        searchBox.setBackground(ui.shape(SURFACE, 17));
        ImageView lens = ui.icon(R.drawable.ic_search, SECONDARY, 19);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.dp(19), ui.dp(19), Gravity.START | Gravity.CENTER_VERTICAL);
        lp.setMarginStart(ui.dp(14));
        searchBox.addView(lens, lp);
        search = new EditText(getContext(), null, 0);
        search.setMinimumHeight(ui.dp(48));
        search.setTextColor(WHITE);
        search.setHint("Suchen");
        search.setContentDescription("Dienst, Konto oder Gruppe suchen");
        search.setTextSize(16);
        search.setHintTextColor(SECONDARY);
        search.setSingleLine(true);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
        search.setSaveEnabled(false);
        ui.pad(search, 42, 9, 44, 9);
        searchBox.addView(search, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_VERTICAL));
        clear = ui.iconButton("Suche löschen", R.drawable.ic_circle_x, TRANSPARENT, SECONDARY, () -> search.setText(""));
        searchBox.addView(clear, new FrameLayout.LayoutParams(ui.dp(48), ui.dp(48), Gravity.CENTER_VERTICAL | Gravity.END));
        tools.addView(searchBox, weight());
        ui.gapHorizontal(tools, 10);
        filter = ui.iconButton("Filtern und sortieren", R.drawable.ic_sliders_horizontal, SURFACE, WHITE,
                () -> { closeSearch(); host.filters(); });
        tools.addView(filter, ui.dp(48), ui.dp(48));
        ui.add(this, tools, 0);
        activeFilters = ui.quiet("", () -> {
            query.clearFilters();
            update(all, true);
        });
        activeFilters.setTextSize(14);
        activeFilters.setTextColor(LILAC);
        activeFilters.setContentDescription("Alle Filter entfernen");
        ui.add(this, activeFilters, 1);
        body = new FrameLayout(getContext());
        body.setClipChildren(true);
        addView(body, new LayoutParams(MATCH, 0, 1f));
        list = new CardList(ui, host, body);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(ui.dp(11));
        list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(true);
        list.setClipToPadding(false);
        list.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        list.setCacheColorHint(Color.TRANSPARENT);
        ui.pad(list, ui.margin, 0, ui.margin, 5);
        list.setAdapter(adapter);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL && search.isFocused()) closeSearch();
            }
            @Override public void onScroll(AbsListView view, int start, int count, int total) {}
        });
        body.addView(list, full());
        search.setOnFocusChangeListener((v, focus) -> {
            searchBox.setBackground(ui.shape(SURFACE, 17, focus ? 0x75ffffff : 0));
        });
        search.setOnEditorActionListener((v, action, event) -> { closeSearch(); return true; });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (ignoreChanges) return;
                query.query = s.toString();
                refreshList(true);
            }
            public void afterTextChanged(Editable s) {}
        });
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        return !isEnabled() || super.dispatchTouchEvent(event);
    }

    void update(List<Entry> entries, boolean resetScroll) {
        boolean empty = entries.isEmpty();
        all = entries;
        if (empty) query.clearFilters();
        if (!query.group.isEmpty() && entries.stream().noneMatch(e -> e.group.equalsIgnoreCase(query.group))) {
            query.group = "";
        }
        mask.setVisibility(empty ? INVISIBLE : VISIBLE);
        add.setVisibility(empty ? INVISIBLE : VISIBLE);
        tools.setVisibility(empty ? GONE : VISIBLE);
        if (!query.query.contentEquals(search.getText())) {
            ignoreChanges = true;
            search.setText(query.query);
            ignoreChanges = false;
        }
        refreshMask();
        refreshList(resetScroll);
    }

    void refreshMask() {
        boolean hidden = host.hidden();
        mask.setImageDrawable(ui.glyph(hidden ? R.drawable.ic_eye : R.drawable.ic_eye_off, WHITE, 22));
        mask.setContentDescription(hidden ? "Codes anzeigen" : "Codes verdecken");
        refresh(System.currentTimeMillis() / 1000L);
    }

    private void refreshList(boolean resetScroll) {
        list.cancelGesture();
        shown = query.select(all);
        list.items(all, shown);
        clear.setVisibility(query.query.isEmpty() ? GONE : VISIBLE);
        filter.setBackground(ui.ripple(query.filtered() || query.sort != Codes.FAVORITES ? LILAC : SURFACE, 18));
        filter.setImageDrawable(ui.glyph(R.drawable.ic_sliders_horizontal,
                query.filtered() || query.sort != Codes.FAVORITES ? BLACK : WHITE, 22));
        activeFilters.setVisibility(query.filtered() ? VISIBLE : GONE);
        if (query.filtered()) {
            String name = query.favoritesOnly ? "Favoriten" : "";
            if (!query.group.isEmpty()) name += (name.isEmpty() ? "" : " · ") + query.group;
            activeFilters.setText(name + "   ×");
            activeFilters.setContentDescription("Filter entfernen, " + name);
        }
        while (body.getChildCount() > 1) body.removeViewAt(1);
        onboardingAdd = add;
        list.setVisibility(shown.isEmpty() ? GONE : VISIBLE);
        adapter.notifyDataSetChanged();
        // Android can synchronously ask the adapter for the ID at the new
        // position, even while the old list is still waiting for layout.
        if (shown.isEmpty()) empty(all.isEmpty());
        else if (resetScroll) list.setSelection(0);
    }

    private void empty(boolean first) {
        LinearLayout panel = ui.col();
        ui.pad(panel, ui.margin, 20, ui.margin, 24);
        panel.setGravity(Gravity.CENTER);
        if (first) {
            panel.addView(new Emblem(ui, false), ui.dp(164), ui.dp(126));
            ui.add(panel, ui.center("Dein erster Code", 25, WHITE, 700), 17);
            ui.note(panel, "Scanne den QR-Code eines Dienstes oder gib seinen Schlüssel ein.", 9);
            onboardingAdd = ui.add(panel, ui.action("Code hinzufügen", 0, true, host::addCode), 26);
            if (host.linked()) ui.add(panel, ui.quiet("Datei importieren", host::restore), 4);
        } else {
            panel.addView(ui.icon(R.drawable.ic_search, SECONDARY, 36));
            ui.add(panel, ui.center("Keine Treffer", 21, WHITE, 650), 14);
            ui.note(panel, "Ändere die Suche oder entferne die Filter.", 8);
            ui.add(panel, ui.quiet("Alles zurücksetzen", () -> {
                closeSearch();
                query.clearFilters();
                update(all, true);
            }), 10);
        }
        ScrollView scroll = ui.scroll(panel);
        body.addView(scroll, full());
    }

    boolean closeSearch() {
        if (!search.isFocused()) return false;
        requestFocus();
        ui.keyboard(search, false);
        return true;
    }

    void refresh(long now) {
        if (!isShown()) return;
        list.refreshLift(now);
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            ((CardList.Row)v).face.refresh(now);
        }
    }

    boolean cancelGesture() { return list.cancelGesture(); }

    void toTop() {
        if (shown.isEmpty()) return;
        if (ui.motion()) list.smoothScrollToPositionFromTop(0, 0, 225);
        else list.setSelection(0);
    }

    View addTarget() { return onboardingAdd; }
    View firstTarget() { return list.getChildAt(0); }
    int first() { return list.getFirstVisiblePosition(); }
    int offset() { return list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop() - list.getPaddingTop(); }
    void position(int row, int offset) {
        if (!shown.isEmpty()) list.setSelectionFromTop(Math.max(0, Math.min(row, shown.size() - 1)), offset);
    }

    void forget() {
        list.cancelGesture();
        for (int i = 0; i < list.getChildCount(); i++) ((CardList.Row)list.getChildAt(i)).face.reset();
        all = shown = new ArrayList<>();
        list.items(all, shown);
        list.setAdapter(null);
    }

    private final class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Entry getItem(int position) { return shown.get(position); }
        public long getItemId(int position) {
            if (position < 0 || position >= shown.size()) return AdapterView.INVALID_ROW_ID;
            return java.util.UUID.fromString(getItem(position).id).getMostSignificantBits();
        }
        @Override public boolean hasStableIds() { return true; }
        public View getView(int position, View recycled, ViewGroup parent) {
            CardList.Row card = recycled instanceof CardList.Row ? (CardList.Row) recycled : list.new Row();
            card.bind(getItem(position));
            return card;
        }
    }
}
