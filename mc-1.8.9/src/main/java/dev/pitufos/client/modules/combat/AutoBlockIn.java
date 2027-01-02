package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** One key: walls two blocks high around the player and a roof, one block per tick at most. */
public final class AutoBlockIn extends Combo {
    private static final int TICKS = 200;
    /** From the eyes at the top of a jump down to the top of the walls. */
    private static final double ABOVE = 0.87;

    private final ModeSetting style = add(CombatRules.style("Legit: turns the head step by step from block to block. Blatant: turns at once."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How often a block is placed at the first try. Else it tries again one tick later."));
    { addDelay(0, 50, "Random time before each block."); }
    private final BoolSetting roof = add(new BoolSetting("Roof", true).desc("Also closes the top. It jumps once to reach it."));
    { addSwapBack(0, 0); }

    /** The columns the player stands in. */
    private int x1, x2, z1, z2, y, wait;

    public AutoBlockIn() { super("AutoBlockIn", "One key to close yourself in with blocks.", "BedWars", true); }

    @Override
    void watch(LocalClientPlayerEntity p) {
        if (Scaffold.blocks(p) == CombatRules.NO_SLOT) {
            fail("no blocks in your hotbar");
            return;
        }
        // a wall next to the player keeps the distance CombatRules.inPath asks for
        Box box = p.getShape().grown(0.06, 0, 0.06);
        BlockPos low = new BlockPos(box.minX, box.minY + 0.01, box.minZ), high = new BlockPos(box.maxX, box.minY, box.maxZ);
        x1 = low.getX();
        z1 = low.getZ();
        x2 = high.getX();
        z2 = high.getZ();
        y = low.getY();
        wait = 0;
        begin(TICKS);
        step(p);
    }

    /** Around the player in a circle: from one block to the next the head turns the least. */
    private List<BlockPos> ring(int height) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = x1; x <= x2; x++) {
            out.add(new BlockPos(x, height, z1 - 1));
            out.add(new BlockPos(x, height, z2 + 1));
        }
        for (int z = z1; z <= z2; z++) {
            out.add(new BlockPos(x1 - 1, height, z));
            out.add(new BlockPos(x2 + 1, height, z));
        }
        double x = (x1 + x2) / 2.0, z = (z1 + z2) / 2.0;
        out.sort(Comparator.comparingDouble(pos -> Math.atan2(pos.getZ() - z, pos.getX() - x)));
        return out;
    }

    @Override
    void step(LocalClientPlayerEntity p) {
        if (p.x < x1 || p.x > x2 + 1 || p.z < z1 || p.z > z2 + 1 || p.y < y - 0.5) {
            end("the player left");
            return;
        }
        if (wait-- > 0 || !CombatRules.roll(chance)) return;
        List<BlockPos> walls = ring(y);
        walls.addAll(ring(y + 1));
        if (!closed(p, walls)) return;
        List<BlockPos> top = new ArrayList<>();
        if (roof.on()) for (BlockPos pos : BlockPos.iterateRegion(new BlockPos(x1, y + 2, z1), new BlockPos(x2, y + 2, z2))) top.add(pos);
        top.removeIf(pos -> !Scaffold.open(pos));
        if (top.isEmpty()) {
            end("closed");
            return;
        }
        if (put(p, top)) return;
        // Each block of the roof needs one next to it to hold on to. That one goes on top of a wall, which only a jump brings into sight.
        for (BlockPos next : top) {
            List<BlockPos> hold = ring(y + 2);
            hold.removeIf(pos -> Math.abs(pos.getX() - next.getX()) + Math.abs(pos.getZ() - next.getZ()) != 1);
            if (!hold.stream().allMatch(Scaffold::open)) continue;
            if (put(p, hold)) return;
            // a jump is shorter than a turn: the head looks on the ground already where the top of the wall is from up there
            BlockPos first = hold.get(0);
            Vec3d eye = p.getEyePosition(1);
            boolean there = Rotations.silent(p, new Vec3d(first.getX() + 0.5, eye.y - ABOVE, first.getZ() + 0.5), CombatRules.turn(style));
            Rotations.turning = false;
            if (there && p.onGround) KeyTaps.jump = 1;
            return;
        }
    }

    /** True when all of them are there; else it places one. */
    private boolean closed(LocalClientPlayerEntity p, List<BlockPos> cells) {
        if (cells.stream().noneMatch(Scaffold::open)) return true;
        put(p, cells);
        return false;
    }

    private boolean put(LocalClientPlayerEntity p, List<BlockPos> cells) {
        int slot = Scaffold.blocks(p);
        if (slot == CombatRules.NO_SLOT) {
            fail("no blocks left");
            return true;
        }
        var random = ThreadLocalRandom.current();
        for (BlockPos pos : cells) {
            if (!Scaffold.open(pos)) continue;
            Vec3d point = CombatRules.clearPoint(p, slot, pos);
            if (point == null) continue;
            point = point.add(random.nextDouble(-0.05, 0.05), 0, random.nextDouble(-0.05, 0.05)); // the walls are 90 degrees apart, the turns should not be
            if (CombatRules.placeAt(p, swap, slot, pos, point, CombatRules.turn(style))) wait = CombatRules.ticks(delay); // else still turning
            return true;
        }
        return false;
    }
}
