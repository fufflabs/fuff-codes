package id.fuff.authenticator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Local suggestions based solely on display metadata. */
final class CodeOrganization {
    private static final String[][] SERVICES = {
        {"Entwicklung", "GitHub", "GitLab", "Bitbucket", "Docker Hub", "npm", "Stack Overflow"},
        {"E-Mail", "Gmail", "Google Mail", "Proton Mail", "Outlook", "Yahoo Mail", "Fastmail", "Tuta", "Tutanota"},
        {"Gaming", "Steam", "Epic Games", "Battle.net", "Roblox", "PlayStation", "Xbox", "Nintendo"},
        {"Social Media", "Instagram", "Facebook", "Mastodon", "Bluesky", "Reddit", "TikTok", "Discord", "LinkedIn"},
        {"Arbeit", "Slack", "Microsoft Teams", "Zoom", "Asana", "Jira", "Confluence"},
        {"Cloud", "Dropbox", "Google Drive", "OneDrive", "Nextcloud", "iCloud"}
    };

    static final class Suggestion {
        final String service;
        final String group;

        Suggestion(String service, String group) {
            this.service = service;
            this.group = group;
        }
    }

    private CodeOrganization() {}

    static List<Suggestion> suggest(List<Entry> entries) {
        Map<String, String> groupLabels = new HashMap<>();
        Map<String, String> accountGroups = new HashMap<>();
        for (Entry entry : entries) {
            if (entry.group.isEmpty()) continue;
            groupLabels.putIfAbsent(Codes.normalize(entry.group), entry.group);
            if (entry.account.isEmpty()) continue;
            String account = Codes.normalize(entry.account);
            accountGroups.merge(account, entry.group,
                    (a, b) -> a.equalsIgnoreCase(b) ? a : "");
        }
        List<Suggestion> result = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            String name = displayName(entry.service);
            String group = entry.group;
            if (group.isEmpty()) {
                group = accountGroups.getOrDefault(Codes.normalize(entry.account), "");
                if (group.isEmpty()) group = category(name);
                group = groupLabels.getOrDefault(Codes.normalize(group), group);
            }
            result.add(new Suggestion(name, group));
        }
        return result;
    }

    private static String displayName(String service) {
        String clean = service.replaceAll("\\s+", " ");
        if ("fuff id".equals(Codes.normalize(clean))) return "Fuff ID";
        for (String[] category : SERVICES) {
            for (int i = 1; i < category.length; i++) {
                if (category[i].equalsIgnoreCase(clean)) return category[i];
            }
        }
        return clean;
    }

    private static String category(String service) {
        for (String[] category : SERVICES) {
            for (int i = 1; i < category.length; i++) {
                if (category[i].equals(service)) return category[0];
            }
        }
        return "";
    }

    static List<Entry> apply(List<Entry> entries, List<Suggestion> suggestions, boolean names, boolean groups) {
        List<Entry> result = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            Entry current = entries.get(i);
            Suggestion suggestion = suggestions.get(i);
            String name = names ? suggestion.service : current.service;
            String group = groups ? suggestion.group : current.group;
            result.add(name.equals(current.service) && group.equals(current.group) ? current
                    : new Entry(current.id, name, current.account, current.key, current.algorithm,
                            current.digits, current.period, current.favorite, group, current.rank));
        }
        return result;
    }
}
