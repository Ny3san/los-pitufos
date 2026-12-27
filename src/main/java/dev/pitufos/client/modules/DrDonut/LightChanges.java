package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.ColorSetting;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;

/** Light below Y 0 that changes without a visible block to explain it: someone places or breaks blocks the server hides. */
public final class LightChanges extends ChunkMarker {
    /** Ticks a visible change explains the light around it, and chunks around the player's own way down there. */
    private static final int FRESH = 100, OWN = 2, NEAR = 4;
    private final Long2IntOpenHashMap changed = new Long2IntOpenHashMap();
    private final LongOpenHashSet own = new LongOpenHashSet();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    public LightChanges() {
        super("Light Changes", "Marks chunks where hidden light or redstone changes below Y 0 right now.", "Bases");
        addDisplay(new ColorSetting("Color", "#FFC555"));
    }

    @Override protected boolean startsWithGame() { return false; }
    @Override protected void reset() { changed.clear(); own.clear(); }

    @Override public void onTick() {
        super.onTick();
        if (mc.player == null || mc.player.getY() >= 0) return;
        int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
        for (int x = -OWN; x <= OWN; x++) for (int z = -OWN; z <= OWN; z++) own.add(key(cx + x, cz + z));
    }

    @Override public boolean onPacket(Packet<?> packet) {
        if (mc.level == null || mc.player == null) return false;
        switch (packet) {
            case ClientboundBlockUpdatePacket p -> block(p.getPos(), p.getBlockState());
            case ClientboundSectionBlocksUpdatePacket p -> p.runUpdates(this::block);
            case ClientboundLightUpdatePacket p -> light(p);
            default -> {}
        }
        return false;
    }

    private void block(BlockPos pos, BlockState now) {
        if (pos.getY() >= 0) return;
        BlockState before = mc.level.getBlockState(pos);
        if (before == now) return;
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        if (glows(before) || glows(now)) changed.put(key(cx, cz), tick);
        if ((redstone(before) || redstone(now)) && !own.contains(key(cx, cz))) mark(cx, cz, pos.getY(), pos.getY(), 0, "redstone moved");
    }

    private void light(ClientboundLightUpdatePacket packet) {
        int cx = packet.getX(), cz = packet.getZ();
        if (own.contains(key(cx, cz)) || marked(cx, cz) || !mc.level.hasChunk(cx, cz)) return;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            long key = key(cx + x, cz + z);
            if (changed.containsKey(key) && tick - changed.get(key) < FRESH) return;
        }
        var data = packet.getLightData();
        var now = mc.level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        int lowest = mc.level.getLightEngine().getMinLightSection(), index = 0;
        var mask = data.getBlockYMask();
        for (int bit = mask.nextSetBit(0); bit >= 0 && index < data.getBlockUpdates().size(); bit = mask.nextSetBit(bit + 1), index++) {
            int sectionY = lowest + bit;
            if (sectionY >= 0) return;
            DataLayer old = now.getDataLayerData(SectionPos.of(cx, sectionY, cz)), sent = new DataLayer(data.getBlockUpdates().get(index));
            int best = 0, at = -1;
            for (int i = 0; i < 4096; i++) {
                int x = i & 15, y = i >> 8, z = i >> 4 & 15, a = old == null ? 0 : old.get(x, y, z), b = sent.get(x, y, z);
                if (a != b && Math.max(a, b) > best) { best = Math.max(a, b); at = i; }
            }
            if (at < 0) continue;
            int x = (cx << 4) + (at & 15), y = (sectionY << 4) + (at >> 8), z = (cz << 4) + (at >> 4 & 15);
            if (!explained(x, y, z)) mark(cx, cz, y, y, 0, "hidden light changed at Y " + y);
        }
    }

    /** The brightest change is next to its source, so a visible one is close. */
    private boolean explained(int x, int y, int z) {
        for (int dx = -NEAR; dx <= NEAR; dx++) for (int dy = -NEAR; dy <= NEAR; dy++) for (int dz = -NEAR; dz <= NEAR; dz++)
            if (glows(mc.level.getBlockState(cursor.set(x + dx, y + dy, z + dz)))) return true;
        return false;
    }

    /** Gives light, or can by itself: ore that is touched, crystals and berries that grow. */
    private static boolean glows(BlockState state) {
        return state.getLightEmission() > 0 || state.getBlock() instanceof RedStoneOreBlock || state.getBlock() instanceof AmethystClusterBlock
            || state.is(Blocks.BUDDING_AMETHYST) || state.getBlock() instanceof CaveVines;
    }

    private static boolean redstone(BlockState state) { return state.isSignalSource() || state.getBlock() instanceof PistonBaseBlock; }
}
