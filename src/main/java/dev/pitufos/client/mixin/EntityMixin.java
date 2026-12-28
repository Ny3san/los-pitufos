package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.misc.FakeRole;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FakeRole: collisions, allies and outlines keep the team of the server. */
@Mixin(Entity.class)
public class EntityMixin {
    @ModifyReturnValue(method = "getTeam", at = @At("RETURN"))
    private PlayerTeam pitufos$given(PlayerTeam team) { return FakeRole.given(team); }
}
