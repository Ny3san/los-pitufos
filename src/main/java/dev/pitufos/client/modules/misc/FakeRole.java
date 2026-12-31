package dev.pitufos.client.modules.misc;

import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.DrDonut.FakeStats;
import dev.pitufos.client.modules.misc.Roles.Role;
import dev.pitufos.client.modules.visual.Disguise;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.TextSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

/**
 * Shows a role of the server before your name. Like Name Protect it changes text while it is drawn: nothing is
 * sent, and switching it off brings the real text back. The hooks run it before Disguise and Name Protect, so they
 * still find your name and the role stands before the name they show.
 *
 * <p>Your name also stands in a team of its own, which only this client knows ({@link #join}). A proxy that moves you
 * to another backend throws the whole scoreboard away; the team is back with the first packet of the new one.
 */
public final class FakeRole extends Module {
    public enum Place { CHAT, TAB, SCOREBOARD, NAMETAG, OTHER }

    private static final int PAUSE = 1000, MAX_LINES = 64, MAX_SCAN = 500;
    /** The longest a proxy may take between two backends, and how long the new one is read without {@link #PAUSE}. */
    private static final int SWITCH = 30_000, SETTLE = 3000;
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
    private ClientPacketListener server;
    /** The role the server gives you, null without one. */
    private String real;
    private Role role;
    private Pattern tags;
    private String state = "";
    private boolean changed = true, reading;
    private long scanned, until;
    /** The team of this client with your name in it, and the one the server has you in. */
    private PlayerTeam local, given;
    private int version;
    /** Lines that are drawn again every frame, and what they turned into. */
    private final List<Map<Component, Component>> drawn = new ArrayList<>();

    public FakeRole() {
        super("FakeRole", "Shows the role you pick before your name. The server notices nothing. Friends who use this client see it too.", Category.MISC, "Privacy");
        selected.visibleWhen(() -> false); // the list is its control
        look.visibleWhen(() -> false);
        for (Place ignored : Place.values()) drawn.add(new HashMap<>());
        self = this;
    }

    // ---- roles of the server

    @Override public void onEnable() { scan(); }
    @Override public void onDisable() {
        leave();
        redraw();
    }

    @Override public void onTick() {
        if (!state.equals(state())) apply();
        if (changed) refresh();
        join();
    }

    private String state() {
        return selected.get() + "|" + custom.get() + "|" + chat.on() + tab.on() + scoreboard.on() + nametag.on() + "|" + Disguise.alias();
    }

    /** The game must find you in the team of the server when that one changes: it throws on a leave from another team. */
    @Override public boolean onPacket(Packet<?> packet) {
        if (packet instanceof ClientboundStartConfigurationPacket) {
            until = System.currentTimeMillis() + SWITCH;
            leave();
        } else if (moves(packet)) leave();
        return false;
    }

    /** Whether a team packet is about you. */
    private boolean moves(Packet<?> packet) {
        if (packet instanceof ClientboundBundlePacket bundle) {
            for (var one : bundle.subPackets()) if (moves(one)) return true;
            return false;
        }
        return packet instanceof ClientboundSetPlayerTeamPacket team
            && (team.getPlayers().contains(mc.getUser().getName()) || given != null && team.getName().equals(given.getName()));
    }

    @Override public void onPacketApplied(Packet<?> packet) {
        if (packet instanceof ClientboundLoginPacket || packet instanceof ClientboundRespawnPacket) {
            until = System.currentTimeMillis() + SETTLE;
            scan();
        } else if (local == null) join();
        if (packet instanceof ClientboundPlayerInfoUpdatePacket || packet instanceof ClientboundPlayerInfoRemovePacket || packet instanceof ClientboundSetPlayerTeamPacket
            || packet instanceof ClientboundSetScorePacket || packet instanceof ClientboundSetDisplayObjectivePacket) changed = true;
    }

    /** Some servers change their sidebar every tick. */
    private void refresh() {
        long now = System.currentTimeMillis();
        if (now < until || now - scanned >= PAUSE) scan();
    }

