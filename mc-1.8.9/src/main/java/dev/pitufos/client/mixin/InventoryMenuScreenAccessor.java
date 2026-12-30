package dev.pitufos.client.mixin;

import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;
import net.minecraft.inventory.slot.InventorySlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(InventoryMenuScreen.class)
public interface InventoryMenuScreenAccessor {
    @Accessor("hoveredSlot") InventorySlot pitufos$hoveredSlot();
}
