package dev.pitufos.client.modules.combat;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.AntiBot;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.*;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * While falling next to another player, swaps to a hotbar mace and smashes in the same tick.
 * With Trigger off it only pulls the mace out, and switches back after landing.
 */
public class AutoMace extends Module {
    private static final String CHANCE = "Chance", HOLD_KEY = "Hold Key";
    /** Fall from which Scale With Fall gives the whole chance. */
    private static final double FULL_FALL = 10;
    /** Diving faster than this, the server counts the fall of a gliding player. */
    private static final double DIVE = -0.5;
    /** Longest immunity after a hit; a second smash in it would be wasted. */
    private static final int REST_TICKS = 10;

    { addBindMode(); }

    private final NumberSetting range = add(new NumberSetting("Horizontal Target Dist", 5.0, 1.0, 12.0, 0.5).suffix(" blocks")
        .desc("Only with a player this close to the side, however far below."));
    private final NumberSetting minHeight = add(new NumberSetting("Min Fall Distance", 2.0, 1.5, 60.0, 0.5).suffix(" blocks")
        .desc("Only after you have fallen this far."));
    private final BoolSetting stunSlam = add(new BoolSetting("Stun Slam", true)
        .desc("Breaks a raised shield with an axe and smashes in the next tick. Off: does not hit a raised shield."));
    private final ModeSetting stunMode = add(new ModeSetting("Stun Slam Mode", CHANCE, CHANCE, HOLD_KEY)
        .desc("Chance: rolls once per fall. Hold Key: only while you hold Stun Slam Bind."));
    private final KeybindSetting stunBind = add(new KeybindSetting("Stun Slam Bind", -1, this, () -> {}));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of your falls stun a shield."));
    private final BoolSetting scale = add(new BoolSetting("Scale With Fall", false).desc("The chance grows with the fall and is whole from 10 blocks on."));
    private final NumberSetting stunMinFall = add(new NumberSetting("Stun Min Fall", 0, 0, 60, 0.5).suffix(" blocks")
        .desc("Stuns only after you have fallen this far. 0: from Min Fall Distance on."));
    private final BoolSetting breachCheck = add(new BoolSetting("Breach Check", true)
        .desc("Takes the mace that deals the most to that player: Breach against armor, Density after a long fall. Off: always the most Density."));
    private final BoolSetting trigger = add(new BoolSetting("Trigger", true)
        .desc("Hits by itself, in the tick of the swap. Off: only pulls out the mace, and goes back after you land."));
    private final BoolSetting silentAim = add(new BoolSetting("Silent Aim", true)
        .desc("Turns to the closest player without moving your camera. Off: hits the player you aim at."));
    private final NumberSetting maxYaw = add(new NumberSetting("Max Yaw", 140, 5, 180, 5).suffix("°")
        .desc("Farthest turn of Silent Aim to the side, away from your camera."));
    private final BoolSetting takeoff = add(new BoolSetting("Takeoff Elytra", true)
        .desc("When you dive at a player with an elytra, puts on the chestplate from your hotbar: a gliding player cannot smash."));
    private final BoolSetting switchBack = add(new BoolSetting("Swap Back", true).desc("Returns to the previous slot after the hit."));
    private final RangeSetting backDelay = add(CombatRules.ms("Swap Back Delay", 20, 70, 2000).desc("Random time before the slot goes back."));

    { addExtras(); }

    private final BoolSetting spearReach = add(new BoolSetting("Spear Reach", false)
        .desc("Falls with a spear from your hotbar in hand and swaps to the mace for the hit: the game still counts the reach of the spear, 4.5 blocks instead of 3."));
    private final BoolSetting onlyBelow = add(new BoolSetting("Only Below", false).desc("Only trigger when the player is below you."));
    private final BoolSetting ignoreTeam = add(new BoolSetting("Ignore Teammates", true));
    private final BoolSetting ignoreCreative = add(new BoolSetting("Ignore Creative", true));

    /** {@code MaceItem.canSmashAttack}: at or below this fall a mace hits like any weapon. */
    static final double SMASH_FALL = 1.5;

    private int previousSlot = -1;
    private int landedTicks, waitTicks, rest, tick, backAt;
    /** Chance of Stun Slam: what this fall rolled. */
    private double stunRoll;
    private final SlotSwap swap = new SlotSwap();
    private boolean aimed;

