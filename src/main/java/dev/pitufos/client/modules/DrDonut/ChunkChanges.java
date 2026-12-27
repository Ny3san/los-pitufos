package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.ColorSetting;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Remembers what a chunk was made of when it unloaded. If it comes back different, someone was there in the meantime. */
public final class ChunkChanges extends ChunkMarker {
    /** Below this height the server hides blocks, and what it hides changes on every load. */
    private static final int LOWEST = 32, MOST = 8192;
    private final Long2ObjectOpenHashMap<long[]> known = new Long2ObjectOpenHashMap<>();

    public ChunkChanges() {
        super("Chunk Changes", "Marks chunks that come back with other blocks than when you left them. Someone was there.", "Bases");
        addDisplay(new ColorSetting("Color", "#61ACFF"));
    }

    @Override protected void reset() { known.clear(); }

    @Override public boolean onPacket(Packet<?> packet) {
        if (mc.level != null && packet instanceof ClientboundForgetLevelChunkPacket gone
            && mc.level.getChunkSource().getChunkNow(gone.pos().getMinBlockX() >> 4, gone.pos().getMinBlockZ() >> 4) instanceof LevelChunk chunk) {
            if (known.size() >= MOST) known.clear();
            known.put(key(gone.pos().getMinBlockX() >> 4, gone.pos().getMinBlockZ() >> 4), content(chunk));
        }
        return false;
    }

    @Override public void onPacketApplied(Packet<?> packet) {
        if (mc.level == null || !(packet instanceof ClientboundLevelChunkWithLightPacket sent)) return;
        long[] before = known.remove(key(sent.getX(), sent.getZ()));
        if (before == null || !(mc.level.getChunkSource().getChunkNow(sent.getX(), sent.getZ()) instanceof LevelChunk chunk)) return;
        long[] now = content(chunk);
        for (int i = 0; i < now.length; i++) if (before[i] != now[i]) {
            int y = chunk.getSectionYFromSectionIndex(i) << 4;
            mark(sent.getX(), sent.getZ(), y, y + 15, 0, "blocks changed around Y " + (y + 8));
            return;
        }
    }

    private static long[] content(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        long[] out = new long[sections.length];
        for (int i = 0; i < sections.length; i++) {
            if (chunk.getSectionYFromSectionIndex(i) << 4 < LOWEST || sections[i].hasOnlyAir()) continue;
            long[] sum = {0};
            sections[i].getStates().count((state, amount) -> {
                if (!changesAlone(state)) sum[0] += (Block.getId(state) + 1L) * 0x9E3779B97F4A7C15L * amount;
            });
            out[i] = sum[0];
        }
        return out;
    }

    /** Grows, flows, melts or spreads without a player. Air follows from the rest. */
    private static boolean changesAlone(BlockState state) {
        return state.isAir() || state.isRandomlyTicking() || !state.getFluidState().isEmpty() || state.getBlock() instanceof LeavesBlock
            || state.is(Blocks.DIRT) || state.is(Blocks.SNOW) || state.is(Blocks.FIRE) || state.canBeReplaced();
    }
}
