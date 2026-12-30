package dev.pitufos.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.TickTimer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("useKeyCooldown") int pitufos$useCooldown();
    @Accessor("useKeyCooldown") void pitufos$useCooldown(int ticks);
    @Accessor("attackCooldown") void pitufos$attackCooldown(int ticks);
    @Accessor("timer") TickTimer pitufos$timer();
    @Accessor("camera") void pitufos$camera(Entity camera);
}
