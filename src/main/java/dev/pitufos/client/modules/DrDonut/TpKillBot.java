package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.combat.SilentAura;
import dev.pitufos.client.setting.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/** Sends /tpahere to everyone the server suggests and fights whoever comes. */
public final class TpKillBot extends Macro {
    private static final int ASK_ID = 1_940_000, CROWD = 990, SPAWN_WAIT = 3000;
    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyz0123456789_";

    private final HeaderSetting hRequests = add(new HeaderSetting("Requests"));
    private final TextSetting letters = add(new TextSetting("Letters", 40).desc("First letters of the names to ask. Empty: all"));
    private final ModeSetting order = add(new ModeSetting("Order", "Random", "Random", "A to Z", "Z to A"));
    private final BoolSetting bedrock = add(new BoolSetting("Bedrock Players", true).desc("Also asks names that start with a dot."));
    private final TextSetting never = add(new TextSetting("Never Request", 500).desc("Names, separated by commas. Friends are never asked"));
    private final NumberSetting delay = add(new NumberSetting("Delay", 1000, 0, 10_000, 50).whole().suffix(" ms").desc("Time between two requests. It also waits as long as the server asks for."));
    private final NumberSetting work = add(new NumberSetting("Send For", 0, 0, 120, 1).whole().suffix(" min").desc("Takes a rest after this long. 0: never."));
    private final NumberSetting rest = add(new NumberSetting("Rest For", 5, 1, 120, 1).whole().suffix(" min"));
    private final HeaderSetting hFight = add(new HeaderSetting("Fight"));
    private final NumberSetting radius = add(new NumberSetting("Pause Radius", 6, 1, 32, 1).suffix("m").desc("Stops asking while someone is this close."));
    private final NumberSetting resume = add(new NumberSetting("Resume After", 2500, 0, 30_000, 250).whole().suffix(" ms").desc("How long nobody must be near before it asks again."));
    private final BoolSetting aura = add(new BoolSetting("Use Silent Aura", true).desc("Switches Kill Aura on, with your settings there, and holds a sword."));
    private final NumberSetting eat = add(new NumberSetting("Eat Below", 5, 0, 10, 0.5).suffix(" hearts").desc("Eats a golden apple from the hotbar. 0: never."));
    private final HeaderSetting hAfter = add(new HeaderSetting("Afterwards"));
    private final BoolSetting respawn = add(new BoolSetting("Auto Respawn", true));
    private final TextSetting back = add(new TextSetting("Respawn Command", 100).desc("Optional, for example home 1"));
    private final BoolSetting loot = add(new BoolSetting("Auto Sell", false).desc("Sells the loot with /sell when the inventory gets full."));
    private final TextSetting keep = add(new TextSetting("Never Sell", AutoSell.KEEP, 500).desc("Parts of item names, separated by commas"));

    private int asked = ASK_ID;
    private List<String> answer;
    private boolean auraStarted, eating;

    public TpKillBot() {
        super("TpKillBot", "Sends /tpahere to one player after another and fights those who accept.");
        rest.visibleWhen(() -> work.intValue() > 0);
        back.visibleWhen(respawn::on);
        keep.visibleWhen(loot::on);
    }

    @Override public void onEnable() {
        super.onEnable();
        if (!isEnabled() || !aura.on()) return;
        Module module = silentAura();
        auraStarted = !module.isEnabled();
        module.setEnabled(true);
    }

    @Override public void onDisable() {
        super.onDisable();
        if (auraStarted) silentAura().setEnabled(false);
        if (eating) mc.options.keyUse.setDown(false);
        auraStarted = eating = false;
    }

    private static Module silentAura() {
        for (Module m : PitufosClient.modules().all()) if (m instanceof SilentAura) return m;
        throw new IllegalStateException("Kill Aura is not registered");
    }

    @Override public boolean onPacket(Packet<?> packet) {
        if (packet instanceof ClientboundCommandSuggestionsPacket names && names.id() > ASK_ID && names.id() <= asked) {
            if (names.id() == asked) {
                List<String> out = new ArrayList<>();
                for (var entry : names.suggestions()) out.add(entry.text());
                answer = out;
            }
            return true;
        }
        return super.onPacket(packet);
    }

