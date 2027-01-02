package dev.pitufos.client.modules.combat;

import dev.pitufos.client.modules.misc.AntiBot;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.mixin.MinecraftAccessor;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;

/** Checks behind "Combat rules (Grim)" in CLAUDE.md, shared by the combat modules. */
final class CombatRules {
    static final int NO_SLOT = -1;
    /** Ticks a player takes no damage after a hit. */
    static final int IMMUNE = 10;
    /** Ticks a position from the server is old by the time it is shown. */
    private static final int LATE = 2;
    private static final Minecraft mc = Minecraft.getInstance();

    // ---- time and chance

    /** Random wait in whole ticks; 0 ms is no wait at all. */
    static int ticks(RangeSetting ms) { return (ms.roll() + 49) / 50; }

    static int ticks(NumberSetting ms) { return (ms.intValue() + 49) / 50; }

    /** A random delay in milliseconds. The game acts once per tick, every 50 ms. */
    static RangeSetting ms(String name, int low, int high, int max) { return new RangeSetting(name, low, high, 0, max).suffix(" ms"); }

    /** How often something happens at all. */
    static NumberSetting chance() { return new NumberSetting("Chance", 100, 0, 100, 1).suffix("%"); }

    static final String LEGIT = "Legit", BLATANT = "Blatant";
    /** Degrees per tick of a head that turns like a hand moves the mouse. */
    static final float LEGIT_TURN = 40, FAST_TURN = 90;

    static ModeSetting style(String description) { return new ModeSetting("Mode", LEGIT, LEGIT, BLATANT).desc(description); }

    /** A bit different each time: two turns of the same size in a row are what Grim's DuplicateRotPlace looks for. */
    static float turn(float most) { return most * (float) ThreadLocalRandom.current().nextDouble(0.8, 1); }
    static float turn(ModeSetting style) { return turn(style.is(LEGIT) ? LEGIT_TURN : FAST_TURN); }

    static boolean roll(NumberSetting chance) { return ThreadLocalRandom.current().nextDouble(100) < chance.dbl(); }

    private static int ping(LocalClientPlayerEntity p) {
        var info = mc.getNetworkHandler().getOnlinePlayer(p.getUuid());
        return info == null ? 0 : Math.clamp(Math.round(info.getPing() / 50f), 0, 10);
    }

    /** Ticks from now until a click sent now counts on the server, as seen from the positions it sent, plus the ping. */
    static int late(LocalClientPlayerEntity p) { return LATE + ping(p); }

    // ---- the player

    static boolean playing(LocalClientPlayerEntity p) {
        return p != null && mc.world != null && mc.interactionManager != null && mc.screen == null && mc.focused && p.isAlive() && !p.isSpectator();
    }

    static boolean canAct(LocalClientPlayerEntity p) { return playing(p) && !p.hasItemInUse() && !Combo.busy(); }

    static boolean weapon(ItemStack held) { return held != null && (held.getItem() instanceof SwordItem || held.getItem() instanceof AxeItem); }

    /** First inventory slot from {@code from} to before {@code to} whose item is {@code wanted}, or NO_SLOT. 0 to 8 is the hotbar; empty slots are null. */
    static int find(LocalClientPlayerEntity p, int from, int to, Predicate<ItemStack> wanted) {
        for (int i = from; i < to; i++) if (wanted.test(p.inventory.getItem(i))) return i;
        return NO_SLOT;
    }

    /** The hotbar slot with a {@code wanted} item, the held one first. */
    static int findInHotbar(LocalClientPlayerEntity p, Predicate<ItemStack> wanted) {
        return wanted.test(p.inventory.getSelectedItem()) ? p.inventory.selectedSlot : find(p, 0, 9, wanted);
    }

    static int findInHotbar(LocalClientPlayerEntity p, Item item) { return findInHotbar(p, stack -> stack != null && stack.getItem() == item); }

    static boolean critPossible(LocalClientPlayerEntity p) {
        return !p.onGround && !p.isInWater() && !p.isClimbing() && !p.isRiding() && !p.abilities.flying;
    }

