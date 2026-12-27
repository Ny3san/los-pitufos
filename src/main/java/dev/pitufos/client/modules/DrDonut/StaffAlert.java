package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.setting.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

/** Lists the staff on the server and warns when one of them comes close or hides. */
public final class StaffAlert extends Module {
    private static final String STAFF = "FluffyMaster07, archivePedro, Munkerlich, Frenk_Btw, Napooo_, auzzitech, CryptoDaveYT, W1zox_, ZEEF69, "
        + "showered, CaptainMoose35, BobIsFound, NoahvdAa, 0GSummer, LzouzMP5, Pastagamer08, u_vv, Owen1212055, Splaterd, Fallerfly, Bloodspulse";
    private static final int SCAN = 10, SETTLE = 60, PROBE = 100, ROWS = 8;
    /** Ticks: a mode switch alarms once in this time, a body only after it was gone for this long, "nearby" lasts this long. */
    private static final int SWITCH_GAP = 2400, BODY_GAP = 200, NEAR = 12000;
    /** Scans a name may be missing before it counts as gone. */
    private static final int MISSING = 2;
    // vanilla counts its own requests up from 0
    private static final int PROBE_ID = 1_930_000;

    private enum State {
        ONLINE("online", 0xFF8FE39A), SPECTATOR("spectator", 0xFFFFC555), VANISHED("vanished", 0xFFFF6B6B);
        final String label;
        final int color;
        State(String label, int color) { this.label = label; this.color = color; }
    }

    private static final class Staff {
        final String name;
        State state;
        int missing, nearUntil, switchedAt = -SWITCH_GAP, bodyAt = -BODY_GAP;
        /** -1 without a body in view. */
        int distance = -1;
        Staff(String name) { this.name = name; }
    }

    private final HeaderSetting hStaff = add(new HeaderSetting("Staff"));
    private final TextSetting names = add(new TextSetting("Staff Names", STAFF, 2000).desc("Names, separated by commas"));
    private final HeaderSetting hAlerts = add(new HeaderSetting("Alerts"));
    private final BoolSetting near = add(new BoolSetting("Near Alert", true).desc("Alarm when a staff member shows up around you, or switches the game mode in your region."));
    private final BoolSetting sound = add(new BoolSetting("Alarm Sound", true).desc("Plays a loud sound with the alarm."));
    private final BoolSetting chat = add(new BoolSetting("Chat Messages", true).desc("Writes when staff joins, leaves, hides or goes into spectator."));
    private final TextSetting webhook = add(Donut.webhookSetting());
    private final HeaderSetting hVanish = add(new HeaderSetting("Vanish"));
    private final BoolSetting probe = add(new BoolSetting("Ask Server", false)
        .desc("Every 5 seconds asks the server which names /msg completes, which can show hidden staff. The server sees these requests."));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final BoolSetting hud = add(new BoolSetting("Staff List", true).desc("Shows the staff on the server on your screen."));
    private final NumberSetting left = add(new NumberSetting("Position X", 1, 0, 100, 1).suffix("%"));
    private final NumberSetting top = add(new NumberSetting("Position Y", 40, 0, 100, 1).suffix("%"));

    private final Map<String, Staff> staff = new HashMap<>();
    private final List<Staff> rows = new ArrayList<>();
    private final Set<String> suggested = new HashSet<>();
    private Set<String> watched = Set.of();
    private String parsed;
    private ClientLevel level;
    private int tick, probeId = PROBE_ID;

