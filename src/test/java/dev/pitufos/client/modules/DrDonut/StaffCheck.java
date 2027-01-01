package dev.pitufos.client.modules.DrDonut;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Staff Alert finds staff ranks by itself and whole tags in any case and colour, never in the name of the player. */
public final class StaffCheck {
    private static final String TAGS = "Owner, Dono, Admin, Mod+, Mod+ Trial, Helper, Ajudante";

    public static void run() {
        state(StaffAlert.State.VANISHED, false, true, 0, false); // a body without a name in the tab list
        state(StaffAlert.State.VANISHED, true, true, 0, false);
        state(StaffAlert.State.VANISHED, false, false, 200, true); // was here a moment ago
        state(StaffAlert.State.ONLINE, false, false, 201, true); // in another world
        state(StaffAlert.State.ONLINE, false, false, Integer.MAX_VALUE, true);
        state(StaffAlert.State.ONLINE, true, false, Integer.MAX_VALUE, false);
        state(null, false, false, 10, false); // left
        check("ADMIN", "[ADMIN] Steve");
        check("admin", "\u00A79admin \u00A7fSteve");
        check("Helper", "\u00A75H\u00A7de\u00A75lper | Steve");
        check("Mod+ Trial", "[Mod+ Trial] Steve");
        check("MOD+", "MOD+ Steve");
        check(null, "Steve [DONO]"); // a clan
        check("Helper", "[Helper] Steve [DONO]");
        check("ajudante", "\u1D00\u1D0A\u1D1C\u1D05\u1D00\u0274\u1D1B\u1D07 Steve");
        check("Owner", "[Owner]Steve");
        check(null, "[VIP] Steve");
        check(null, "[Mod] Steve");
        check(null, "Abandono Steve");
        check(null, "Administrador Steve");
        equal(null, "[VIP] Admin", "Admin", TAGS);
        equal("Admin", "[Admin] Admin", "Admin", TAGS);
        equal(null, "[Admin] Steve", "Steve", " , ");

        // Without the list of tags. The first ones are lines of the tab list of BawMC.
        role("MOD", "\u00A75\u00A7lMOD \u00A7r\u00A75.Steve", ".Steve");
        role("HELPER", "\u00A73\u00A7lHELPER \u00A7r\u00A73Steve \u00A7b[ESS]\u00A77", "Steve");
        role(null, "\u00A7b\u00A7lMIDIA \u00A7r\u00A7bSteve \u00A77[MOD]\u00A77", "Steve");
        role(null, "\u00A7f\u00A7l2026 \u00A7r\u00A7fSteve", "Steve");
        role(null, "\u00A77Steve", "Steve");
        role(null, "Admin", "Admin");
        role(null, "[VIP] Mod_Steve", "Mod_Steve");
        role("Sr Mod", "[Sr.Mod] Steve", "Steve");
        role("Moderador", "Moderador | Steve", "Steve");
        role("Estagiario", "[Estagi\u00E1rio] Steve", "Steve");
        role("mod", "\u1D0D\u1D0F\u1D05 Steve", "Steve");
        role("MOD", "\uD835\uDDE0\uD835\uDDE2\uD835\uDDD7 Steve", "Steve"); // bold letters of Unicode
        role("MOD", "MOD Nickname [CLAN]", "Steve");
        role(null, "Modelo Steve", "Steve");
        role(null, "Supporter Steve", "Steve");
        role(null, "\uE001 Steve", "Steve");

        above("boss icon", "boss CHEFE 90, icon ? 80, a MOD 70, b HELPER 60, c MIDIA 50, d VIP 40, e  1");
        above("", "c MIDIA 90, x CHEFE 80, b HELPER 60, e  1"); // guests on top: the place says nothing
        above("", "e  90, x CHEFE 80, b HELPER 60");
        above("", "x CHEFE 80, d VIP 40, e  1"); // no staff rank known
        above("", "p A 9, q A 9, r A 9, s A 9, b HELPER 1");
    }

    private static void role(String expected, String text, String name) {
        String rank = StaffAlert.rank(text, name);
        if (!Objects.equals(expected, StaffAlert.isRole(rank) ? rank : null)) throw new AssertionError(text + ": expected " + expected + ", rank " + rank);
    }

    /** Rows as "name rank order". */
    private static void above(String expected, String rows) {
        List<StaffAlert.Row> tab = Arrays.stream(rows.split(", ")).map(row -> row.split(" "))
            .map(row -> new StaffAlert.Row(row[0], row[1], Integer.parseInt(row[2]), "")).toList();
        StaffAlert.Row floor = tab.stream().filter(row -> StaffAlert.isRole(row.rank())).max(Comparator.naturalOrder()).orElse(null);
        String found = StaffAlert.above(floor, tab).stream().filter(row -> !StaffAlert.isRole(row.rank())).map(StaffAlert.Row::name).collect(Collectors.joining(" "));
        if (!found.equals(expected)) throw new AssertionError(rows + ": expected " + expected + " but got " + found);
    }

    private static void state(StaffAlert.State expected, boolean known, boolean body, int bodyGone, boolean suggested) {
        StaffAlert.State actual = StaffAlert.unlisted(known, body, bodyGone, suggested);
        if (actual != expected) throw new AssertionError("known " + known + ", body " + body + ", gone " + bodyGone + ", suggested " + suggested + ": expected " + expected + " but got " + actual);
    }

    private static void check(String expected, String text) { equal(expected, text, "Steve", TAGS); }

    private static void equal(String expected, String text, String name, String tags) {
        String actual = StaffAlert.tag(StaffAlert.words(tags), text, name);
        if (!Objects.equals(expected, actual)) throw new AssertionError(text + ": expected " + expected + " but got " + actual);
    }
}
