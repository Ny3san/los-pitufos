package dev.pitufos.client.modules.misc;

import dev.pitufos.client.modules.misc.Roles.Role;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;

/** FakeRole: what it reads from the text of a server and what it writes into it. */
public final class RoleCheck {
    private static final Role OWNER = new Role("Owner");

    public static void run() {
        for (String rank : List.of("dona", "administradora", "mods", "helper", "vip++", "membro", "guest", "sr. mod", "padrão"))
            equal(Roles.tierJava(rank), Roles.tier(rank));
        Role styled = Roles.before(Component.literal("§c§lAd§9min §fSteve"), "Steve");
        Component changed = Roles.write(Component.literal("[VIP] Steve"), "Steve", styled, Roles.tags(List.of(styled)));
        var parts = changed.toFlatList();
        equal(true, parts.stream().anyMatch(c -> c.getString().equals("Ad") && c.getStyle().isBold()));
        equal(true, parts.stream().anyMatch(c -> c.getString().equals("min") && c.getStyle().getColor().getValue() == 0x5555FF));
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap(); // the text codec reads the registries
        // the next backend: the look comes back from the settings, and the team of this client does not repeat the role
        Role kept = Roles.load(Roles.save(styled));
        equal(styled.label().toFlatList(), kept.label().toFlatList());
        equal(null, Roles.load("{\"text\":"));
        equal(null, Roles.load("[]"));
        for (Role one : List.of(styled, new Role("King"), new Role("MVP+"), Roles.before(Component.literal("[MIDIA] Steve"), "Steve"))) {
            var tags = Roles.tags(List.of(one));
            String label = one.brackets() ? "[" + one.name() + "] " : one.name() + " ";
            for (String old : List.of("", "[VIP] ", "\u00A7aVIP "))
                equal(label, Roles.prefix(Component.literal(old), "Steve", one, tags).getString());
            Component once = Roles.write(Component.literal("Steve"), "Steve", one, tags);
            equal(once.getString(), Roles.write(once, "Steve", one, tags).getString());
        }
        equal("[Clan] Admin ", Roles.prefix(Component.literal("[Clan] VIP "), "Steve", styled, Roles.tags(List.of(styled))).getString());
        Role bold = Roles.before(Component.literal("\u00A7c\u00A7l[\u00A76\u00A7lAd\u00A7c\u00A7omin\u00A7c\u00A7l] \u00A7fSteve"), "Steve");
        SharedRole sent = Roles.share(bold);
        equal("[1ffaa001ffaa002ff55552ff55552ff5555", sent.look());
        equal(sent, Roles.share(Roles.shared(sent)));
        equal("[Admin]", Roles.shared(sent).label().getString());
        for (String broken : new String[] {"", "1ffaa00", "x".repeat(35), "[", "1".repeat(700)}) equal(List.of(), Roles.shared(new SharedRole("Admin", 1, broken)).glyphs());
        equal("GOLD", Roles.near(0xFFB010).name());
        equal("[Owner, Admin, Moderador, Helper, VIP, Membro]", names());
        equal("[Dono, ADMIN, Sr. Mod, Helper, VIP+, Samurai, Membro, Default]",
            names("Default", "Membro", "VIP+", "Helper", "Samurai", "ADMIN", "Admin", "a-d-m-i-n", "Sr. Mod", "Dono", "\u1D05\u1D0F\u0274\u1D0F"));
        equal(Roles.MAX, Roles.order(IntStream.range(0, 500).mapToObj(i -> new Role("Rank " + i)).toList()).size());

        role("Admin", "\u00A7c\u00A7l[Admin] \u00A7fSteve");
        role("VIP+", "[Lobby] \u00A7a[VIP+] Steve [CLAN]");
        role("Samurai", "Samurai | Steve");
        role("\u1D00\u1D05\u1D0D\u026A\u0274", "\u1D00\u1D05\u1D0D\u026A\u0274 Steve");
        role(null, "Steve");
        role(null, "[12] Steve");
        role(null, "Lv 12 Steve");
        role(null, "\uE001 Steve");
        role(null, "NickOfMine");
        role(null, "x".repeat(300) + " Steve");
        equal(0xFF5555, Roles.before(Component.literal("\u00A7c[Admin] \u00A7fSteve"), "Steve").color());
        equal("VIP", Roles.labelled(Component.literal("\u00A77\u2022 Cargo: \u00A7aVIP \u00A77(30d)")).name());
        equal(null, Roles.labelled(Component.literal("Rank Points: 50")));
        spoken("Admin", "[Admin] Steve: hi");
        spoken("VIP", "<[VIP] Steve> hi");
        spoken("Samurai", "[Samurai] Steve [CLAN] \u00BB hi");
        spoken("Samurai", "\u00A7bSamurai \u00A7fSteve: hi");
        spoken(null, "\u00A7dFrom \u00A7fSteve: hi");
        spoken(null, "Welcome Steve: have fun");
        spoken(null, "[Shop] Steve bought a stone");
        spoken(null, "<Alex> [Admin] Steve: hi");

        writes("Owner Steve", "Steve");
        writes("<Owner Steve> hi Steve2", "<Steve> hi Steve2");
        writes("Owner Steve", "\u00A7a[VIP] \u00A7fSteve");
        writes("Owner | Steve: hi", "Membro | Steve: hi");
        writes("Owner [CLAN] Steve", "[Samurai] [CLAN] Steve");
        writes("Owner Steve", "\uE001 Steve");
        writes("Owner Steve", "Ste\u00A74ve");
        writes("Alex: hi Owner Steve", "Alex: hi Steve");
        writes("Alex left", "Alex left");
        Role bracketed = Roles.before(Component.literal("[MOD] Alex"), "Alex");
        equal("[MOD] Steve", Roles.write(Component.literal("VIP Steve"), "Steve", bracketed, Roles.tags(List.of())).getString());
        // The name takes the rank colour without changing the suffix.
        Component line = write("\u00A7aSteve\u00A7r won");
        equal("[Owner /ff5555, Steve/ff5555,  won/none]", line.toFlatList().stream().map(part -> part.getString() + "/" + (part.getStyle().getColor() == null ? "none"
            : Integer.toHexString(part.getStyle().getColor().getValue()))).toList().toString());
        // once written it stays the same
        equal("Owner Steve", Roles.write(write("[VIP] Steve"), "Steve", OWNER, Roles.tags(List.of(OWNER))).getString());
        equal("Steve Steve", Roles.write(Component.literal("[VIP] Steve"), "Steve", new Role("Steve"), Roles.tags(List.of())).getString());

        equal("Rank: Owner (30d)", Roles.line(Component.literal("Rank: \u00A7aVIP (30d)"), "VIP", OWNER).getString());
        equal("\u2694 Owner", Roles.line(Component.literal("\u2694 VIP"), "VIP", OWNER).getString());
        equal("Coins: 5", Roles.line(Component.literal("Coins: 5"), "VIP", OWNER).getString());
        equal("Owner Nick", Roles.mine(Component.literal("[Samurai] Nick"), "Samurai", OWNER).getString());
        equal("Owner Nick", Roles.mine(Component.literal("Nick"), null, OWNER).getString());
        equal("King", Roles.typed(" \u00A7cKing\n"));
        equal(Roles.LENGTH, Roles.typed("y".repeat(99)).length());
    }

    private static Component write(String text) { return Roles.write(Component.literal(text), "Steve", OWNER, Roles.tags(List.of(new Role("Samurai"), new Role("VIP")))); }
    private static void writes(String expected, String text) { equal(expected, write(text).getString()); }
    private static void role(String expected, String text) { name(expected, Roles.before(Component.literal(text), "Steve")); }
    private static void spoken(String expected, String text) { name(expected, Roles.spoken(Component.literal(text), name -> name.equals("Steve") || name.equals("Alex"))); }
    private static void name(String expected, Role role) { equal(expected, role == null ? null : role.name()); }
    private static String names(String... found) { return Roles.order(Stream.of(found).map(Role::new).toList()).stream().map(Role::name).toList().toString(); }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("expected " + expected + " but got " + actual);
    }
}
