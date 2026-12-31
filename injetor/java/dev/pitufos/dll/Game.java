package dev.pitufos.dll;

import java.util.Map;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;

/** What {@link Boot} needs from this version of the game. Only public members: the weaver does not open closed ones here. */
final class Game {
    static boolean ready() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.isGameLoadFinished();
    }

    /** On the game thread. */
    static void run(Runnable task) { Minecraft.getInstance().execute(task); }

    /** The mod runs and its hooks are in: now its files, and what the game did before they came. */
    static void started(Map<String, byte[]> files) {
        Minecraft client = Minecraft.getInstance();
        MemoryPack.install(client.getResourcePackRepository(), files);
        Loading.reload(client.reloadResourcePacks());
        var connection = client.getConnection();
        if (connection != null) {
            ClientCommands.rebuild(connection);
            ClientCommands.addTo(connection);
        }
    }

    private Game() {}
}
