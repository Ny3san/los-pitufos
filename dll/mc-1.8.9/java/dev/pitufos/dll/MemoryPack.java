package dev.pitufos.dll;

import dev.pitufos.dll.mixin.PacksAccessor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.manager.SimpleReloadableResourceManager;
import net.minecraft.client.resource.metadata.ResourceMetadataSection;
import net.minecraft.client.resource.metadata.ResourceMetadataSerializers;
import net.minecraft.client.resource.pack.ResourcePack;
import net.minecraft.resource.Identifier;

/** The mod's assets as a resource pack that is always on. {@code files} maps "assets/minecraft/..." to its bytes. */
record MemoryPack(Map<String, byte[]> files) implements ResourcePack {
    static void install(Minecraft client, Map<String, byte[]> files) {
        MemoryPack pack = new MemoryPack(files);
        ((PacksAccessor) client).dll$packs().add(pack); // for the next reload
        // nothing of the mod is loaded at a reload, so the running manager only has to know the files
        if (client.getResourceManager() instanceof SimpleReloadableResourceManager manager) manager.add(pack);
        else client.reloadResources();
    }

    private byte[] file(Identifier id) { return files.get("assets/" + id.getNamespace() + "/" + id.getPath()); }

    @Override public InputStream getResource(Identifier id) throws IOException {
        byte[] file = file(id);
        if (file == null) throw new FileNotFoundException(id.toString());
        return new ByteArrayInputStream(file);
    }

    @Override public boolean hasResource(Identifier id) { return file(id) != null; }
    @Override public Set<String> getNamespaces() { return Set.of("minecraft", "pitufosclient"); }
    @Override public <T extends ResourceMetadataSection> T getMetadataSection(ResourceMetadataSerializers serializers, String name) { return null; }
    @Override public BufferedImage getIcon() { return null; }
    @Override public String getName() { return "Los Pitufos"; }
}
