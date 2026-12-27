package dev.pitufos.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("useKeyCooldown") int pitufos$useCooldown();
    @Accessor("useKeyCooldown") void pitufos$useCooldown(int ticks);
}
