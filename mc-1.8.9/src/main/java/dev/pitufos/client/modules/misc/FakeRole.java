package dev.pitufos.client.modules.misc;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.Roles.Role;
import dev.pitufos.client.modules.visual.Disguise;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.TextSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.scoreboard.team.AbstractTeam;
import net.minecraft.scoreboard.team.Team;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.world.World;

/**
 * Shows a role of the server before your name. Like Name Protect it changes text while it is drawn: nothing is
 * sent, and switching it off brings the real text back. The hooks run it before Disguise and Name Protect, so they
 * still find your name and the role stands before the name they show.
 */
public final class FakeRole extends Module {
    public enum Place { CHAT, TAB, SCOREBOARD, NAMETAG, OTHER }

    private static final int PAUSE = 1000, MAX_LINES = 64, MAX_SCAN = 500;
    /** How long a new world is read without {@link #PAUSE}. */
    private static final int SETTLE = 3000;
    private static FakeRole self;

    /** Picked in the list above the settings. Empty until then: the highest role of the server. */
    private final TextSetting selected = add(new TextSetting("SelectedRole", Roles.LENGTH));
    /** How the server wrote that role: the next backend, or the next start, may show it nowhere. */
    private final TextSetting look = add(new TextSetting("RoleLook", Roles.MAX_LOOK));
    private final TextSetting custom = add(new TextSetting("CustomRole", Roles.LENGTH)).desc("Optional: your own text");
    private final BoolSetting chat = add(new BoolSetting("ApplyToChat", true).desc("The role before your name in the chat."));
    private final BoolSetting tab = add(new BoolSetting("ApplyToTab", true).desc("The role before your name in the tab list."));
    private final BoolSetting scoreboard = add(new BoolSetting("ApplyToScoreboard", true).desc("Your name and your rank on the sidebar."));
    private final BoolSetting nametag = add(new BoolSetting("ApplyToNametag", true).desc("The tag over your head, which you see in third person (F5)."));

    /** The roles of the server, and what the menu lists: the same, or with the chosen one that is not among them. */
    private List<Role> roles = Roles.DEFAULTS, listed = roles;
    private final Map<String, Role> heard = new LinkedHashMap<>();
    private final Map<java.util.UUID, String> tabRanks = new HashMap<>();
    private String selectedKey;
    private ClientPlayNetworkHandler server;
    /** The role the server gives you, null without one. */
    private String real;
    private Role role;
    private Pattern tags;
    private String state = "";
    private World world;
    private long scanned, until;
    /** Lines that are drawn again every frame, and what they turned into. */
    private final List<Map<String, String>> drawn = new ArrayList<>();

    public FakeRole() {
        super("FakeRole", "Shows the role you pick before your name. The server notices nothing. Friends who use this client see it too.", Category.MISC, "Privacy");
        selected.visibleWhen(() -> false); // the list is its control
        look.visibleWhen(() -> false);
        for (Place ignored : Place.values()) drawn.add(new HashMap<>());
        self = this;
    }

    // ---- roles of the server

    @Override public void onEnable() { scan(); }
    @Override public void onDisable() { redraw(); }

    @Override public void onTick() {
        if (!state.equals(state())) apply();
        refresh();
    }

    private String state() {
        return selected.get() + "|" + custom.get() + "|" + chat.on() + tab.on() + scoreboard.on() + nametag.on() + "|" + Disguise.alias();
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        if (mc.world != world) {
            world = mc.world;
            until = now + SETTLE;
        }
        if (now < until || now - scanned >= PAUSE) scan();
    }

    private void scan() {
        scanned = System.currentTimeMillis();
        var connection = joined();
        if (connection == null && scanned < until) return; // between two worlds
        String before = real;
        real = null;
        tabRanks.clear();
        List<Role> found = new ArrayList<>();
        if (connection != null && mc.world != null) look(connection, found);
        found.addAll(heard.values());
        List<Role> now = Roles.order(found);
        if (now.equals(roles) && Objects.equals(real, before) && tags != null) return;
        roles = now;
        apply();
    }

    /** The connection; roles heard on another server are forgotten. */
    private ClientPlayNetworkHandler joined() {
        var now = mc.getNetworkHandler();
        if (now != server) {
            server = now;
            heard.clear();
        }
        return now;
    }

