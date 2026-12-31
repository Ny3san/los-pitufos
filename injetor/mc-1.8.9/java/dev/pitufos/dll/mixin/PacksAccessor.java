package dev.pitufos.dll.mixin;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.pack.ResourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface PacksAccessor {
    @Accessor("requiredResourcePacks") List<ResourcePack> dll$packs();
}