    public AutoMace() {
        super("AutoMace", "Smashes the player below you while you fall, and stuns a shield with an axe first.", Category.COMBAT, "Spear x Mace");
        backDelay.visibleWhen(switchBack::on);
        stunMode.visibleWhen(stunSlam::on);
        stunBind.visibleWhen(() -> stunSlam.on() && stunMode.is(HOLD_KEY));
        chance.visibleWhen(() -> stunSlam.on() && stunMode.is(CHANCE));
        scale.visibleWhen(() -> stunSlam.on() && stunMode.is(CHANCE));
        stunMinFall.visibleWhen(stunSlam::on);
        maxYaw.visibleWhen(silentAim::on);
        spearReach.visibleWhen(trigger::on);
    }

    @Override public void onDisable() {
        previousSlot = -1;
        landedTicks = rest = 0;
        if (mc.player != null) swap.back(mc.player); else swap.forget();
        stopAiming();
    }

    @Override public void onPreTick() {
        LocalPlayer p = mc.player;
        if (rest > 0) rest--;
        if (p == null || mc.level == null) {
            swap.forget();
            return;
        }
        tick++;
        if (p.onGround()) stunRoll = ThreadLocalRandom.current().nextDouble(100);
        if (swap.pending() && tick >= backAt) {
            if (switchBack.on()) swap.back(p); else swap.forget();
        }
        if (!trigger.on() || rest > 0 || !CombatRules.canSwitchSlot() || !AnchorMacro.canAct(p) || p.onGround() || p.fallDistance < minHeight.dbl()
                || AnchorMacro.findInHotbar(p, Items.MACE) == AnchorMacro.NO_SLOT) {
            stopAiming();
            return;
        }
        if (p.isFallFlying()) {
            stopAiming();
            int chestplate = CombatRules.find(p, 0, 9, stack -> stack.is(ItemTags.CHEST_ARMOR));
            if (!takeoff.on() || chestplate == AnchorMacro.NO_SLOT || p.getDeltaMovement().y > DIVE
                || !p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA) || closest(p) == null) return;
            swap.to(p, chestplate);
            CombatRules.useHeld(p);
            backAt = tick + 1;
            return;
        }
        // in hand since the last tick, so the server knows of it too
        boolean far = spearReach.on() && reaches(p.getMainHandItem());
        Player target = silentAim.on() || spearReach.on() ? closest(p) : null;
        if (silentAim.on()) {
            if (target == null) {
                stopAiming();
                return;
            }
            aimed = true;
            if (!SilentAura.lock(p, target, 180)) {
                drawSpear(p);
                return;
            }
        }
        boolean smashed = smash(p, swap, p.fallDistance, stuns(p), breachCheck.on(), far);
        if (!smashed && target != null && !CombatRules.clicked) drawSpear(p);
        else backAt = tick + Math.max(1, CombatRules.ticks(backDelay));
        if (smashed) {
            rest = REST_TICKS;
            stopAiming();
        }
    }

    private static boolean reaches(ItemStack stack) { return stack.has(DataComponents.ATTACK_RANGE); }

    /** Spear Reach: holds the spear until the hit, or until nobody is there any more. */
    private void drawSpear(LocalPlayer p) {
        int spear = !spearReach.on() ? AnchorMacro.NO_SLOT : reaches(p.getMainHandItem()) ? p.getInventory().getSelectedSlot() : CombatRules.find(p, 0, 9, AutoMace::reaches);
        if (spear == AnchorMacro.NO_SLOT) return;
        swap.to(p, spear);
        backAt = tick + 2;
    }

    private boolean stuns(LocalPlayer p) {
        if (!stunSlam.on() || p.fallDistance < stunMinFall.dbl()) return false;
        if (stunMode.is(HOLD_KEY)) return stunBind.isDown();
        return stunRoll < chance.dbl() * (scale.on() ? Math.min(1, p.fallDistance / FULL_FALL) : 1);
    }

    private void stopAiming() {
        if (aimed) Rotations.clear();
        aimed = false;
    }

    @Override public void onTick() {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.isUsingItem() || Combo.busy() || swap.pending() || trigger.on()) return; // a swap would end a spear charge

        if (previousSlot != -1 && p.onGround()) {
            // landed: give the smash a moment, then restore the old slot
            // Without the mace in hand, the player already picked another slot.
            if (switchBack.on() && p.getMainHandItem().is(Items.MACE)) {
                if (landedTicks == 0) waitTicks = CombatRules.ticks(backDelay);
                if (landedTicks++ < waitTicks) return;
                p.getInventory().setSelectedSlot(previousSlot);
                previousSlot = -1;
                landedTicks = 0;
            } else {
                previousSlot = -1;
                landedTicks = 0;
            }
            return;
        }
        landedTicks = 0;

        if (p.onGround() || p.isInWater() || p.onClimbable() || p.getAbilities().flying) return;
        if (p.isFallFlying()) return;
        if (p.fallDistance < minHeight.dbl()) return;
        if (p.getInventory().getSelectedSlot() >= 0 && p.getMainHandItem().is(Items.MACE)) return;
        Player target = closest(p);
        if (target == null) return;

        // The hit comes at the end of the fall.
        int slot = mace(p, target, p.fallDistance + Math.max(0, p.getY() - target.getY()), breachCheck.on());
        if (slot == -1) return;
        if (previousSlot == -1) previousSlot = p.getInventory().getSelectedSlot();
        p.getInventory().setSelectedSlot(slot);
    }

    private Player closest(LocalPlayer self) {
        double r2 = range.dbl() * range.dbl();
        Player best = null;
        for (Player other : mc.level.players()) {
            if (other == self || !other.isAlive() || other.isSpectator() || Friends.has(other)) continue;
            if (ignoreCreative.on() && other.isCreative()) continue;
            if (ignoreTeam.on() && self.isAlliedTo(other)) continue;
            if (onlyBelow.on() && other.getY() >= self.getY()) continue;
            double d2 = self.position().subtract(other.position()).horizontalDistanceSqr();
            if (d2 > r2 || AntiBot.isBot(other) || other.getY() > self.getY() + self.entityInteractionRange()
                || silentAim.on() && (!self.hasLineOfSight(other) || CombatRules.yawOff(self, other.position()) > maxYaw.dbl())) continue;
            r2 = d2;
            best = other;
        }
        return best;
    }

    static boolean canSmash(LocalPlayer p) { return p.fallDistance > SMASH_FALL && !p.isFallFlying(); }

    /** The shield the axe hit last. An id, because a player keeps its whole world in memory. */
    private static int axedId = -1, axedAt;

    /**
     * Smashes the enemy under the crosshair with the best hotbar mace, or first breaks their shield with an axe: a blocked
     * smash is lost. True once the smash is sent; until then the caller asks again every tick.
     */
    static boolean smash(LocalPlayer p, SlotSwap swap, double fallen) { return smash(p, swap, fallen, true, true, false); }

    private static int mace(LocalPlayer p, Player target, double fallen, boolean best) {
        return best ? HitSwap.bestMace(p, target, fallen) : HitSwap.mace(p, Enchantments.DENSITY, false);
    }

    /**
     * Without {@code stun} a raised shield is left alone; without {@code best} the mace is the one with the most Density.
     * With {@code far} the spear in hand gives the reach.
     */
    private static boolean smash(LocalPlayer p, SlotSwap swap, double fallen, boolean stun, boolean best, boolean far) {
        if (fallen <= SMASH_FALL || p.isFallFlying()) return false;
        Player target = AutoShieldBreaker.crosshairPlayer(p);
        // a spear in hand sees further than the mace hits
        if (target == null || !CombatRules.inEntityRange(p, target) && !(far && p.isWithinAttackRange(p.getMainHandItem(), target.getBoundingBox(), 0))) return false;
        int mace = mace(p, target, fallen, best);
        if (mace == AnchorMacro.NO_SLOT) return false;
        // The client shows the shield for one more round trip after the axe hit.
        int since = p.tickCount - axedAt;
        boolean broken = target.getId() == axedId && since >= 0 && since <= CombatRules.late(p);
        boolean shield = !broken && AutoShieldBreaker.shielded(p, target);
        if (shield && !stun) return false;
        int axe = shield ? AutoShieldBreaker.findAxe(p) : AnchorMacro.NO_SLOT;
        swap.to(p, axe == AnchorMacro.NO_SLOT ? mace : axe);
        AutoShieldBreaker.strike(p, target);
        if (axe == AnchorMacro.NO_SLOT) return true;
        axedId = target.getId();
        axedAt = p.tickCount;
        return false;
    }
}
