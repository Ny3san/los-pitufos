package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.TextSetting;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.entity.living.player.PlayerEntity;

/** Reacts once when a stranger shows up. */
public final class PlayerAlert extends Module {
    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final NumberSetting range = add(new NumberSetting("Range", 128, 8, 256, 8).suffix("m"));
    private final TextSetting ignored = add(new TextSetting("Ignored Names", 500).desc("Names, separated by commas. Friends never count"));
    private final HeaderSetting hAction = add(new HeaderSetting("Actions"));
    private final BoolSetting sound = add(new BoolSetting("Sound", true));
    private final TextSetting switches = add(new TextSetting("Switch Modules", 200).desc("Module names, separated by commas, to turn on or off"));
    private final BoolSetting leave = add(new BoolSetting("Disconnect", false).desc("Leaves the server. The module then switches itself off."));
    private final TextSetting webhook = add(Donut.webhookSetting());

    private final Set<Integer> known = new HashSet<>();

    public PlayerAlert() {
        super("PlayerAlert", "Warns you, and can leave the server, when a player who is no friend comes into view.", Category.DRDONUT, "Staff");
    }

    @Override public void onEnable() { known.clear(); }

    @Override public void onTick() {
        if (mc.player == null || mc.world == null) { known.clear(); return; }
        Set<String> skip = Donut.names(ignored);
        Set<Integer> now = new HashSet<>();
        PlayerEntity fresh = null;
        for (PlayerEntity other : mc.world.players) {
            if (!Donut.stranger(other) || other.distanceTo(mc.player) > range.dbl()
                || skip.contains(other.getGameProfile().getName().toLowerCase(Locale.ROOT))) continue;
            now.add(other.getNetworkId());
            if (!known.contains(other.getNetworkId())) fresh = other;
        }
        known.clear();
        known.addAll(now);
        if (fresh == null) return;
        String text = fresh.getGameProfile().getName() + " is " + (int) fresh.distanceTo(mc.player) + " m away";
        Donut.say("§cPlayer! §e" + text + " §f(" + (int) Math.floor(fresh.x) + " " + (int) Math.floor(fresh.y) + " " + (int) Math.floor(fresh.z) + ")");
        Donut.webhook(webhook, "Player: " + text);
        if (sound.on()) Donut.sound("note.pling");
        for (String name : switches.get().split("[,;]")) {
            String key = Donut.key(name);
            for (Module m : PitufosClient.modules().all()) if (m != this && Donut.key(m.name).equals(key)) m.toggle();
        }
        if (!leave.on()) return;
        setEnabled(false);
        Donut.leave("PlayerAlert: a player came close");
    }
}
