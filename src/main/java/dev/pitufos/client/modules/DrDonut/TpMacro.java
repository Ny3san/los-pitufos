package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.TextSetting;

/** Repeats a teleport request to one player. */
public final class TpMacro extends Macro {
    private final ModeSetting kind = add(new ModeSetting("Command", "tpa", "tpa", "tpahere"));
    private final TextSetting player = add(new TextSetting("Player", 17).desc("Who gets the request"));
    private final NumberSetting every = add(new NumberSetting("Interval", 1000, 0, 60_000, 250).whole().suffix(" ms").desc("Time between two requests. It also waits as long as the server asks for."));

    public TpMacro() { super("TpMacro", "Sends /tpa or /tpahere to a player again and again until you switch it off."); }

    @Override void run() {
        String name = player.get().strip();
        if (!name.matches("\\.?[A-Za-z0-9_]{1,16}")) throw new Problem("Type the player first.");
        while (true) {
            request(this, kind.get(), name);
            sleep(Math.max(50, every.intValue()));
        }
    }

    /** One request with its confirmation. False when the player cannot get one. */
    static boolean request(Macro macro, String command, String name) {
        int mark = macro.command(command + " " + name);
        for (int left = 20; left > 0; left--) {
            if (macro.heard(mark, "teleport here request", "teleport request") != null) return true;
            if (macro.heard(mark, "disabled tpa", "not online", "you need to wait another") != null) return false;
            if (!macro.confirm("teleport", "tpa", "sure")) macro.ticks(1);
        }
        return true;
    }
}
