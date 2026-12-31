package net.fabricmc.fabric.api.client.item.v1;

import java.util.List;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public interface ItemTooltipCallback {
    Event<ItemTooltipCallback> EVENT = new Event<>(all -> (stack, context, flag, lines) -> {
        for (ItemTooltipCallback l : all) l.getTooltip(stack, context, flag, lines);
    });

    void getTooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> lines);
}
