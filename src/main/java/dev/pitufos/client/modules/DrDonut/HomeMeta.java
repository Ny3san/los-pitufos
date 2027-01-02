package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.world.phys.Vec3;

/** Saves the place as a home, goes far away and comes back, which makes the server load the area for you alone. */
public final class HomeMeta extends Macro {
    private static final double MOVED = 5;
    private final NumberSetting home = add(new NumberSetting("Home Number", 3, 1, 20, 1).whole().desc("This home is deleted and set to where you stand."));
    private final NumberSetting delay = add(new NumberSetting("Delay", 500, 0, 5000, 50).whole().suffix(" ms").desc("Time between two commands."));
    private final NumberSetting limit = add(new NumberSetting("RTP Timeout", 10, 5, 60, 1).whole().suffix("s").desc("Goes home after this long, even without a teleport."));

    public HomeMeta() { super("HomeMeta", "Sets a home here, uses /rtp and comes back with /home. Overwrites that home."); }

    @Override void run() {
        int number = home.intValue();
        command("delhome " + number);
        sleep(delay.intValue());
        command("sethome " + number);
        sleep(delay.intValue());
        Vec3 from = mc.player.position();
        var level = mc.level;
        command("rtp");
        until(() -> mc.level != level || mc.player.position().distanceTo(from) > MOVED, limit.intValue() * 1000L);
        sleep(delay.intValue());
        command("home " + number);
    }
}