    private void look(ClientPlayNetworkHandler connection, List<Role> found) {
        String me = mc.getSession().getUsername();
        Set<String> online = new HashSet<>();
        for (var info : connection.getOnlinePlayers()) {
            String name = info.getProfile().getName();
            if (online.size() >= MAX_SCAN && !name.equals(me)) continue;
            online.add(name);
            Text shown = info.getDisplayName();
            Role role = Roles.before(shown != null ? shown : new LiteralText(Team.getMemberDisplayName(info.getTeam(), name)), name);
            if (role == null) continue;
            tabRanks.put(info.getProfile().getId(), Roles.key(role.name()));
            found.add(role);
            if (name.equals(me)) real = role.name();
        }
        var board = mc.world.getScoreboard();
        int left = MAX_SCAN;
        for (Team team : board.getTeams()) {
            if (left-- == 0) break;
            boolean players = team.getMembers().stream().limit(MAX_SCAN).anyMatch(online::contains);
            if (!players && !team.getMembers().isEmpty()) continue; // a line of the sidebar
            // the name of a team with a prefix is only an id
            Role role = Roles.before(new LiteralText(Formatting.strip(team.getPrefix()).isBlank() ? team.getDisplayName() : team.getPrefix()), "");
            if (role != null) found.add(role);
        }
        var sidebar = board.getDisplayObjective(1);
        if (sidebar == null) return;
        for (var line : board.getScores(sidebar).stream().limit(MAX_SCAN).toList()) {
            Role role = Roles.labelled(new LiteralText(Team.getMemberDisplayName(board.getTeamOfMember(line.getOwner()), line.getOwner())));
            if (role == null) continue;
            found.add(role);
            if (real == null) real = role.name();
        }
    }

    /** Every new chat line, also while the module is off: the menu lists the roles before it is switched on. */
    public static void heard(Text message) {
        var connection = self == null ? null : self.joined();
        if (connection == null) return;
        Role role = Roles.spoken(message, name -> connection.getOnlinePlayer(name) != null);
        if (role == null || self.heard.putIfAbsent(Roles.key(role.name()), role) != null) return;
        if (self.heard.size() > Roles.MAX) self.heard.remove(self.heard.keySet().iterator().next());
    }

    // ---- the chosen one

    private void apply() {
        state = state();
        String name = Roles.typed(custom.get());
        if (name.isEmpty()) name = Roles.typed(selected.get());
        if (name.isEmpty()) name = roles.getFirst().name();
        String key = selectedKey = Roles.key(name);
        int at = 0;
        while (at < roles.size() && !Roles.key(roles.get(at).name()).equals(key)) at++;
        boolean known = at < roles.size();
        if (known && roles != Roles.DEFAULTS) {
            role = roles.get(at);
            look.set(Roles.save(role));
        } else {
            Role kept = Roles.load(look.get());
            role = kept != null && Roles.key(kept.name()).equals(key) ? kept : known ? roles.get(at) : new Role(name);
        }
        listed = new ArrayList<>(roles);
        if (known) listed.set(at, role); else listed.add(0, role);
        tags = Roles.tags(listed);
        updateMatches();
        redraw();
    }

    /** Chat lays its text out once. */
    private void redraw() {
        drawn.forEach(Map::clear);
        if (mc.world != null) mc.gui.getChat().reset();
    }

    /** Move just the local row in the already sorted display list. */
    public static List<PlayerInfo> groupTab(List<PlayerInfo> players) {
        if (!on(Place.TAB) || self.server == null) return players;
        var me = self.server.getOnlinePlayer(mc.getSession().getUsername());
        if (me == null) return players;
        int at = players.indexOf(me);
        if (at < 0) return players;
        int last = -1;
        for (int i = 0; i < players.size(); i++)
            if (i != at && self.selectedKey.equals(self.tabRanks.get(players.get(i).getProfile().getId()))) last = i;
        if (last < 0 || at == last + 1 || at + 1 == last) return players;
        List<PlayerInfo> ordered = new ArrayList<>(players);
        ordered.remove(at);
        ordered.add(last < at ? last + 1 : last, me);
        return ordered;
    }

    // ---- the roles of friends

    /** By the name of the player. */
    private static Map<String, SharedRole> shared = Map.of();
    private static final Map<String, Role> others = new HashMap<>();
    private static Pattern usual;

    /** What friends see before your name, null for nothing. */
    public static SharedRole shared() {
        if (!self.isEnabled() || self.role == null) return null;
        String name = Roles.typed(self.role.name().replaceAll("\\p{Cf}", ""));
        return name.isEmpty() ? null : new SharedRole(name, rgb(self.role) & 0xFFFFFF);
    }

