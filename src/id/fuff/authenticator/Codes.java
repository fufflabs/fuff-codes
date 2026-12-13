package id.fuff.authenticator;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/** Queries are local to the unlocked vault. No search terms or category names in preferences. */
final class Codes {
    static final int FAVORITES = 0, NAME = 1, NEWEST = 2, GROUP = 3, MANUAL = 4;

    String query = "";
    String group = "";
    boolean favoritesOnly;
    int sort;

    void clearFilters() {
        favoritesOnly = false;
        group = "";
        query = "";
    }

    boolean filtered() {
        return !group.isEmpty() || favoritesOnly;
    }

    static String normalize(String text) {
        return Normalizer.normalize(text.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace("ß", "ss");
    }

    static List<String> groups(List<Entry> source) {
        TreeMap<String, String> labels = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Entry e : source) if (!e.group.isEmpty()) labels.putIfAbsent(e.group, e.group);
        return new ArrayList<>(labels.values());
    }

    static int favorites(List<Entry> source) {
        int count = 0;
        for (Entry e : source) if (e.favorite) count++;
        return count;
    }

    static int members(List<Entry> entries, String group) {
        int count = 0;
        for (Entry entry : entries) if (entry.group.equalsIgnoreCase(group)) count++;
        return count;
    }

    /** A group is metadata. Removing it never removes an authenticator or changes a key. */
    static List<Entry> renameGroup(List<Entry> entries, String group, String to) {
        String label = to.trim();
        if (group.trim().isEmpty() || label.length() > 40) throw new IllegalArgumentException();
        List<Entry> updated = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            updated.add(entry.group.equalsIgnoreCase(group)
                    ? new Entry(entry.id, entry.service, entry.account, entry.key, entry.algorithm,
                            entry.digits, entry.period, entry.favorite, label, entry.rank)
                    : entry);
        }
        return updated;
    }

    List<Entry> select(List<Entry> source) {
        List<Entry> result = new ArrayList<>();
        String[] words = query.isEmpty() ? null : normalize(query).split("\\s+");
        for (Entry entry : source) {
            if (favoritesOnly && !entry.favorite) continue;
            if (!group.isEmpty() && !group.equalsIgnoreCase(entry.group)) continue;
            if (words != null) {
                String label = normalize(entry.service + " " + entry.account + " " + entry.group);
                boolean matched = true;
                for (String word : words) if (!label.contains(word)) { matched = false; break; }
                if (!matched) continue;
            }
            result.add(entry);
        }
        if (result.size() < 2) return result;
        if (sort == MANUAL) {
            result.sort(Comparator.comparingInt(e -> e.rank));
            return result;
        }
        if (sort == NEWEST) {
            java.util.Collections.reverse(result);
            return result;
        }
        if (sort != NAME && sort != GROUP) {
            result.sort((a, b) -> Boolean.compare(b.favorite, a.favorite));
            return result;
        }
        Collator de = Collator.getInstance(Locale.GERMAN);
        de.setStrength(Collator.SECONDARY);
        Comparator<Entry> name = (a, b) -> {
            int diff = de.compare(a.service, b.service);
            return diff != 0 ? diff : de.compare(a.account, b.account);
        };
        if (sort == NAME) result.sort(name);
        else result.sort((a, b) -> {
            int diff = Boolean.compare(a.group.isEmpty(), b.group.isEmpty());
            if (diff == 0) diff = de.compare(a.group, b.group);
            return diff != 0 ? diff : name.compare(a, b);
        });
        return result;
    }

    // Keep insertion order intact. Filtered-out entries retain their slots.
    static List<Entry> move(List<Entry> all, List<Entry> visible, int from, int to) {
        if (from == to) return all;
        List<Entry> ordered = new ArrayList<>(visible);
        ordered.add(to, ordered.remove(from));
        Set<Entry> slots = new HashSet<>(visible);
        List<Entry> base = new ArrayList<>(all);
        base.sort(Comparator.comparingInt(e -> e.rank));
        java.util.Map<Entry, Integer> ranks = new java.util.HashMap<>();
        int next = 0;
        for (int i = 0; i < base.size(); i++) {
            Entry old = base.get(i);
            ranks.put(slots.contains(old) ? ordered.get(next++) : old, i);
        }
        List<Entry> updated = new ArrayList<>();
        for (Entry e : all) {
            int rank = ranks.get(e);
            updated.add(rank == e.rank ? e : new Entry(e.id, e.service, e.account, e.key,
                    e.algorithm, e.digits, e.period, e.favorite, e.group, rank));
        }
        return updated;
    }

    static String format(String code) {
        int middle = code.length() / 2;
        return code.substring(0, middle) + "\u2009" + code.substring(middle);
    }

    static int remaining(int period, long seconds) {
        return period - (int) Math.floorMod(seconds, (long) period);
    }

    /** Keep existing descriptions and never overwrite a local secret on import. */
    static List<Entry> additions(List<Entry> local, List<Entry> incoming) {
        Set<String> ids = new HashSet<>();
        Set<String> credentials = new HashSet<>();
        List<Entry> changes = new ArrayList<>();
        for (Entry entry : local) {
            ids.add(entry.id);
            credentials.add(identity(entry));
        }
        for (Entry entry : incoming) {
            String key = identity(entry);
            if (ids.contains(entry.id) || credentials.contains(key)) continue;
            ids.add(entry.id);
            credentials.add(key);
            changes.add(entry);
        }
        return changes;
    }

    private static String identity(Entry e) {
        return e.key + "/" + e.algorithm + "/" + e.digits + "/" + e.period;
    }

    static boolean sameContent(List<Entry> local, List<Entry> backup) {
        if (local.size() != backup.size()) return false;
        java.util.Map<String, Entry> byId = new java.util.HashMap<>();
        for (Entry e : local) byId.put(e.id, e);
        for (Entry e : backup) {
            Entry old = byId.remove(e.id);
            if (old == null || !e.service.equals(old.service) || !e.account.equals(old.account)
                    || !e.group.equals(old.group) || e.rank != old.rank || e.favorite != old.favorite
                    || !identity(e).equals(identity(old))) return false;
        }
        return byId.isEmpty();
    }
}
