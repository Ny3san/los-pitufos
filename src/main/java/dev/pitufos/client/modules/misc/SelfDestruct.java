package dev.pitufos.client.modules.misc;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import net.minecraft.network.chat.Component;

/**
 * Panic: one key turns every module off and closes the menu. With Wipe Config on, a second press soon after also
 * deletes the client's own config files. It never leaves an on state: it runs and switches itself back off.
 */
public final class SelfDestruct extends Module {
    private static final long ARM_WINDOW_MS = 5000;

    private final BoolSetting wipe = add(new BoolSetting("Wipe Config", false)
        .desc("After hiding, a second press within 5 seconds also deletes this client's own configs and Discord link from disk and stops saving. Only the client's own files, and it cannot be undone."));

    /** When the wipe confirmation runs out; 0 = not armed. Wall-clock, not ticks: this sends no packets. */
    private long armedUntil;

    public SelfDestruct() {
        super("Self Destruct", "Press its key to turn every module off and close the menu. With Wipe Config, a second press also deletes the client's own config files.", Category.MISC, "Privacy");
    }

    @Override public void onEnable() {
        setEnabled(false); // momentary: do the work, never stay on
        if (wipe.on() && System.currentTimeMillis() < armedUntil) {
            armedUntil = 0;
            boolean ok = Profiles.wipe();
            overlay(ok ? "Self Destruct: configs wiped" : "Self Destruct: some files could not be deleted (see the log)");
            return;
        }
        for (Module m : PitufosClient.modules().all()) if (m != this) m.setEnabled(false);
        mc.gui.setScreen(null);
        if (wipe.on()) {
            armedUntil = System.currentTimeMillis() + ARM_WINDOW_MS;
            overlay("Self Destruct: press again within 5s to wipe configs");
        }
    }

    private void overlay(String message) {
        if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(message));
    }
}