    @Override void run() {
        long started = System.currentTimeMillis();
        while (true) {
            int sent = 0;
            for (String first : starts()) for (String name : names(first)) {
                guard();
                if (work.intValue() > 0 && System.currentTimeMillis() - started > work.intValue() * 60_000L) {
                    tell("Resting for " + rest.intValue() + " minutes.");
                    long until = System.currentTimeMillis() + rest.intValue() * 60_000L;
                    while (System.currentTimeMillis() < until) { guard(); sleep(500); }
                    started = System.currentTimeMillis();
                }
                TpMacro.request(this, "tpahere", name);
                sent++;
                sleep(delay.intValue());
            }
            if (sent == 0) throw new Problem("The server suggests no names for /tpahere.");
        }
    }

    private List<String> starts() {
        String wanted = letters.get().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        List<String> out = new ArrayList<>();
        for (char c : (wanted.isEmpty() ? LETTERS : wanted).toCharArray()) out.add(String.valueOf(c));
        if (bedrock.on()) for (String c : List.copyOf(out)) out.add("." + c);
        if (order.is("Random")) Collections.shuffle(out);
        else if (order.is("Z to A")) Collections.reverse(out);
        return out;
    }

    private List<String> names(String start) {
        List<String> out = new ArrayList<>();
        ask(start, out);
        Set<String> skip = Donut.names(never);
        String me = mc.player.getGameProfile().name();
        out.removeIf(name -> !name.matches("\\.?[A-Za-z0-9_]{1,16}") || name.equalsIgnoreCase(me) || Friends.has(name) || skip.contains(name.toLowerCase(Locale.ROOT)));
        if (order.is("Random")) Collections.shuffle(out);
        else out.sort(order.is("A to Z") ? String.CASE_INSENSITIVE_ORDER : String.CASE_INSENSITIVE_ORDER.reversed());
        return out;
    }

    private void ask(String start, List<String> out) {
        answer = null;
        int id = ++asked;
        game(() -> mc.getConnection().send(new ServerboundCommandSuggestionPacket(id, "/tpahere " + start)));
        if (!until(() -> answer != null, 3000)) return;
        List<String> found = answer;
        sleep(250);
        // the server cuts long lists off: ask again with one more letter
        if (found.size() >= CROWD && start.length() < 3) for (char c : LETTERS.toCharArray()) ask(start + c, out);
        else out.addAll(found);
    }

    /** Returns once the player is alive, fed and alone. */
    private void guard() {
        boolean met = false;
        for (long calm = 0; ; calm += 50) {
            if (mc.player.isDeadOrDying()) {
                if (!respawn.on()) throw new Problem("You died.");
                sleep(500);
                game(() -> { mc.player.respawn(); mc.gui.setScreen(null); });
                until(() -> !mc.player.isDeadOrDying(), 5000);
                sleep(1000);
                if (!back.get().isBlank()) {
                    command(back.get().strip().replaceFirst("^/", ""));
                    sleep(SPAWN_WAIT);
                }
                met = false;
            }
            if (mc.player.getHealth() < eat.dbl() * 2) eat();
            boolean near = false;
            for (Player other : mc.level.players()) near |= Donut.stranger(other) && other.isAlive() && other.distanceTo(mc.player) <= radius.dbl();
            if (near) {
                met = true;
                calm = 0;
                if (aura.on()) hold("_sword");
            } else if (!met || calm >= resume.intValue()) break;
            ticks(1);
        }
        if (loot.on() && freeSlots() <= 3 && toSell(listed(keep)) > 0) sell(listed(keep));
    }

    /** Holds the first hotbar item whose id ends like this. False without one. */
    private boolean hold(String id) {
        for (int i = 0; i < 9; i++) {
            if (!id(mc.player.getInventory().getItem(i)).endsWith(id)) continue;
            int slot = i;
            if (mc.player.getInventory().getSelectedSlot() != slot) {
                game(() -> mc.player.getInventory().setSelectedSlot(slot));
                ticks(1);
            }
            return true;
        }
        return false;
    }

    private void eat() {
        if (!hold("golden_apple") || !mc.player.getMainHandItem().is(Items.GOLDEN_APPLE)) return;
        int before = mc.player.getMainHandItem().getCount();
        eating = true;
        until(() -> {
            mc.options.keyUse.setDown(true);
            return mc.player.isDeadOrDying() || mc.player.getMainHandItem().getCount() < before;
        }, 2500);
        mc.options.keyUse.setDown(false);
        eating = false;
        ticks(1);
    }
}
