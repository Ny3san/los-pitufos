package dev.pitufos.dll;

import dev.pitufos.dll.mixin.PackRepositoryAccessor;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;

/** The mod's assets as a resource pack that is always on. {@code files} maps "assets/pitufosclient/..." to its bytes. */
record MemoryPack(PackLocationInfo location, Map<String, byte[]> files) implements PackResources {
    private static final String ROOT = "assets/pitufosclient/";

    static void install(PackRepository packs, Map<String, byte[]> files) {
        var all = new LinkedHashSet<>(((PackRepositoryAccessor) packs).dll$sources());
        all.add(source(files));
        ((PackRepositoryAccessor) packs).dll$sources(all);
    }

    private static RepositorySource source(Map<String, byte[]> files) {
        var location = new PackLocationInfo("pitufosclient", Component.literal("Los Pitufos"), PackSource.BUILT_IN, Optional.empty());
        var resources = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo info) { return new MemoryPack(info, files); }
            @Override public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) { return openPrimary(info); }
        };
        var metadata = new Pack.Metadata(Component.literal("Los Pitufos"), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
        var selection = new PackSelectionConfig(true, Pack.Position.BOTTOM, false);
        return (Consumer<Pack> out) -> out.accept(new Pack(location, resources, metadata, selection));
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) { return null; }

    @Override public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        byte[] file = type == PackType.CLIENT_RESOURCES ? files.get("assets/" + id.getNamespace() + "/" + id.getPath()) : null;
        return file == null ? null : () -> new ByteArrayInputStream(file);
    }

    @Override public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !namespace.equals("pitufosclient")) return;
        files.forEach((name, file) -> {
            if (name.startsWith(ROOT + directory + "/")) {
                output.accept(Identifier.fromNamespaceAndPath(namespace, name.substring(ROOT.length())), () -> new ByteArrayInputStream(file));
            }
        });
    }

    @Override public Set<String> getNamespaces(PackType type) { return type == PackType.CLIENT_RESOURCES ? Set.of("pitufosclient") : Set.of(); }
    @Override public <T> T getMetadataSection(MetadataSectionType<T> type) { return null; }
    @Override public void close() {}
}
