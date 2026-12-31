package net.fabricmc.loader.api;

import java.nio.file.Path;
import net.minecraft.client.Minecraft;

/** Only the folders: the mod asks the loader for nothing else. */
public final class FabricLoader {
    private static final FabricLoader INSTANCE = new FabricLoader();

    public static FabricLoader getInstance() { return INSTANCE; }
    public Path getGameDir() { return Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize(); }
    public Path getConfigDir() { return getGameDir().resolve("config"); }

    public boolean isDevelopmentEnvironment() { return false; }
    private FabricLoader() {}
}
