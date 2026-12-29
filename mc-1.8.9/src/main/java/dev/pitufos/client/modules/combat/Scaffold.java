package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;

/**
 * Puts blocks under the player. The head looks back and down at the side of the last block, as a player who bridges does, so every
 * click is one the game itself allows. It walks backwards there, so there is no sprint.
 */
public final class Scaffold extends Module {
    { addBindMode(); }
    private final NumberSetting chance = add(CombatRules.chance().desc("How often a block is placed at the first try. Else it tries again one tick later."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 0, 0, 500).desc("Random time before each block."));
    private final ModeSetting how = add(SlotSwap.mode("Swap", "Normal", "Normal"));
    private final BoolSetting keepHeight = add(new BoolSetting("Keep Height", true).desc("Jumping while you walk does not raise the bridge. Jump on the spot to build up."));
    private final BoolSetting sneak = add(new BoolSetting("Sneak At Edge", true).desc("Sneaks instead of falling when no block can be placed in time."));
    private final SlotSwap swap = new SlotSwap();
    /** Height of the blocks the player walks on. */
    private int level = Integer.MAX_VALUE, wait;
    /** Degrees the head is off, new for each block: Grim's DuplicateRotPlace looks for turns of the same size. */
    private double sway;

    public Scaffold() { super("Scaffold", "Puts blocks under you while you walk. Your camera stays still.", Category.COMBAT, "BedWars"); }

    @Override public void onEnable() { level = Integer.MAX_VALUE; }

    @Override
    public void onDisable() {
        if (mc.player != null) swap.back(mc.player); else swap.forget();
    }

    /** Hotbar slot with full blocks to build with, the held one first and obsidian last: that is for the bed. */
    static int blocks(LocalClientPlayerEntity p) {
        if (builds(p.inventory.getSelectedItem())) return p.inventory.selectedSlot;
        int slot = CombatRules.find(p, 0, 9, stack -> builds(stack) && ((BlockItem) stack.getItem()).getBlock() != Blocks.OBSIDIAN);
        return slot != CombatRules.NO_SLOT ? slot : CombatRules.find(p, 0, 9, Scaffold::builds);
    }

    private static boolean builds(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof BlockItem item)) return false;
        var block = item.getBlock();
        return block.isCube() && !block.hasBlockEntity() && !(block instanceof FallingBlock) && block != Blocks.TNT && block != Blocks.CRAFTING_TABLE;
    }

    static boolean open(BlockPos pos) { return mc.world.getBlockState(pos).getBlock().canBeReplaced(mc.world, pos); }

    /** Where the pressed keys lead, one block long; null without any. */
    private static Vec3d walking(LocalClientPlayerEntity p) {
        int forward = key(mc.options.forwardKey.isPressed()) - key(mc.options.backKey.isPressed());
        int left = key(mc.options.leftKey.isPressed()) - key(mc.options.rightKey.isPressed());
        return forward == 0 && left == 0 ? null : CombatRules.direction(0, p.yaw - Math.toDegrees(Math.atan2(left, forward)));
    }

    private static int key(boolean down) { return down ? 1 : 0; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (p == null) swap.forget();
        if (wait > 0) wait--;
        if (!CombatRules.canAct(p) || p.abilities.flying || p.isRiding()) return;
        Vec3d walk = walking(p);
        BlockPos feet = new BlockPos(p.x, p.y, p.z);
        if (p.onGround) level = feet.getY() - 1;
        int y = keepHeight.on() && walk != null ? Math.min(level, feet.getY() - 1) : feet.getY() - 1;
        BlockPos under = new BlockPos(feet.getX(), y, feet.getZ());
        int slot = how.is(SlotSwap.NONE) && !builds(p.getItemInHand()) ? CombatRules.NO_SLOT : blocks(p);
        Vec3d ahead = walk != null ? walk : CombatRules.direction(0, p.yaw);
        Vec3d back = CombatRules.direction(0, Math.toDegrees(Math.atan2(ahead.x, -ahead.z)) + sway);
        boolean placed = slot != CombatRules.NO_SLOT && wait == 0 && open(under) && CombatRules.roll(chance) && bridge(p, slot, under, back);
        if (!placed && slot != CombatRules.NO_SLOT && walk != null && (open(under) || open(new BlockPos(p.x + walk.x, y, p.z + walk.z))))
            Rotations.silent(p, p.getEyePosition(1).add(back.x * 0.2, -2.1, back.z * 0.2), CombatRules.turn(CombatRules.FAST_TURN)); // ready for the next one
        if (sneak.on() && p.onGround && walk != null && !mc.options.jumpKey.isPressed() && CombatRules.edge(p, 0.25)) KeyTaps.sneak = 2;
    }

    private boolean bridge(LocalClientPlayerEntity p, int slot, BlockPos under, Vec3d back) {
        if (put(p, slot, under, back)) return true;
        for (Direction side : Direction.values()) if (!open(under.offset(side))) return false; // only not in sight yet
        // over a corner: first a block that connects
        for (Direction side : Direction.values()) if (side.getAxis() != Direction.Axis.Y && put(p, slot, under.offset(side), back)) return true;
        return false;
    }

    private boolean put(LocalClientPlayerEntity p, int slot, BlockPos pos, Vec3d back) {
        Vec3d point = point(p, slot, pos, back);
        if (point == null) return false;
        boolean placed = CombatRules.placeAt(p, swap, slot, pos, point, CombatRules.turn(CombatRules.FAST_TURN));
        if (placed) {
            wait = CombatRules.ticks(delay);
            sway = ThreadLocalRandom.current().nextDouble(-2, 2);
        }
        if (how.is(SlotSwap.SILENT)) swap.back(p);
        return placed;
    }

    /** The point straight {@code back} (or down) from the eyes whose click puts a block at {@code pos}; null when the game would not allow it. */
    private static Vec3d point(LocalClientPlayerEntity p, int slot, BlockPos pos, Vec3d back) {
        Vec3d eye = p.getEyePosition(1);
        for (Direction side : Direction.values()) {
            if (side == Direction.UP || open(pos.offset(side))) continue;
            Vec3d point;
            if (side == Direction.DOWN) point = new Vec3d(Math.clamp(eye.x + back.x * 0.15, pos.getX() + 0.1, pos.getX() + 0.9), pos.getY() - 0.01, Math.clamp(eye.z + back.z * 0.15, pos.getZ() + 0.1, pos.getZ() + 0.9));
            else {
                boolean x = side.getAxis() == Direction.Axis.X;
                double face = (x ? pos.getX() + side.getOffsetX() * 0.51 : pos.getZ() + side.getOffsetZ() * 0.51) + 0.5;
                double way = (face - (x ? eye.x : eye.z)) / (x ? back.x : back.z);
                if (!(way > 0.01 && way < 4)) continue; // also NaN
                double along = x ? eye.z + back.z * way - pos.getZ() : eye.x + back.x * way - pos.getX();
                if (along < 0.02 || along > 0.98) continue;
                point = new Vec3d(x ? face : pos.getX() + along, pos.getY() + 0.5, x ? pos.getZ() + along : face);
            }
            HitResult hit = CombatRules.ray(eye, point, false);
            if (hit != null && eye.distanceTo(hit.facePos) <= mc.interactionManager.getReach() && pos.equals(CombatRules.spot(p, slot, hit))) return point;
        }
        return null;
    }
}
