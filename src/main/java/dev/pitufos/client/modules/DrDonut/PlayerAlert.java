package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.*;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

/** Reacts once when a stranger shows up. */
public final class PlayerAlert extends Module {
    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final NumberSetting range = add(new NumberSetting("Range", 128, 8, 256, 8).suffix("m"));
    private final TextSetting ignored = add(new TextSetting("Ignored Names", 500).desc("Names, separated by commas. Friends never count"));
    private final HeaderSetting hAction = add(new HeaderSetting("Actions"));
    private final BoolSetting sound = add(new BoolSetting("Sound", true));
    private final TextSetting switches = add(new TextSetting("Switch Modules", 200).desc("Module names, separated by commas, to turn on or off"));
    private final BoolSetting pay = add(new BoolSetting("Panic Pay", false).desc("Starts the PanicPay module, which sells everything and sends your money away. The disconnect waits for it."));
    private final BoolSetting leave = add(new BoolSetting("Disconnect", false).desc("Leaves the server. The module then switches itself off."));
    private final TextSetting webhook = add(Donut.webhookSetting());

    private final Set<Integer> known = new HashSet<>();
    private boolean leaving;

    public PlayerAlert() {
        super("PlayerAlert", "Warns you, and can leave the server, when a player who is no friend comes into view.", Category.DRDONUT, "Staff");
    }

    @Override public void onEnable() { known.clear(); leaving = false; }

    @Override public void onTick() {
        if (mc.player == null || mc.level == null) { known.clear(); return; }
        Module panic = module("panicpay");
        if (leaving) {
            if (panic != null && panic.isEnabled()) return;
            setEnabled(false);
            Donut.leave("PlayerAlert: a player came close");
            return;
        }
        Set<String> skip = Donut.names(ignored);
        Set<Integer> now = new HashSet<>();
        Player fresh = null;
        for (Player other : mc.level.players()) {
            if (!Donut.stranger(other) || other.distanceTo(mc.player) > range.dbl()
                || skip.contains(other.getGameProfile().name().toLowerCase(Locale.ROOT))) continue;
            now.add(other.getId());
            if (!known.contains(other.getId())) fresh = other;
        }
        known.clear();
        known.addAll(now);
        if (fresh == null) return;
        var at = fresh.blockPosition();
        String text = fresh.getGameProfile().name() + " is " + (int) fresh.distanceTo(mc.player) + " m away";
        Donut.say("§cPlayer! §e" + text + " §f(" + at.getX() + " " + at.getY() + " " + at.getZ() + ")");
        Donut.webhook(webhook, "Player: " + text);
        if (sound.on()) Donut.sound(SoundEvents.BELL_BLOCK);
        for (String name : switches.get().split("[,;]")) {
            Module m = module(DonutText.key(name));
            if (m != null && m != this) m.toggle();
        }
        if (pay.on() && panic != null) panic.setEnabled(true);
        leaving = leave.on();
    }

    private static Module module(String key) {
        if (!key.isEmpty()) for (Module m : PitufosClient.modules().all()) if (DonutText.key(m.name).equals(key)) return m;
        return null;
    }
}
