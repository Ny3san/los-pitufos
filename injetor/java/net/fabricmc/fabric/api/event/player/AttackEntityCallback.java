package net.fabricmc.fabric.api.event.player;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/** The first answer other than PASS wins. */
public interface AttackEntityCallback {
    Event<AttackEntityCallback> EVENT = new Event<>(all -> (player, level, hand, entity, hit) -> {
        for (AttackEntityCallback l : all) {
            InteractionResult result = l.interact(player, level, hand, entity, hit);
            if (result != InteractionResult.PASS) return result;
        }
        return InteractionResult.PASS;
    });

    InteractionResult interact(Player player, Level level, InteractionHand hand, Entity entity, EntityHitResult hit);
}
