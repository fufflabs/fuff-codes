package id.fuff.authenticator;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.json.JSONObject;

public final class CodesTest {
    private static Entry entry(String service, String account, String group, String key, boolean star) {
        return new Entry(UUID.randomUUID().toString(), service, account, key, "SHA1", 6, 30, star, group);
    }

    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        Entry one = entry("Zebra", "Beruf", "Arbeit", "GEZDGNBVGY3TQOJQ", false);
        Entry two = entry("Büro", "Groß", "Privat", "GEZDGNBVGY3TQOJA", true);
        Entry three = entry("Anlage", "Buch", "", "GEZDGNBVGY3TQOJB", false);
        Entry again = entry("Neu", "Export", "arbeit", one.key, false);
        List<Entry> all = Arrays.asList(one, two, three);
        Codes codes = new Codes();
        check(codes.select(all).equals(Arrays.asList(two, one, three)));
        List<Entry> moved = Codes.move(all, codes.select(all), 0, 2);
        Codes manual = new Codes();
        manual.sort = Codes.MANUAL;
        check(manual.select(moved).get(2).id.equals(two.id));
        check(manual.select(moved).get(0).id.equals(one.id));
        check(moved.get(1).named("Edited", "", false).rank == 2);
        check(Entry.read(moved.get(1).write()).rank == 2);
        check(!Codes.sameContent(all, moved));
        manual.query = "Buch";
        check(manual.select(moved).size() == 1);
        manual.clearFilters();
        List<Entry> filtered = Codes.move(moved, Arrays.asList(moved.get(0), moved.get(1)), 1, 0);
        check(manual.select(filtered).get(1).id.equals(three.id));
        check(manual.select(filtered).get(0).id.equals(two.id));
        manual.sort = Codes.NEWEST;
        check(manual.select(filtered).get(0).id.equals(three.id));
        for (int i = 0; i < all.size(); i++) check(filtered.get(i).key.equals(all.get(i).key));
        check(Codes.favorites(all) == 1);
        check(Codes.groups(Arrays.asList(one, two, three, again)).equals(Arrays.asList("Arbeit", "Privat")));
        List<Entry> groups = Arrays.asList(one, two, three, again);
        check(Codes.members(groups, "ARBEIT") == 2);
        List<Entry> renamed = Codes.renameGroup(groups, "Arbeit", " Dienstlich ");
        check(Codes.members(renamed, "Dienstlich") == 2 && Codes.members(renamed, "Arbeit") == 0);
        check(Codes.members(groups, "Arbeit") == 2);
        List<Entry> ungrouped = Codes.renameGroup(renamed, "Dienstlich", "");
        check(Codes.groups(ungrouped).equals(Collections.singletonList("Privat")));
        check(ungrouped.size() == groups.size() && ungrouped.get(1) == two && ungrouped.get(2) == three);
        for (int i = 0; i < ungrouped.size(); i++) {
            Entry before = groups.get(i), after = ungrouped.get(i);
            check(before.id.equals(after.id) && before.favorite == after.favorite);
            check(before.code(123456).equals(after.code(123456)));
        }
        codes.query = " GROSS   büRO ";
        check(codes.select(all).equals(Collections.singletonList(two)));
        codes.query = "privat buro";
        check(codes.select(all).equals(Collections.singletonList(two)));
        codes.group = "Arbeit";
        check(codes.select(all).isEmpty());
        codes.clearFilters();
        codes.favoritesOnly = true;
        check(codes.select(all).equals(Collections.singletonList(two)));
        codes.clearFilters();
        codes.sort = Codes.NAME;
        check(codes.select(all).equals(Arrays.asList(three, two, one)));
        codes.sort = Codes.NEWEST;
        check(codes.select(all).equals(Arrays.asList(three, two, one)));
        codes.sort = Codes.GROUP;
        check(codes.select(all).equals(Arrays.asList(one, two, three)));
        codes.query = one.key;
        check(codes.select(all).isEmpty());
        check(all.equals(Arrays.asList(one, two, three)));
        check(Codes.additions(all, Arrays.asList(again, two)).isEmpty());
        check(Codes.additions(Collections.emptyList(), Arrays.asList(one, again, one)).size() == 1);
        check(Codes.sameContent(all, Arrays.asList(three, two, one)));
        check(!Codes.sameContent(all, Arrays.asList(three, two, again)));
        check(!Codes.sameContent(all, Arrays.asList(one, two, three.named("Anders", three.account, true))));
        check(one.named("Arbeit", "Neuer Name", true).group.equals("Arbeit"));
        JSONObject legacy = one.write();
        legacy.remove("group");
        check(Entry.read(legacy).group.isEmpty());
        check(Entry.read(two.write()).group.equals("Privat"));
        check(Codes.format("000123").equals("000\u2009123"));
        check(Codes.format("00012345").equals("0001\u20092345"));
        for (int period : new int[]{15, 30, 45, 60, 120}) {
            check(Codes.remaining(period, 0) == period);
            check(Codes.remaining(period, period - 1) == 1);
            check(Codes.remaining(period, period) == period);
            check(Codes.remaining(period, 12L * period + 1) == period - 1);
        }
        System.out.println("Search, groups, ordering, import collisions, compatibility and countdown passed.");
    }
}