    private void scan() {
        scanned = System.currentTimeMillis();
        changed = false;
        var connection = joined();
        if (connection == null && scanned < until) return; // between two backends
        String before = real;
        real = null;
        tabRanks.clear();
        List<Role> found = new ArrayList<>();
        if (connection != null && mc.level != null) {
            leave();
            reading = true;
            try {
                look(connection, found);
            } finally {
                reading = false;
                join();
            }
        }
        found.addAll(heard.values());
        List<Role> now = Roles.order(found);
        if (now.equals(roles) && Objects.equals(real, before) && tags != null) return;
        roles = now;
        apply();
    }

    /** The connection; roles heard on another server are forgotten. */
    private ClientPacketListener joined() {
        var now = mc.getConnection();
        if (now != server) {
            server = now;
            heard.clear();
        }
        return now;
    }

    private void look(ClientPacketListener connection, List<Role> found) {
        String me = mc.getUser().getName();
        Set<String> online = new HashSet<>();
        for (var info : connection.getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (online.size() >= MAX_SCAN && !name.equals(me)) continue;
            online.add(name);
            Component shown = info.getTabListDisplayName();
            Role role = Roles.before(shown != null ? shown : PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(name)), name);
            if (role == null) continue;
            tabRanks.put(info.getProfile().id(), Roles.key(role.name()));
            found.add(role);
            if (name.equals(me)) real = role.name();
        }
        var board = mc.level.getScoreboard();
        int left = MAX_SCAN;
        for (PlayerTeam team : board.getPlayerTeams()) {
            if (left-- == 0) break;
            boolean players = team.getPlayers().stream().limit(MAX_SCAN).anyMatch(online::contains);
            if (!players && !team.getPlayers().isEmpty()) continue; // a line of the sidebar
            // the name of a team with a prefix is only an id
            Role role = Roles.before(team.getPlayerPrefix().getString().isBlank() ? team.getDisplayName() : team.getPlayerPrefix(), "");
            if (role != null) found.add(role);
        }
        var sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return;
        for (var line : board.listPlayerScores(sidebar).stream().limit(MAX_SCAN).toList()) {
            Role role = Roles.labelled(PlayerTeam.formatNameForTeam(board.getPlayersTeam(line.owner()), line.ownerName()));
            if (role == null) continue;
            found.add(role);
            if (real == null) real = role.name();
        }
    }

    /** Every new chat line, also while the module is off: the menu lists the roles before it is switched on. */
    public static void heard(Component message) {
        var connection = self == null ? null : self.joined();
        if (connection == null) return;
        Role role = Roles.spoken(message, name -> connection.getPlayerInfo(name) != null);
        if (role == null || self.heard.putIfAbsent(Roles.key(role.name()), role) != null) return;
        if (self.heard.size() > Roles.MAX) self.heard.remove(self.heard.keySet().iterator().next());
        self.changed = true;
    }

    // ---- the team of this client

    /**
     * Puts your name into it. The tab list and the sidebar both read it, so it needs both switched on; without it the
     * hooks still write the role. {@link #given} keeps what the server says, for collisions, allies and name tags.
     */
    private void join() {
        if (!on(Place.TAB) || !on(Place.SCOREBOARD) || mc.level == null) {
            leave();
            return;
        }
        var board = mc.level.getScoreboard();
        String me = mc.getUser().getName();
        if (local != null && board.getPlayersTeam(me) == local) return;
        leave();
        given = board.getPlayersTeam(me);
        // the tab list sorts by this name: right behind the team of the server
        local = board.addPlayerTeam((given == null ? "" : given.getName()) + " fake_role_" + me);
        local.setPlayerPrefix(Roles.prefix(given == null ? Component.empty() : given.getPlayerPrefix(), me, role, tags));
        if (given != null) local.setPlayerSuffix(given.getPlayerSuffix());
        local.setColor(Optional.of(Roles.near(role.color())));
        board.addPlayerToTeam(me, local);
    }

    private void leave() {
        if (local == null) return;
        var board = local.getScoreboard();
        board.removePlayerTeam(local);
        if (given != null && board.getPlayerTeam(given.getName()) == given) board.addPlayerToTeam(mc.getUser().getName(), given);
        local = given = null;
    }

    /** The team the server has an entity in: collisions and allies must not notice the one of this client. */
    public static PlayerTeam given(PlayerTeam team) { return team != null && self != null && team == self.local ? self.given : team; }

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
        leave();
        join();
        updateMatches();
        redraw();
    }

    /** Chat and text displays lay their text out once. */
    private void redraw() {
        version++;
        drawn.forEach(Map::clear);
        if (mc.level != null) mc.gui.hud.getChat().rescaleChat();
    }

    public static int version() { return self == null ? 0 : self.version; }

    /** Move just the local row in the already sorted display list. */
    public static List<PlayerInfo> groupTab(List<PlayerInfo> players) {
        if (!on(Place.TAB) || self.server == null) return players;
        var me = self.server.getPlayerInfo(mc.getUser().getName());
        if (me == null) return players;
        int at = players.indexOf(me);
        if (at < 0) return players;
        int last = -1;
        for (int i = 0; i < players.size(); i++)
            if (i != at && self.selectedKey.equals(self.tabRanks.get(players.get(i).getProfile().id()))) last = i;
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
        return name.isEmpty() ? null : new SharedRole(name, self.role.color() & 0xFFFFFF);
    }

    public static void others(Map<String, SharedRole> now) {
        if (now.equals(shared)) return;
        shared = now;
        others.clear();
        now.forEach((player, role) -> { if (!Roles.typed(role.name()).isEmpty()) others.put(player, new Role(Roles.typed(role.name()), role.color())); });
        self.redraw();
    }

    /** A line about another player. */
    public static Component of(String player, Place place, Component text) { return others.containsKey(player) ? show(place, text, false) : text; }

    // ---- hooks

    private static boolean on(Place place) {
        return self != null && self.isEnabled() && self.role != null && !self.reading && switch (place) {
            case CHAT -> self.chat.on();
            case TAB -> self.tab.on();
            case SCOREBOARD -> self.scoreboard.on();
            case NAMETAG -> self.nametag.on();
            case OTHER -> true;
        };
    }

    /** Your row of the tab list. Behind some proxies a backend gives you another id there. */
    public static boolean me(PlayerInfo info) {
        return FakeStats.isMe(info.getProfile().id()) || info.getProfile().name().equals(mc.getUser().getName());
    }

    /** A line that may have your name in it. */
    public static Component show(Place place, Component text) { return show(place, text, false); }

    /** A line that is about you, even when a server with nicknames leaves your name out. */
    public static Component own(Place place, Component text) { return show(place, text, true); }

    private static Component show(Place place, Component text, boolean own) {
        if (text == null || self == null || self.reading || !on(place) && others.isEmpty()) return text;
        if (place == Place.CHAT) return self.write(place, text, own); // laid out once
        var done = self.drawn.get(place.ordinal());
        Component out = done.get(text);
        if (out != null) return out;
        if (done.size() >= MAX_LINES) done.clear();
        out = self.write(place, text, own);
        done.put(text, out);
        return out;
    }

    private Component write(Place place, Component text, boolean own) {
        Component out = on(place) ? mine(place, text, own) : text;
        if (others.isEmpty()) return out;
        if (tags == null && usual == null) usual = Roles.tags(Roles.DEFAULTS);
        for (var other : others.entrySet()) out = Roles.write(out, other.getKey(), other.getValue(), tags == null ? usual : tags);
        return out;
    }

    private Component mine(Place place, Component text, boolean own) {
        if (place == Place.SCOREBOARD) {
            Component line = Roles.line(text, real, role);
            if (line != text) return line;
        }
        // Disguise writes its name into the message itself, before the chat lays it out
        String alias = place == Place.CHAT ? Disguise.alias() : "";
        Component out = alias.length() < 3 ? text : Roles.write(text, alias, role, tags);
        if (out == text) out = Roles.write(text, mc.getUser().getName(), role, tags);
        if (out == text && own) out = Roles.mine(text, real, role);
        return place == Place.NAMETAG ? Disguise.rename(out) : out; // the other places have their own hook for it
    }

    /** Your own tag. The game leaves it out, so in third person it is put there. */
    public static void nametag(LocalPlayer own, EntityRenderState state, float partialTick) {
        if (!on(Place.NAMETAG)) return;
        if (state.nameTag == null) {
            Team team = own.getTeam();
            if (mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() != own || mc.gui.hud.isHidden() || own.isInvisible() || own.isVehicle()
                || team != null && team.getNameTagVisibility() == Team.Visibility.NEVER // the server draws a tag of its own
                || mc.gui.screen() instanceof AbstractContainerScreen) return; // the figure in the inventory
            state.nameTag = own.getDisplayName();
            state.nameTagAttachment = own.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, own.getYRot(partialTick));
        }
        state.nameTag = own(Place.NAMETAG, state.nameTag);
    }

    // ---- menu

    private static final int ROW = 21, TOP = 24;

    private String query = "";
    private List<Role> matches = List.of();
    private List<Component> labels = List.of();
    private Component selectedLabel;

    public void filterRoles(String search) {
        if (query.equals(search)) return;
        query = search;
        updateMatches();
    }

    private void updateMatches() {
        String key = Roles.key(query);
        matches = key.isEmpty() ? listed : listed.stream().filter(r -> Roles.key(r.name()).contains(key)).toList();
        labels = matches.stream().map(Role::label).toList();
        selectedLabel = role == null ? null : role.label();
    }

    @Override public int previewHeight(HeaderSetting page) {
        if (changed || !isEnabled()) refresh();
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

    private void styled(GuiGraphicsExtractor c, Component label, int x, int y, int width) {
        var font = mc.font;
        float scale = Math.min(0.9f, width / (float) Math.max(1, font.width(label)));
        c.pose().pushMatrix();
        c.pose().translate(x, y);
        c.pose().scale(scale, scale);
        c.text(font, label, 0, 0, 0xFFFFFFFF, false);
        c.pose().popMatrix();
    }

    @Override public void drawPreview(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        if (role == null) return;
        int left = w * 2 / 5, right = x + left + 5, width = w - left - 5;
        for (int i = 0; i < matches.size(); i++) {
            Role one = matches.get(i);
            int top = y + TOP + i * ROW, rgb = 0xFF000000 | one.color();
            boolean chosen = one == role, hot = mouseX >= 0 && mouseX < left && mouseY >= top - y && mouseY < top - y + ROW - 3;
            int back = chosen ? Colors.alpha(rgb, 0x48) : hot ? 0x35B9DAFF : 0x18B9DAFF;
            if (chosen) ClickGuiScreen.roundedSurface(g, x - 1, top - 1, left + 2, 20, 7, Colors.alpha(rgb, 65), Colors.alpha(rgb, 30), 0);
            ClickGuiScreen.roundedSurface(g, x, top, left, 18, 6, back, back, 0);
            styled(g, labels.get(i), x + 5, top + 5, left - 14);
            if (chosen) ClickGuiScreen.roundedSurface(g, x + left - 9, top + 6, 5, 5, 2, rgb, rgb, 0);
        }
        String name = NameProtect.censor(Disguise.alias().isEmpty() ? mc.getUser().getName() : Disguise.alias());
        mock(g, right, y + TOP, width, "Chat", name, chat.on(), 0);
        mock(g, right, y + TOP + 32, width, "TabList", name, tab.on(), 1);
        mock(g, right, y + TOP + 64, width, "Scoreboard", name, scoreboard.on(), 2);
        mock(g, right, y + TOP + 96, width, "Nametag", name, nametag.on(), 3);
    }

    private void mock(GuiGraphicsExtractor g, int x, int y, int w, String title, String name, boolean show, int kind) {
        ClickGuiScreen.roundedSurface(g, x, y, w, 29, 6, 0x74202430, 0xA6101117, 0);
        UiAtlas.text(g, title, x + 5, y + 4, 0xFFB9BABE, 0.73f);
        var line = Component.empty();
        if (show) line.append(selectedLabel).append(" ");
        var nick = Component.literal(name);
        if (show) nick.withStyle(net.minecraft.network.chat.Style.EMPTY.withColor(role.color()));
        line.append(nick);
        if (kind == 0) line.append(": ...");
        int at = kind == 3 ? Math.max(5, (w - (int) (mc.font.width(line) * 0.9f)) / 2) : 5;
        styled(g, line, x + at, y + 16, w - at - (kind == 1 ? 15 : 5));
        if (kind == 1) for (int i = 0; i < 3; i++) g.fill( x + w - 11 + i * 3, y + 22 - 2 * i, x + w - 9 + i * 3, y + 24, 0xFF65E98A);
        if (kind == 2) g.fill( x + w - 2, y + 5, x + w - 1, y + 24, 0xFF000000 | role.color());
    }
}
