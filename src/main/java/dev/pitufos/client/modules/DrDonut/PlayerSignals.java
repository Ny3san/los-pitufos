package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.mixin.ClientLevelAccessor;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.NumberSetting;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The server only runs the world around players, up to its simulation distance. Mobs that walk and blocks that change
 * farther away from us than that have another player near them, even one the server does not show.
 */
public final class PlayerSignals extends ChunkMarker {
    private static final int BORDER = 2, SETTLE = 60, QUIET = 40, CHECK = 10, CAP = 4;
    private static final int ACTIVE = 0, HIDDEN = 1;

    private static final class Score {
        double value;
        int at, y;
        /** What each mob or block has added, so that a single farm does not count for a crowd. */
        final Map<Object, Double> by = new HashMap<>();
    }

    private final NumberSetting threshold = add(new NumberSetting("Threshold", 6, 1, 30, 1).desc("How much has to happen in a chunk before it is marked."));
    private final NumberSetting memory = add(new NumberSetting("Memory", 30, 5, 120, 5).suffix("s").desc("How long old signs count."));
    private final NumberSetting margin = add(new NumberSetting("Extra Distance", 0, 0, 8, 1).whole().suffix(" chunks").desc("Raise it when chunks that you keep loaded yourself get marked."));

    private final Long2ObjectOpenHashMap<Score> scores = new Long2ObjectOpenHashMap<>();
    /** Chunks we kept running ourselves. What happens there may be left over from us. */
    private final LongOpenHashSet passed = new LongOpenHashSet();
    private final Long2IntOpenHashMap loaded = new Long2IntOpenHashMap();
    private int simulation = 5, quietUntil;

    public PlayerSignals() {
        super("Player Signals", "Marks far chunks where mobs move and blocks change, which needs a player near them. Works while you are above Y 0.", "Bases");
        addDisplay(new ColorSetting("Activity Color", "#85E58A"), new ColorSetting("Hidden Player Color", "#FF5555"));
    }

    @Override protected void reset() {
        scores.clear();
        passed.clear();
        loaded.clear();
        quietUntil = SETTLE;
    }

    @Override public void onTick() {
        super.onTick();
        if (mc.player == null || mc.level == null || tick % CHECK != 0) return;
        simulation = ((ClientLevelAccessor) mc.level).pitufos$simulationDistance();
        int px = mc.player.getBlockX() >> 4, pz = mc.player.getBlockZ() >> 4;
        for (int x = -simulation - 1; x <= simulation + 1; x++) for (int z = -simulation - 1; z <= simulation + 1; z++) passed.add(key(px + x, pz + z));
        for (var it = scores.long2ObjectEntrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Score score = entry.getValue();
            double now = decayed(score);
            int cx = x(entry.getLongKey()), cz = z(entry.getLongKey());
            if (now >= threshold.dbl()) mark(cx, cz, score.y, score.y, ACTIVE, "a player must be near");
            else if (now < 0.5) {
                it.remove();
                unmark(cx, cz);
            }
        }
    }

    private double decayed(Score score) { return score.value * Math.exp(-(tick - score.at) / (memory.dbl() * 20)); }

    @Override public boolean onPacket(Packet<?> packet) {
        if (mc.level == null || mc.player == null) return false;
        switch (packet) {
            case ClientboundPlayerPositionPacket p -> quietUntil = tick + QUIET;
            case ClientboundLevelChunkWithLightPacket p -> loaded.put(key(p.getX(), p.getZ()), tick);
            case ClientboundMoveEntityPacket p -> mob(p.getEntity(mc.level), p.hasPosition() ? 1 : 0.5);
            case ClientboundRotateHeadPacket p -> mob(p.getEntity(mc.level), 0.5);
            case ClientboundEntityPositionSyncPacket p -> mob(mc.level.getEntity(p.id()), 1);
            case ClientboundSetEntityDataPacket p -> mob(mc.level.getEntity(p.id()), 0.5);
            case ClientboundEntityEventPacket p -> mob(p.getEntity(mc.level), 1.5);
            case ClientboundSetEquipmentPacket p -> mob(mc.level.getEntity(p.getEntity()), 1);
            case ClientboundAddEntityPacket p -> {
                BlockPos at = BlockPos.containing(p.getX(), p.getY(), p.getZ());
                if (!BuiltInRegistries.ENTITY_TYPE.getKey(p.getType()).getPath().equals("player")) sign(at, p.getId(), 2);
            }
            case ClientboundDamageEventPacket p -> {
                Entity hurt = mc.level.getEntity(p.entityId());
                mob(hurt, 1.5);
                if (hurt != null && p.sourceCauseId() >= 0 && mc.level.getEntity(p.sourceCauseId()) == null) hidden(hurt.blockPosition(), "hidden attacker");
            }
            case ClientboundTakeItemEntityPacket p -> {
                Entity item = mc.level.getEntity(p.getItemId());
                if (item != null && mc.level.getEntity(p.getPlayerId()) == null) hidden(item.blockPosition(), "item picked up by nobody");
            }
            case ClientboundBlockUpdatePacket p -> block(p.getPos(), p.getBlockState());
            case ClientboundSectionBlocksUpdatePacket p -> p.runUpdates(this::block);
            case ClientboundBlockEventPacket p -> sign(p.getPos(), p.getPos(), 2);
            default -> {}
        }
        return false;
    }

    private void mob(Entity entity, double weight) {
        if (entity == null || entity instanceof Player || entity instanceof TamableAnimal pet && pet.isOwnedBy(mc.player)) return;
        if (entity.tickCount >= QUIET) sign(entity.blockPosition(), entity.getId(), weight);
    }

    private void block(BlockPos pos, BlockState state) {
        // these change by random ticks, which reach farther than mobs do
        var block = state.getBlock();
        if (block instanceof PointedDripstoneBlock || block instanceof VineBlock || block instanceof CaveVines
            || block instanceof GrowingPlantBlock || block instanceof BeehiveBlock) return;
        sign(pos, pos.immutable(), 2);
    }

    private void hidden(BlockPos pos, String why) {
        if (tick >= quietUntil) mark(pos.getX() >> 4, pos.getZ() >> 4, pos.getY(), pos.getY(), HIDDEN, why);
    }

    private void sign(BlockPos pos, Object source, double weight) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        long key = key(cx, cz);
        if (tick < quietUntil || pos.getY() < 0 || mc.player.getY() < 0 || away(mc.player, cx, cz) < simulation + BORDER + margin.intValue()
            || passed.contains(key)) return;
        if (loaded.containsKey(key) && tick - loaded.get(key) < SETTLE) return;
        for (Player other : mc.level.players()) {
            if (other != mc.player && away(other, cx, cz) <= simulation + 1) return; // a player we can see explains it
        }
        Score score = scores.computeIfAbsent(key, k -> new Score());
        score.value = decayed(score);
        score.at = tick;
        score.y = pos.getY();
        double before = score.by.getOrDefault(source, 0.0), add = Math.min(weight, CAP - before);
        if (add <= 0) return;
        score.by.put(source, before + add);
        score.value += add;
    }
}
