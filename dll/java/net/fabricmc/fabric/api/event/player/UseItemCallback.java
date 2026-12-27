package net.fabricmc.fabric.api.event.player;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The first answer other than PASS wins. */
public interface UseItemCallback {
    Event<UseItemCallback> EVENT = new Event<>(all -> (player, level, hand) -> {
        for (UseItemCallback l : all) {
            InteractionResult result = l.interact(player, level, hand);
            if (result != InteractionResult.PASS) return result;
        }
        return InteractionResult.PASS;
    });

    InteractionResult interact(Player player, Level level, InteractionHand hand);
}