    /** False only on the way up: a hit there is no critical one, and waiting for the fall makes it one. */
    static boolean critOrGround(LocalClientPlayerEntity p) { return p.fallDistance > 0 || !critPossible(p); }

    // ---- the inventory

    /** {@code clickSlot} modes: the mouse, a shift click, and a number key over a slot. */
    static final int PICKUP = 0, SHIFT = 1, SWAP = 2;

    /** With the inventory open, or by {@code BLATANT} also with it closed while the player stands still. */
    static boolean canClickInventory(LocalClientPlayerEntity p, ModeSetting style) {
        return !Combo.busy() && (mc.screen instanceof SurvivalInventoryScreen || style.is(BLATANT) && canAct(p) && p.onGround
            && p.input.movementForward == 0 && p.input.movementSideways == 0 && Math.hypot(p.velocityX, p.velocityZ) < 0.01);
    }

    /** The number an inventory slot has in the player's menu. */
    static int menuSlot(int slot) { return slot < 9 ? slot + 36 : slot; }

    static void clickInventory(LocalClientPlayerEntity p, int menuSlot, int button, int how) {
        clicked = true;
        mc.interactionManager.clickSlot(p.playerMenu.networkId, menuSlot, button, how, p);
    }

    // ---- targets

    static boolean enemy(LocalClientPlayerEntity p, PlayerEntity other) {
        return other != p && other.isAlive() && !other.isSpectator() && !p.isInSameTeam(other) && !Friends.has(other) && !AntiBot.isBot(other);
    }

    /** A hit sent now deals damage: by the time it arrives, the immunity from the last one is over. */
    static boolean vulnerable(LocalClientPlayerEntity p, LivingEntity target) { return target.damagedTimer <= ping(p); }

    /** Updates the crosshair target now; the last pick is from a rendered frame, between two ticks. */
    static void pick() { mc.gameRenderer.pick(1); }

    /** The entity under the crosshair, in Minecraft's own reach, or null. */
    static Entity crosshairEntity() {
        pick();
        return mc.crosshairTarget == null ? null : mc.crosshairTarget.entity;
    }

    static PlayerEntity crosshairPlayer(LocalClientPlayerEntity p) {
        return crosshairEntity() instanceof PlayerEntity other && enemy(p, other) ? other : null;
    }

    /** The enemy closest to the crosshair, in sight and at most {@code degrees} off it; null when there is none. */
    static PlayerEntity aimed(LocalClientPlayerEntity p, double range, double degrees) {
        PlayerEntity best = null;
        for (PlayerEntity other : mc.world.players) {
            double off = off(p, other);
            if (off > degrees || other.squaredDistanceTo(p) > range * range || !enemy(p, other) || !p.canSee(other)) continue;
            degrees = off;
            best = other;
        }
        return best;
    }

    /** A module clicked in this tick; {@link SlotSwap#tick} clears it. */
    static boolean clicked;

    /** Until the tick ends the server counts a click as running, and a slot change then is one vanilla never sends. */
    static boolean canSwitchSlot() { return !clicked; }

    static void hit(LocalClientPlayerEntity p, Entity target) {
        clicked = true;
        while (mc.options.attackKey.consumeClick()) {} // one hit per tick
        p.swingArm(); // this version swings first
        mc.interactionManager.attackEntity(p, target);
    }

    // ---- geometry

    static Vec3d scale(Vec3d v, double by) { return new Vec3d(v.x * by, v.y * by, v.z * by); }

    static double flat(Vec3d v) { return Math.hypot(v.x, v.z); }

    static Vec3d center(Box box) { return new Vec3d((box.minX + box.maxX) / 2, (box.minY + box.maxY) / 2, (box.minZ + box.maxZ) / 2); }