    public StaffAlert() {
        super("StaffAlert", "Lists the staff on the server and warns when one is near you or hidden.", Category.DRDONUT, "Staff");
        sound.visibleWhen(near::on);
        left.visibleWhen(hud::on);
        top.visibleWhen(hud::on);
        Layers.onRelease(Layers.Layer.WORLD, this::clear);
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
            Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "staff_alert"), (gui, delta) -> draw(gui));
    }

    private void clear() {
        staff.clear();
        rows.clear();
        suggested.clear();
        level = null;
        tick = 0;
    }

    @Override public void onEnable() { clear(); }
    @Override public void onDisable() { clear(); UiAtlas.releaseWorld(this); }

    @Override public void onTick() {
        if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
        if (mc.level != level) { // another shard: everyone there is new to us
            clear();
            level = mc.level;
        }
        if (!hud.on()) UiAtlas.releaseWorld(this);
        if (!names.get().equals(parsed)) {
            parsed = names.get();
            watched = Donut.names(names);
            staff.keySet().retainAll(watched);
        }
        tick++;
        if (!probe.on()) suggested.clear();
        else if (tick >= SETTLE && tick % PROBE == 0) mc.getConnection().send(new ServerboundCommandSuggestionPacket(++probeId, "/msg "));
        if (tick >= SETTLE && tick % SCAN == 0) scan();
    }

    private void scan() {
        boolean first = tick == SETTLE;
        Map<String, PlayerInfo> online = new HashMap<>();
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            // version 2 is an NPC of the server
            if (info.getProfile().id().version() != 2) online.put(info.getProfile().name().toLowerCase(Locale.ROOT), info);
        }
        var listed = mc.getConnection().getListedOnlinePlayers();
        Map<String, Player> bodies = new HashMap<>();
        for (Player other : mc.level.players()) {
            if (other != mc.player && other.getUUID().version() != 2) bodies.put(other.getGameProfile().name().toLowerCase(Locale.ROOT), other);
        }
        for (String name : watched) {
            PlayerInfo info = online.get(name);
            Player body = bodies.get(name);
            if (info != null && info.getProfile().id().equals(mc.player.getUUID())) continue;
            State now = info == null ? body != null || suggested.contains(name) ? State.VANISHED : null
                : !listed.contains(info) ? State.VANISHED : info.getGameMode() == GameType.SPECTATOR ? State.SPECTATOR : State.ONLINE;
            Staff one = staff.get(name);
            if (one == null) {
                if (now == null) continue;
                staff.put(name, one = new Staff(info != null ? info.getProfile().name() : body != null ? body.getGameProfile().name() : name));
            }
            update(one, now, first);
            seen(one, body);
        }
        staff.values().removeIf(one -> one.state == null);
        rows.clear();
        rows.addAll(staff.values());
        rows.sort(Comparator.<Staff>comparingInt(one -> one.distance >= 0 ? one.distance : isNear(one) ? 1000 : 2000 - one.state.ordinal())
            .thenComparing(one -> one.name));
    }

    private void update(Staff one, State now, boolean first) {
        // one empty scan happens while the server resends the tab list
        if (now == null ? ++one.missing < MISSING : now == one.state) {
            if (now != null) one.missing = 0;
            return;
        }
        State before = one.state;
        one.state = now;
        one.missing = 0;
        if (first && now == State.ONLINE) return; // the list on the screen shows them
        String text = now == null ? "left" : now != State.ONLINE ? "is in " + (now == State.VANISHED ? "vanish" : "spectator")
            : before == null ? "joined" : "is back to normal";
        if (chat.on()) Donut.say("Staff §e" + one.name + "§f " + text + ".");
        if (now == State.VANISHED) Donut.webhook(webhook, "Staff " + one.name + " " + text + ".");
    }

    private void seen(Staff one, Player body) {
        one.distance = body == null ? -1 : (int) body.distanceTo(mc.player);
        if (body == null) return;
        boolean back = tick - one.bodyAt >= BODY_GAP;
        one.bodyAt = tick;
        one.nearUntil = tick + NEAR;
        if (back) alarm(one, "is " + one.distance + " m from you" + (body.isInvisible() ? ", invisible" : ""));
    }

    private boolean isNear(Staff one) { return tick < one.nearUntil; }

    private void alarm(Staff one, String text) {
        if (!near.on()) return;
        Donut.say("§c§lSTAFF NEAR! §e" + one.name + "§f " + text + ".");
        if (sound.on()) Donut.sound(SoundEvents.ELDER_GUARDIAN_CURSE);
        Donut.webhook(webhook, "STAFF NEAR: " + one.name + " " + text + ".");
    }

    @Override public boolean onPacket(Packet<?> packet) {
        if (!(packet instanceof ClientboundCommandSuggestionsPacket answer) || answer.id() <= PROBE_ID || answer.id() > probeId) return false;
        suggested.clear();
        for (var entry : answer.suggestions()) suggested.add(entry.text().toLowerCase(Locale.ROOT));
        suggested.retainAll(watched);
        return true;
    }

    /** DonutSMP tells only the players of a region about a game mode switch there. */
    @Override public void onPacketApplied(Packet<?> packet) {
        if (!(packet instanceof ClientboundPlayerInfoUpdatePacket update) || tick < SETTLE
            || !update.actions().contains(Action.UPDATE_GAME_MODE) || update.actions().contains(Action.ADD_PLAYER)) return;
        for (var entry : update.entries()) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(entry.profileId());
            Staff one = info == null ? null : staff.get(info.getProfile().name().toLowerCase(Locale.ROOT));
            if (one == null) continue;
            one.nearUntil = tick + NEAR;
            if (tick - one.switchedAt < SWITCH_GAP) continue;
            one.switchedAt = tick;
            alarm(one, "switched to " + entry.gameMode().getName() + " in your region");
        }
    }

    private void draw(GuiGraphicsExtractor g) {
        if (!isEnabled() || !hud.on() || rows.isEmpty() || mc.gui.screen() != null || mc.player == null) return;
        UiAtlas.prepareWorld(this);
        String title = "Staff  " + rows.size();
        int shown = Math.min(ROWS, rows.size()), w = UiAtlas.width(title, 1.1f);
        for (int i = 0; i < shown; i++) w = Math.max(w, UiAtlas.width(NameProtect.censor(rows.get(i).name), 1) + 12 + UiAtlas.width(note(rows.get(i)), 1));
        w += 14;
        int h = 18 + shown * 11 + 3;
        int x = Math.round((g.guiWidth() - w) * left.flt() / 100), y = Math.round((g.guiHeight() - h) * top.flt() / 100);
        ClickGuiScreen.roundedSurface(g, x, y, w, h, 6, 0xB0101420, 0xB0101420, 0);
        UiAtlas.text(g, title, x + 7, y + 5, 0xFFF2F5FF, 1.1f);
        for (int i = 0; i < shown; i++) {
            Staff one = rows.get(i);
            String note = note(one);
            int row = y + 18 + i * 11;
            UiAtlas.text(g, NameProtect.censor(one.name), x + 7, row, 0xFFE4E8F2, 1);
            UiAtlas.text(g, note, x + w - 7 - UiAtlas.width(note, 1), row, isNear(one) ? 0xFFFF4040 : one.state.color, 1);
        }
    }

    private String note(Staff one) {
        return one.distance >= 0 ? one.distance + " m" : isNear(one) ? "near, " + one.state.label : one.state.label;
    }
}
