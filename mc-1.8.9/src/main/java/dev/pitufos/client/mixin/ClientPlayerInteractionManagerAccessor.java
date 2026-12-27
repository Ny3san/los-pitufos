package dev.pitufos.client.mixin;

import net.minecraft.client.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientPlayerInteractionManager.class)
public interface ClientPlayerInteractionManagerAccessor {
    /** Tells the server the selected slot, if it does not know it yet. */
    @Invoker("updateSelectedHotbarSlot") void pitufos$sendSlot();
}
