package dev.pitufos.client.modules.misc;

import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.DrDonut.DonutText;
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
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

/**
 * Shows a role of the server before your name. Like Name Protect it only changes text while it is drawn: nothing is
 * sent, and switching it off brings the real text back. The hooks run it before Disguise and Name Protect, so they
 * still find your name and the role stands before the name they show.
 */
public final class FakeRole extends Module {
    public enum Place { CHAT, TAB, SCOREBOARD, NAMETAG, OTHER }

    private static final int PAUSE = 1000, MAX_LINES = 64, MAX_SCAN = 500;
    private static FakeRole self;

    /** Picked in the list above the settings. Empty until then: the highest role of the server. */
    private final TextSetting selected = add(new TextSetting("SelectedRole", Roles.LENGTH));
    private final TextSetting custom = add(new TextSetting("CustomRole", Roles.LENGTH)).desc("Optional: your own text");
    private final BoolSetting chat = add(new BoolSetting("ApplyToChat", true).desc("The role before your name in the chat."));
    private final BoolSetting tab = add(new BoolSetting("ApplyToTab", true).desc("The role before your name in the tab list."));
    private final BoolSetting scoreboard = add(new BoolSetting("ApplyToScoreboard", true).desc("Your name and your rank on the sidebar."));
    private final BoolSetting nametag = add(new BoolSetting("ApplyToNametag", true).desc("The tag over your head, which you see in third person (F5)."));

    /** The roles of the server, and what the menu lists: the same, or with the chosen one that is not among them. */
    private List<Role> roles = Roles.DEFAULTS, listed = roles;
    private final Map<String, Role> heard = new LinkedHashMap<>();
    private ClientPacketListener server;
    /** The role the server gives you, null without one. */
    private String real;
    private Role role;
    private Pattern tags;
    private String state = "";
    private boolean changed = true;
    private long scanned;
    private int version;
    /** Lines that are drawn again every frame, and what they turned into. */
    private final List<Map<Component, Component>> drawn = new ArrayList<>();

    public FakeRole() {
        super("FakeRole", "Shows the role you pick before your name. Only on your screen: the server and the others notice nothing.", Category.MISC, "Privacy");
        selected.visibleWhen(() -> false); // the list is its control
        for (Place ignored : Place.values()) drawn.add(new HashMap<>());
        self = this;
    }

    // ---- roles of the server

    @Override public void onEnable() { scan(); }
    @Override public void onDisable() { redraw(); }

    @Override public void onTick() {
        if (!state.equals(state())) apply();
        if (changed) refresh();
    }

    private String state() {
        return selected.get() + "|" + custom.get() + "|" + chat.on() + tab.on() + scoreboard.on() + nametag.on() + "|" + Disguise.alias();
    }

    @Override public void onPacketApplied(Packet<?> packet) {
        if (packet instanceof ClientboundPlayerInfoUpdatePacket || packet instanceof ClientboundPlayerInfoRemovePacket || packet instanceof ClientboundSetPlayerTeamPacket
            || packet instanceof ClientboundSetScorePacket || packet instanceof ClientboundSetDisplayObjectivePacket) changed = true;
    }

    /** Some servers change their sidebar every tick. */
    private void refresh() {
        if (System.currentTimeMillis() - scanned >= PAUSE) scan();
    }

    private void scan() {
        scanned = System.currentTimeMillis();
        changed = false;
        var connection = joined();
        String before = real;
        real = null;
        List<Role> found = new ArrayList<>();
        if (connection != null && mc.level != null) look(connection, found);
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

    // ---- the chosen one

    private void apply() {
        state = state();
        String name = Roles.typed(custom.get());
        if (name.isEmpty()) name = Roles.typed(selected.get());
        if (name.isEmpty()) name = roles.getFirst().name();
        String key = Roles.key(name);
        tags = Roles.tags(roles);
        role = null;
        for (Role one : roles) if (Roles.key(one.name()).equals(key)) role = one;
        if (role == null) {
            role = new Role(name);
            List<Role> all = new ArrayList<>(roles);
            all.add(0, role);
            listed = all;
        } else listed = roles;
        redraw();
    }

    /** Chat and text displays lay their text out once. */
    private void redraw() {
        version++;
        drawn.forEach(Map::clear);
        if (mc.level != null) mc.gui.hud.getChat().rescaleChat();
    }

    public static int version() { return self == null ? 0 : self.version; }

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

    /** A line that may have your name in it. */
    public static Component show(Place place, Component text) { return show(place, text, false); }

    /** A line that is about you, even when a server with nicknames leaves your name out. */
    public static Component own(Place place, Component text) { return show(place, text, true); }

    private static Component show(Place place, Component text, boolean own) {
        if (text == null || !on(place)) return text;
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

    @Override public int previewHeight(HeaderSetting page) {
        if (changed || !isEnabled()) refresh(); // off, no packet tells about changes
        if (!state.equals(state())) apply();
        return TOP + listed.size() * ROW + 4;
    }

    @Override public void previewClick(int x, int y, int width) {
        int i = (y - TOP) / ROW;
        if (y < TOP || i >= listed.size() || (y - TOP) % ROW >= ROW - 3) return;
        selected.set(listed.get(i).name());
        custom.set("");
        apply();
        setEnabled(true);
    }

    @Override public void drawPreview(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        if (role == null) return;
        String tag = "[" + letters(role.name()) + "] ", name = Disguise.alias().isEmpty() ? mc.getUser().getName() : Disguise.alias();
        int color = 0xFF000000 | role.color(), tagWidth = UiAtlas.width(tag, 1);
        UiAtlas.text(g, tag, x + 3, y + 7, isEnabled() ? color : Colors.alpha(color, 0x80), 1);
        UiAtlas.text(g, UiAtlas.fit(NameProtect.censor(name), w - tagWidth - 6, 1), x + 3 + tagWidth, y + 7, 0xFFF2F5FF, 1);
        for (int i = 0; i < listed.size(); i++) {
            Role one = listed.get(i);
            int top = y + TOP + i * ROW, rgb = 0xFF000000 | one.color();
            boolean chosen = one == role, hot = mouseX >= 0 && mouseX < w && mouseY >= top - y && mouseY < top - y + ROW - 3;
            int back = chosen ? Colors.alpha(rgb, 0x48) : hot ? 0x35B9DAFF : 0x18B9DAFF;
            ClickGuiScreen.roundedSurface(g, x, top, w, ROW - 3, 6, back, back, 0);
            UiAtlas.text(g, UiAtlas.fit(letters(one.name()), w - 26, 1), x + 8, top + 5, chosen || hot ? rgb : Colors.alpha(rgb, 0xC8), 1);
            if (chosen) ClickGuiScreen.roundedSurface(g, x + w - 13, top + 6, 6, 6, 3, rgb, rgb, 0);
        }
    }

    /** The menu has no small capitals. */
    private static String letters(String name) { return UiAtlas.supports(name) ? name : DonutText.letters(name); }
}
