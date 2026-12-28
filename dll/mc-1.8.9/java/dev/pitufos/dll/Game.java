package dev.pitufos.dll;

import java.util.Map;
import net.minecraft.client.Minecraft;

/** What {@link Boot} needs from 1.8.9. Only public members: the weaver does not open closed ones here. */
final class Game {
    static boolean ready() {
        Minecraft client = Minecraft.getInstance();
        return client != null && (client.screen != null || client.world != null);
    }

    /** On the game thread. */
    static void run(Runnable task) { Minecraft.getInstance().executeTask(task); }

    static void started(Map<String, byte[]> files) {
        MemoryPack.install(Minecraft.getInstance(), files);
        Loading.done();
    }

    private Game() {}
}
