package id.fuff.authenticator;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class CodeOrganizationTest {
    private static Entry entry(String service, String account, String group) {
        return new Entry(UUID.randomUUID().toString(), service, account,
                "GEZDGNBVGY3TQOJQ", "SHA256", 8, 60, true, group);
    }

    public static void main(String[] args) {
        List<Entry> original = Arrays.asList(
                entry("github", "alice@work.test", ""),
                entry("Interner Dienst", "Alice@Work.test", "Projekte"),
                entry("proton   mail", "", ""),
                entry("Anderer Dienst", "", ""),
                entry("GitLab", "alice@work.test", "Privat"));
        List<CodeOrganization.Suggestion> changes = CodeOrganization.suggest(original);
        require(changes.get(0).service.equals("GitHub"));
        require(changes.get(0).group.equals("Entwicklung")); // Conflicting account groups.
        require(changes.get(1).group.equals("Projekte"));
        require(changes.get(2).service.equals("Proton Mail"));
        require(changes.get(2).group.equals("E-Mail"));
        require(changes.get(3).group.isEmpty());
        require(changes.get(4).group.equals("Privat"));
        List<Entry> sameAccount = original.subList(0, 2);
        require(CodeOrganization.suggest(sameAccount).get(0).group.equals("Projekte"));
        require(CodeOrganization.apply(original, changes, false, false).equals(original));
        require(CodeOrganization.apply(original, changes, false, true).get(0).service.equals("github"));
        require(CodeOrganization.apply(original, changes, true, false).get(0).group.isEmpty());
        List<Entry> applied = CodeOrganization.apply(original, changes, true, true);
        for (int i = 0; i < applied.size(); i++) {
            Entry before = original.get(i);
            Entry after = applied.get(i);
            require(before.id.equals(after.id));
            require(before.account.equals(after.account));
            require(before.key.equals(after.key));
            require(before.favorite == after.favorite);
            require(before.code(123456L).equals(after.code(123456L)));
        }
        Codes ordering = new Codes();
        ordering.sort = Codes.NAME;
        require(ordering.select(applied).get(0).service.equals("Anderer Dienst"));
        ordering.sort = Codes.GROUP;
        require(ordering.select(applied).get(applied.size() - 1).group.isEmpty());
        System.out.println("Organization suggestions, independent options, ordering and code preservation passed.");
    }

    private static void require(boolean pass) {
        if (!pass) throw new AssertionError();
    }
}