    static Vec3d center(BlockPos pos) { return new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5); }

    static Box moved(Box box, Vec3d by) { return box.moved(by.x, by.y, by.z); }

    static Box box(BlockPos pos) { return new Box(pos, pos.add(1, 1, 1)); }

    static Vec3d direction(double pitch, double yaw) {
        double up = Math.toRadians(-pitch), side = Math.toRadians(yaw);
        return new Vec3d(-Math.sin(side) * Math.cos(up), Math.sin(up), Math.cos(side) * Math.cos(up));
    }

    /** Where the camera looks. The game's own look vector is a tick behind it. */
    static Vec3d look(LocalClientPlayerEntity p) { return direction(p.pitch, p.yaw); }

    /** Degrees between the camera and {@code point}. */
    static double angle(LocalClientPlayerEntity p, Vec3d point) {
        return Math.toDegrees(Math.acos(Math.clamp(look(p).dot(point.subtract(p.getEyePosition(1)).normalize()), -1, 1)));
    }

    /** Degrees between the camera and the closest part of {@code other}. */
    static double off(LocalClientPlayerEntity p, Entity other) { return angle(p, nearLine(p.getEyePosition(1), look(p), other.getShape())); }

    /** Degrees to the side between the camera and {@code point}. */
    static double yawOff(LocalClientPlayerEntity p, Vec3d point) {
        return Math.abs(MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(point.z - p.z, point.x - p.x)) - 90 - p.yaw));
    }

    /** The point of {@code box} next to the line from {@code eye} along {@code look}, so any part of a body counts as looked at. */
    static Vec3d nearLine(Vec3d eye, Vec3d look, Box box) {
        Vec3d at = eye.add(scale(look, eye.distanceTo(center(box))));
        return new Vec3d(Math.clamp(at.x, box.minX, box.maxX), Math.clamp(at.y, box.minY, box.maxY), Math.clamp(at.z, box.minZ, box.maxZ));
    }

    /** The first block on the way that can be clicked, or with {@code solid} the first one that stops a player or a throw; null when there is none. */
    static HitResult ray(Vec3d from, Vec3d to, boolean solid) { return mc.world.rayTrace(from, to, false, solid, false); }

    // ---- blocks and items

    /** Where the next step on the ground goes, by the speed that is left and the keys held right now; a start or a turn counts from its first tick. */
    static Vec3d nextStep(LocalClientPlayerEntity p) {
        var keys = mc.options;
        double ahead = (keys.forwardKey.isPressed() ? 1 : 0) - (keys.backKey.isPressed() ? 1 : 0), left = (keys.leftKey.isPressed() ? 1 : 0) - (keys.rightKey.isPressed() ? 1 : 0);
        double push = p.getSpeed() * 0.98 / Math.max(1, Math.hypot(ahead, left)), yaw = Math.toRadians(p.yaw);
        return new Vec3d(p.velocityX + (left * Math.cos(yaw) - ahead * Math.sin(yaw)) * push, 0, p.velocityZ + (ahead * Math.cos(yaw) + left * Math.sin(yaw)) * push);
    }

    /** The next step brings the player more than {@code over} blocks past the last block they stand on. */
    static boolean edge(LocalClientPlayerEntity p, double over) {
        double inset = 0.3 - over;
        Vec3d step = nextStep(p);
        return mc.world.getCollisions(p, p.getShape().moved(step.x, -0.5, step.z).grown(-inset, 0, -inset)).isEmpty();
    }

    /** A block at {@code pos} would touch the player now or within the next two ticks. One below the feet does not. */
    static boolean inPath(Box box, double motionX, double motionZ, BlockPos pos) {
        return pos.getY() + 1 > box.minY && box.expanded(motionX * 2, 0, motionZ * 2).grown(0.05, 0.05, 0.05).intersects(box(pos));
    }

    /** Where a click on {@code hit} puts the block in {@code slot}; null when it cannot or must not go there. */
    static BlockPos spot(LocalClientPlayerEntity p, int slot, HitResult hit) {
        ItemStack stack = p.inventory.getItem(slot);
        if (hit == null || hit.type != HitResult.Type.BLOCK || stack == null || !(stack.getItem() instanceof BlockItem item)) return null;
        BlockPos clicked = hit.getPos();
        Block block = mc.world.getBlockState(clicked).getBlock();
        // These react to the click instead of taking a block.
        if (!p.isSneaking() && (block.hasBlockEntity() || block == Blocks.CRAFTING_TABLE || block == Blocks.ANVIL || block == Blocks.BED)) return null;
        BlockPos pos = block.canBeReplaced(mc.world, clicked) ? clicked : clicked.offset(hit.face);
        return p.canUseItemOn(pos, hit.face, stack) && mc.world.canPlace(item.getBlock(), pos, false, hit.face, null, stack)
            && !inPath(p.getShape(), p.velocityX, p.velocityZ, pos) ? pos : null;
    }

    /** Point next to {@code pos}, on a neighbor, whose click puts the block in {@code slot} there, in reach and with no block or entity in the way; null when there is none. */
    static Vec3d clearPoint(LocalClientPlayerEntity p, int slot, BlockPos pos) {
        Vec3d eye = p.getEyePosition(1);
        for (Direction side : Direction.values()) for (int u = -1; u <= 1; u++) for (int v = -1; v <= 1; v++) {
            Direction.Axis axis = side.getAxis();
            Vec3d point = center(pos).add(side.getOffsetX() * 0.51, side.getOffsetY() * 0.51, side.getOffsetZ() * 0.51)
                .add(axis == Direction.Axis.X ? 0 : u * 0.4, axis == Direction.Axis.Y ? 0 : (axis == Direction.Axis.X ? u : v) * 0.4,
                    axis == Direction.Axis.Z ? 0 : v * 0.4);
            HitResult hit = ray(eye, point, false);
            if (hit != null && eye.distanceTo(hit.facePos) <= mc.interactionManager.getReach() && pos.equals(spot(p, slot, hit)) && free(p, eye, hit.facePos)) return point;
        }
        return null;
    }

    /** No entity on the way. */
    private static boolean free(LocalClientPlayerEntity p, Vec3d from, Vec3d to) {
        for (Entity e : mc.world.getEntities(p, new Box(from.x, from.y, from.z, to.x, to.y, to.z))) {
            double margin = e.getPickRadius();
            if (e.hasCollision() && e.getShape().grown(margin, margin, margin).clip(from, to) != null) return false;
        }
        return true;
    }

    /** Puts the block in {@code slot} at {@code pos}. With {@code aim} it first turns there silently, else the player has to aim. */
    static boolean place(LocalClientPlayerEntity p, SlotSwap swap, int slot, BlockPos pos, boolean aim) {
        pick();
        return pos.equals(spot(p, slot, mc.crosshairTarget)) ? click(p, swap, slot) : aim && placeAt(p, swap, slot, pos, clearPoint(p, slot, pos), FAST_TURN);
    }

    /** Turns silently to {@code point}, from {@link #clearPoint} or null, at most {@code turn} degrees, and puts the block at {@code pos} once it looks there. */
    static boolean placeAt(LocalClientPlayerEntity p, SlotSwap swap, int slot, BlockPos pos, Vec3d point, float turn) {
        if (point == null) return false;
        Rotations.silent(p, point, turn);
        pick();
        return pos.equals(spot(p, slot, mc.crosshairTarget)) && click(p, swap, slot);
    }

    /** Clicks the block under the crosshair with {@code slot}. */
    private static boolean click(LocalClientPlayerEntity p, SlotSwap swap, int slot) {
        swap.to(p, slot);
        HitResult hit = mc.crosshairTarget;
        ItemStack held = p.inventory.getSelectedItem();
        clicked = true;
        boolean used = mc.interactionManager.useBlock(p, mc.world, held, hit.getPos(), hit.face, hit.facePos);
        if (used) p.swingArm();
        if (held.size == 0) p.inventory.items[p.inventory.selectedSlot] = null;
        while (mc.options.useKey.consumeClick()) {} // nor a press of this tick, with the slot the module selected
        MinecraftAccessor client = (MinecraftAccessor) mc;
        client.pitufos$useCooldown(Math.max(client.pitufos$useCooldown(), 2)); // a held use button must not click again
        return used;
    }

    /**
     * Uses the held item in the air. The packet has no rotation in this version: the server takes the one of the last movement
     * packet, so ask for a silent rotation one tick before.
     */
    static void useHeld(LocalClientPlayerEntity p) {
        ItemStack held = p.inventory.getSelectedItem();
        if (held == null) return;
        clicked = true;
        Rotations.applyPick();
        try {
            mc.interactionManager.useItem(p, mc.world, held);
        } finally {
            Rotations.restore();
        }
    }

    private CombatRules() {}
}
