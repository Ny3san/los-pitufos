package dev.pitufos.client.modules.combat;

import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Scoops up the water or lava source under the crosshair, or the closest one with Silent Aim. */
public final class AutoDrain extends Combo {
    /** Longest wait for the server after a click, before the same source is tried again. */
    private static final int STALL_TICKS = 10;

    private static final String LEGIT = "Legit", SILENT_AIM = "Silent Aim";

    { addBindMode(); }

    private final ModeSetting mode = add(new ModeSetting("Mode", LEGIT, LEGIT, SILENT_AIM)
        .desc("Legit: the source you look at. Silent Aim: turns to the closest one in reach without moving your camera."));

    private final HeaderSetting hLiquid = add(new HeaderSetting("Liquid"));
    private final BoolSetting water = add(new BoolSetting("Water", true).desc("Scoops water."));
    private final BoolSetting lava = add(new BoolSetting("Lava", true).desc("Scoops lava."));
    private final BoolSetting waterlogged = add(new BoolSetting("Waterlogged", true).desc("Scoops the water inside stairs, fences and other blocks."));

    private final HeaderSetting hBucket = add(new HeaderSetting("Bucket"));

    { addDelay(50, 100, "Random time before each source."); }

    private final ModeSetting how = add(SlotSwap.mode("Swap", "Normal"));
    private final BoolSetting cobweb = add(new BoolSetting("Fallback to Cobweb", true).desc("Without an empty bucket, puts a cobweb into the source."));
    private final BoolSetting interact = add(new BoolSetting("Interact", true).desc("Off: only takes the bucket in hand. You click."));

    { addSwapBack(); }

    private final NumberSetting fov = add(new NumberSetting("Silent Aim FOV", 180, 5, 180, 5).suffix("°")
        .desc("Farthest turn of Silent Aim to the side, away from your camera."));

    { addExtras(); }

    private final BoolSetting keepOwn = add(new BoolSetting("Keep Own", true).desc("Leaves what you poured out yourself."));

    /** Where the player poured. */
    private final LongSet own = new LongOpenHashSet();
    private BlockPos seen;
    private int wait;

    public AutoDrain() {
        super("AutoDrain", "Look at a water or lava source: scoops it with an empty bucket.", "UHC", false);
        fov.visibleWhen(() -> mode.is(SILENT_AIM));
        Layers.onRelease(Layers.Layer.WORLD, own::clear);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack held = player.getItemInHand(hand);
            if (isEnabled() && level.isClientSide() && player == mc.player && (held.is(Items.WATER_BUCKET) || held.is(Items.LAVA_BUCKET))) {
                BlockHitResult hit = look(mc.player, ClipContext.Fluid.NONE);
                own.add(hit.getBlockPos().asLong()); // into the block itself, as in stairs, or in front of it
                own.add(hit.getBlockPos().relative(hit.getDirection()).asLong());
            }
            return InteractionResult.PASS;
        });
    }

    private static BlockHitResult look(LocalPlayer p, ClipContext.Fluid fluid) {
        Vec3 eye = p.getEyePosition();
        return mc.level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(p.blockInteractionRange())), ClipContext.Block.OUTLINE, fluid, p));
    }

    @Override
    void watch(LocalPlayer p) {
        BlockPos pos = source(p);
        if (pos == null) {
            seen = null;
            return;
        }
        if (!pos.equals(seen)) {
            seen = pos;
            wait = CombatRules.ticks(delay);
        }
        if (wait-- > 0) return;
        int slot = AnchorMacro.findInHotbar(p, Items.BUCKET);
        boolean web = slot == AnchorMacro.NO_SLOT && cobweb.on();
        if (web) slot = AnchorMacro.findInHotbar(p, Items.COBWEB);
        if (slot == AnchorMacro.NO_SLOT || !web && interact.on() && mode.is(SILENT_AIM) && !Rotations.silent(p, Vec3.atCenterOf(pos)) 
            || (web && interact.on() ? how.is(SlotSwap.NONE) && slot != p.getInventory().getSelectedSlot() : !swap.to(p, slot, how))) return;
        wait = STALL_TICKS;
        if (!interact.on()) {
            swap.forget(); // the player clicks, so the bucket stays
            return;
        }
        if (!web) CombatRules.useHeld(p);
        else if (!CombatRules.place(p, swap, slot, pos, true) && Rotations.turning) wait = 0;
        if (how.is(SlotSwap.SILENT)) swap.back(p);
    }

    /** The source to scoop now, or null. */
    private BlockPos source(LocalPlayer p) {
        if (mode.is(LEGIT)) {
            BlockHitResult hit = look(p, ClipContext.Fluid.SOURCE_ONLY);
            return hit.getType() == HitResult.Type.BLOCK && drains(hit.getBlockPos()) ? hit.getBlockPos() : null;
        }
        Vec3 eye = p.getEyePosition();
        BlockPos best = null;
        double least = p.blockInteractionRange();
        int reach = (int) Math.ceil(least);
        BlockPos at = BlockPos.containing(eye);
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-reach, -reach, -reach), at.offset(reach, reach, reach))) {
            Vec3 center = Vec3.atCenterOf(pos);
            double distance = center.distanceTo(eye);
            if (distance >= least || !drains(pos) || CombatRules.yawOff(p, center) > fov.dbl()
                || !mc.level.clip(new ClipContext(eye, center, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, p)).getBlockPos().equals(pos)) continue;
            least = distance;
            best = pos.immutable();
        }
        return best;
    }

    private boolean drains(BlockPos pos) {
        FluidState fluid = mc.level.getFluidState(pos);
        if (!fluid.isSource()) {
            own.remove(pos.asLong());
            return false;
        }
        var block = mc.level.getBlockState(pos).getBlock();
        BoolSetting wanted = fluid.is(FluidTags.LAVA) ? lava : block instanceof LiquidBlock ? water : waterlogged;
        return wanted.on() && block instanceof BucketPickup && !(keepOwn.on() && own.contains(pos.asLong()));
    }

    @Override void step(LocalPlayer p) {}
}
