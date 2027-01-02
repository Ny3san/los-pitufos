package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.LiquidBlock;
import net.minecraft.block.material.Material;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;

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
    private final HeaderSetting hBucket = add(new HeaderSetting("Bucket"));
    { addDelay(50, 100, "Random time before each source."); }
    private final ModeSetting how = add(SlotSwap.mode("Swap", "Normal"));
    private final BoolSetting cobweb = add(new BoolSetting("Fallback to Cobweb", true).desc("Without an empty bucket, puts a cobweb into the source."));
    private final BoolSetting interact = add(new BoolSetting("Interact", true).desc("Off: only takes the bucket in hand. You click."));
    { addSwapBack(0, 0); }
    private final NumberSetting fov = add(new NumberSetting("Silent Aim FOV", 180, 5, 180, 5).suffix("°")
        .desc("Farthest turn of Silent Aim to the side, away from your camera."));
    { addExtras(); }
    private final BoolSetting keepOwn = add(new BoolSetting("Keep Own", true).desc("Leaves what you poured out yourself."));

    /** Where the player poured. */
    private final Set<BlockPos> own = new HashSet<>();
    private BlockPos seen;
    private int wait;

    public AutoDrain() {
        super("AutoDrain", "Look at a water or lava source: scoops it with an empty bucket.", "UHC", false);
        fov.visibleWhen(() -> mode.is(SILENT_AIM));
    }

    @Override
    public boolean onUseBlock(ItemStack held, HitResult hit) {
        if (held != null && (held.getItem() == Items.WATER_BUCKET || held.getItem() == Items.LAVA_BUCKET)) own.add(hit.getPos().offset(hit.face));
        return false;
    }

    @Override
    public void onPreTick() {
        if (mc.world == null) own.clear();
        super.onPreTick();
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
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
        int slot = CombatRules.findInHotbar(p, Items.BUCKET);
        boolean web = slot == CombatRules.NO_SLOT && cobweb.on();
        if (web) slot = AutoCobweb.web(p);
        if (slot == CombatRules.NO_SLOT) return;
        boolean turns = interact.on() && !web && mode.is(SILENT_AIM);
        if (turns && !Rotations.silent(p, CombatRules.center(pos))) return;
        if (web && interact.on() ? how.is(SlotSwap.NONE) && slot != p.inventory.selectedSlot : !swap.to(p, slot, how)) return;
        wait = STALL_TICKS;
        if (!interact.on()) swap.forget(); // the player clicks, so the bucket stays
        else if (turns) begin(1);
        else {
            if (!web) CombatRules.useHeld(p);
            else if (!CombatRules.place(p, swap, slot, pos, true) && Rotations.turning) wait = 0;
            if (how.is(SlotSwap.SILENT)) swap.back(p);
        }
    }

    /** Silent Aim: the server knows the rotation now. */
    @Override
    void step(LocalClientPlayerEntity p) {
        CombatRules.useHeld(p);
        if (how.is(SlotSwap.SILENT)) swap.back(p);
        end("scooped");
    }

    /** The source to scoop now, or null. */
    private BlockPos source(LocalClientPlayerEntity p) {
        Vec3d eye = p.getEyePosition(1);
        double least = mc.interactionManager.getReach();
        if (mode.is(LEGIT)) {
            HitResult hit = mc.world.rayTrace(eye, eye.add(CombatRules.scale(CombatRules.look(p), least)), true);
            return hit != null && drains(hit.getPos()) ? hit.getPos() : null;
        }
        BlockPos best = null, at = new BlockPos(eye);
        int reach = (int) Math.ceil(least);
        for (BlockPos pos : BlockPos.iterateRegion(at.add(-reach, -reach, -reach), at.add(reach, reach, reach))) {
            Vec3d center = CombatRules.center(pos);
            double distance = center.distanceTo(eye);
            if (distance >= least || !drains(pos) || CombatRules.yawOff(p, center) > fov.dbl()) continue;
            HitResult hit = mc.world.rayTrace(eye, center, true);
            if (hit == null || !hit.getPos().equals(pos)) continue;
            least = distance;
            best = pos;
        }
        return best;
    }

    private boolean drains(BlockPos pos) {
        var state = mc.world.getBlockState(pos);
        if (!(state.getBlock() instanceof LiquidBlock liquid) || state.get(LiquidBlock.LEVEL) != 0) {
            own.remove(pos);
            return false;
        }
        return (liquid.getMaterial() == Material.LAVA ? lava : water).on() && !(keepOwn.on() && own.contains(pos));
    }
}