    public static void others(Map<String, SharedRole> now) {
        if (now.equals(shared)) return;
        shared = now;
        others.clear();
        now.forEach((player, role) -> { if (!Roles.typed(role.name()).isEmpty()) others.put(player, new Role(Roles.typed(role.name()), near(role.color()), List.of(), false)); });
        self.redraw();
    }

    /** The colour code closest to a colour. */
    private static Formatting near(int rgb) {
        Formatting best = Formatting.WHITE;
        int least = Integer.MAX_VALUE;
        for (Formatting f : Formatting.values()) if (f.isColor()) {
            int c = mc.textRenderer.getColor(f.toString().charAt(1)), r = (c >> 16 & 255) - (rgb >> 16 & 255), g = (c >> 8 & 255) - (rgb >> 8 & 255), b = (c & 255) - (rgb & 255);
            if (r * r + g * g + b * b < least) {
                least = r * r + g * g + b * b;
                best = f;
            }
        }
        return best;
    }

    /** A line about another player. */
    public static String of(String player, Place place, String text) { return others.containsKey(player) ? show(place, text, false) : text; }

    // ---- hooks

    private static boolean on(Place place) {
        return self != null && self.isEnabled() && self.role != null && switch (place) {
            case CHAT -> self.chat.on();
            case TAB -> self.tab.on();
            case SCOREBOARD -> self.scoreboard.on();
            case NAMETAG -> self.nametag.on();
            case OTHER -> true;
        };
    }

    /** Your row of the tab list. Behind some proxies a backend gives you another id there. */
    public static boolean me(PlayerInfo info) {
        return mc.player != null && info.getProfile().getId().equals(mc.player.getUuid()) || info.getProfile().getName().equals(mc.getSession().getUsername());
    }

    /** A chat line. Laid out once. */
    public static Text show(Text text) { return on(Place.CHAT) || !others.isEmpty() ? self.write(Place.CHAT, text, false) : text; }

    /** A line that may have your name in it. */
    public static String show(Place place, String text) { return show(place, text, false); }

    /** A line that is about you, even when a server with nicknames leaves your name out. */
    public static String own(Place place, String text) { return show(place, text, true); }

    private static String show(Place place, String text, boolean own) {
        if (text == null || text.isEmpty() || self == null || !on(place) && others.isEmpty()) return text;
        var done = self.drawn.get(place.ordinal());
        String out = done.get(text);
        if (out != null) return out;
        if (done.size() >= MAX_LINES) done.clear();
        Text line = new LiteralText(text), written = self.write(place, line, own);
        out = written == line ? text : written.getFormattedString();
        done.put(text, out);
        return out;
    }

    private Text write(Place place, Text text, boolean own) {
        Text out = on(place) ? mine(place, text, own) : text;
        if (others.isEmpty()) return out;
        if (tags == null && usual == null) usual = Roles.tags(Roles.DEFAULTS);
        for (var other : others.entrySet()) out = Roles.write(out, other.getKey(), other.getValue(), tags == null ? usual : tags);
        return out;
    }

    private Text mine(Place place, Text text, boolean own) {
        if (place == Place.SCOREBOARD) {
            Text line = Roles.line(text, real, role);
            if (line != text) return line;
        }
        // Disguise writes its name into the message itself, before the chat lays it out
        String alias = place == Place.CHAT ? Disguise.alias() : "";
        Text out = alias.length() < 3 ? text : Roles.write(text, alias, role, tags);
        if (out == text) out = Roles.write(text, mc.getSession().getUsername(), role, tags);
        if (out == text && own) out = Roles.mine(text, real, role);
        return place == Place.NAMETAG ? Disguise.rename(out) : out; // the other places have their own hook for it
    }

    /** The game leaves your own tag out; in third person it shows with the role. */
    public static boolean ownTag() {
        if (!on(Place.NAMETAG) || mc.options.perspective == 0 || mc.getCamera() != mc.player || !Minecraft.isDisplayGui()
            || mc.player.isInvisible() || mc.player.rider != null || mc.player.vehicle != null
            || mc.screen instanceof InventoryMenuScreen) return false; // the figure in the inventory
        AbstractTeam team = mc.player.getScoreboardTeam();
        return team == null || team.getNameTagVisibility() != AbstractTeam.Visibility.NEVER; // the server draws a tag of its own
    }

    /** The text over an entity. Servers write their floating texts with armor stands. */
    public static String tag(Entity entity, String name) {
        if (entity == mc.player) return own(Place.NAMETAG, name);
        return entity instanceof ArmorStandEntity ? show(Place.NAMETAG, name) : entity instanceof PlayerEntity player ? of(player.getGameProfile().getName(), Place.NAMETAG, name) : name;
    }

