package dev.pitufos.client.mixin;

import dev.pitufos.client.render.ChunkEdits;
import net.minecraft.block.state.BlockState;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldChunk.class)
abstract class WorldChunkMixin implements ChunkEdits {
    @Unique private int pitufos$edits;

    @Override public int pitufos$edits() { return pitufos$edits; }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void pitufos$block(CallbackInfoReturnable<BlockState> ci) { if (ci.getReturnValue() != null) pitufos$edits++; }

    @Inject(method = "update", at = @At("RETURN"))
    private void pitufos$data(CallbackInfo ci) { pitufos$edits++; }
}
