package dev.pitufos.client.modules.misc;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;

/** Hides the client's own on-screen HUD so a stream or a shared screen stays clean. */
public final class StreamerMode extends Module {
    private static StreamerMode instance;

    public StreamerMode() {
        super("Streamer Mode", "Hides the client HUD (module list, watermark, stats) so a stream or a shared screen does not show it.", Category.MISC, "Privacy");
        instance = this;
        addBindMode();
    }

    /** True while the client's on-screen HUD should stay hidden. */
    public static boolean hidingHud() { return instance != null && instance.isEnabled(); }
}