    // ---- menu

    private static final int ROW = 21, TOP = 24;

    private String query = "";
    private List<Role> matches = List.of();
    private List<String> labels = List.of();
    private String selectedLabel;

    public void filterRoles(String search) {
        if (query.equals(search)) return;
        query = search;
        updateMatches();
    }

    private void updateMatches() {
        String key = Roles.key(query);
        matches = key.isEmpty() ? listed : listed.stream().filter(r -> Roles.key(r.name()).contains(key)).toList();
        labels = matches.stream().map(r -> r.label().getFormattedString()).toList();
        selectedLabel = role == null ? null : role.label().getFormattedString();
    }

    @Override public int previewHeight() {
        refresh();
        if (!state.equals(state())) apply();
        return TOP + Math.max(matches.size() * ROW, 128) + 4;
    }

    @Override public void previewClick(int x, int y, int width) {
        int i = (y - TOP) / ROW;
        if (x >= width * 2 / 5 || y < TOP || i >= matches.size() || (y - TOP) % ROW >= ROW - 3) return;
        selected.set(matches.get(i).name());
        custom.set("");
        apply();
        setEnabled(true);
    }

    private static int rgb(Role role) { return 0xFF000000 | mc.textRenderer.getColor(role.color().toString().charAt(1)); }

    private void styled(Canvas c, String label, int x, int y, int width) {
        float scale = Math.min(0.9f, width / (float) Math.max(1, mc.textRenderer.getWidth(label)));
        c.pose().pushMatrix();
        c.pose().translate(x, y);
        c.pose().scale(scale, scale);
        c.text(mc.textRenderer, label, 0, 0, 0xFFFFFFFF);
        c.pose().popMatrix();
    }

    @Override public void drawPreview(Canvas g, int x, int y, int w, int mouseX, int mouseY) {
        if (role == null) return;
        int left = w * 2 / 5, right = x + left + 5, width = w - left - 5;
        for (int i = 0; i < matches.size(); i++) {
            Role one = matches.get(i);
            int top = y + TOP + i * ROW, rgb = rgb(one);
            boolean chosen = one == role, hot = mouseX >= 0 && mouseX < left && mouseY >= top - y && mouseY < top - y + ROW - 3;
            int back = chosen ? Colors.alpha(rgb, 0x48) : hot ? 0x35B9DAFF : 0x18B9DAFF;
            if (chosen) ClickGuiScreen.roundedSurface(g, x - 1, top - 1, left + 2, 20, 7, Colors.alpha(rgb, 65), Colors.alpha(rgb, 30));
            ClickGuiScreen.roundedSurface(g, x, top, left, 18, 6, back, back);
            styled(g, labels.get(i), x + 5, top + 5, left - 14);
            if (chosen) ClickGuiScreen.roundedSurface(g, x + left - 9, top + 6, 5, 5, 2, rgb, rgb);
        }
        String name = NameProtect.censor(Disguise.alias().isEmpty() ? mc.getSession().getUsername() : Disguise.alias());
        mock(g, right, y + TOP, width, "Chat", name, chat.on(), 0);
        mock(g, right, y + TOP + 32, width, "TabList", name, tab.on(), 1);
        mock(g, right, y + TOP + 64, width, "Scoreboard", name, scoreboard.on(), 2);
        mock(g, right, y + TOP + 96, width, "Nametag", name, nametag.on(), 3);
    }

    private void mock(Canvas g, int x, int y, int w, String title, String name, boolean show, int kind) {
        ClickGuiScreen.roundedSurface(g, x, y, w, 29, 6, 0x74202430, 0xA6101117);
        UiAtlas.text(g, title, x + 5, y + 4, 0xFFB9BABE, 0.73f);
        String line = (show ? selectedLabel + " " + role.color() : "") + name + "\u00A7r" + (kind == 0 ? ": ..." : "");
        int at = kind == 3 ? Math.max(5, (w - (int) (mc.textRenderer.getWidth(line) * 0.9f)) / 2) : 5;
        styled(g, line, x + at, y + 16, w - at - (kind == 1 ? 15 : 5));
        if (kind == 1) for (int i = 0; i < 3; i++) UiAtlas.fill(g, x + w - 11 + i * 3, y + 22 - 2 * i, x + w - 9 + i * 3, y + 24, 0xFF65E98A);
        if (kind == 2) UiAtlas.fill(g, x + w - 2, y + 5, x + w - 1, y + 24, rgb(role));
    }
}
