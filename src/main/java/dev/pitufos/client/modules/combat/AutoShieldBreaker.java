package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Hits the blocking player under the crosshair with a hotbar axe. The player aims, unless Silent Aim is on.
 * Based on Adin's ShieldBreaker (CC0), without its wait for the attack charge: any axe hit disables a shield.
 */
public final class AutoShieldBreaker extends Module {
    private static AutoShieldBreaker instance;
    private static final String AUTOMATIC = "Automatic", ON_ATTACK = "On Attack";

    { addBindMode(); }

    private final ModeSetting mode = add(new ModeSetting("Mode", AUTOMATIC, AUTOMATIC, ON_ATTACK)
        .desc("Automatic: breaks by itself. On Attack: only when you, Triggerbot or Kill Aura hit a blocking player."));
    private final BoolSetting stun = add(new BoolSetting("Stun", false)
        .desc("Swaps back and hits again in the tick after the axe."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of the attempts break the shield."));
    private final BoolSetting fromInventory = add(new BoolSetting("From Inventory", true)
        .desc("Without an axe in your hotbar, takes one from your inventory for the hit."));
    private final RangeSetting hitDelay = add(CombatRules.ms("Hit Delay", 100, 150, 500)
        .desc("Random time between the swap to the axe and its hit. 0 hits in the same tick."));
    private final RangeSetting breakCooldown = add(CombatRules.ms("Break Cooldown", 900, 1200, 3000).desc("Random wait between attempts."));
    private final BoolSetting swapBack = add(new BoolSetting("Swap Back", true)
        .desc("Returns to the previous item after the hit."));
    private final RangeSetting delay = add(CombatRules.ms("Swap Back Delay", 200, 500)
        .desc("Random time the axe stays in hand after the hit."));
    private final BoolSetting silentAim = add(new BoolSetting("Silent Aim", false)
        .desc("Turns to a blocking player in reach without moving your camera."));
    private final NumberSetting maxYaw = add(new NumberSetting("Max Yaw", 180, 5, 180, 5).suffix("°")
        .desc("Farthest turn of Silent Aim to the side, away from your camera."));

    { addExtras(); }

    private final BoolSetting facing = add(new BoolSetting("Facing", true)
        .desc("Only hits shields turned towards you. Off: any raised shield."));
    private final BoolSetting moving = add(Borrow.whileMoving());

    /** Longest wait for the crosshair to be on the player once the axe is out. */
    private static final int STALL_TICKS = 10;

    private final SlotSwap swap = new SlotSwap();
    private final Borrow borrow = new Borrow();
    /** Gets the second hit in the next tick. */
    private Player stunned;
    /** The axe is out for this player and hits from {@link #hitAt} on. */
    private Player victim;
    private int tickCounter, hitAt, backAt, restUntil;
    private boolean aimed;

    public AutoShieldBreaker() {
        super("AutoShieldBreaker", "Breaks the shield of the player you aim at with an axe.", Category.COMBAT, "UHC");
        instance = this;
        moving.visibleWhen(fromInventory::on);
        delay.visibleWhen(swapBack::on);
        maxYaw.visibleWhen(silentAim::on);
    }

    @Override
    public void onDisable() {
        stunned = null;
        restUntil = tickCounter;
        drop();
        if (mc.player != null) putBack(mc.player); else swap.forget();
        borrow.forget(); // when no click was allowed
    }

    @Override
    public void onPreTick() {
        tickCounter++;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            stunned = null;
            drop();
            swap.forget();
            borrow.forget();
            return;
        }
        Player again = stunned;
        stunned = null;
        if (again != null) {
            putBack(p);
            if (AnchorMacro.canAct(p) && crosshairPlayer(p) == again) hit(p, again);
            return;
        }
        if (victim != null) {
            if (!AnchorMacro.canAct(p) || swap.stolen(p) || !victim.isBlocking() || tickCounter > hitAt + STALL_TICKS) {
                drop();
                backAt = tickCounter;
            } else {
                boolean on = !silentAim.on() ? crosshairPlayer(p) == victim : SilentAura.lock(p, victim, 180);
                aimed = silentAim.on();
                if (on && tickCounter >= hitAt) strikeNow(p);
            }
            return;
        }
        if (swap.pending() || borrow.pending()) {
            if (tickCounter >= backAt && AnchorMacro.canAct(p)) putBack(p);
            return;
        }
        strike(p, mode.is(ON_ATTACK));
    }

    /** For the modules that hit by themselves: their hit counts as the click of On Attack. True when the axe took it. */
    static boolean breakFor(LocalPlayer p) {
        return instance.isEnabled() && instance.mode.is(ON_ATTACK) && instance.victim == null && !instance.swap.pending() && !instance.borrow.pending() && instance.strike(p, false);
    }

    private boolean strike(LocalPlayer p, boolean needsClick) {
        if (tickCounter < restUntil || !AnchorMacro.canAct(p) || mc.options.keyUse.isDown()) return false;

        Player target = crosshairPlayer(p);
        if (silentAim.on() && (target == null || !target.isBlocking())) target = blocking(p);
        if (target == null || !breakable(p, target)) return false;
        int axe = findAxe(p);
        int stored = axe == AnchorMacro.NO_SLOT && fromInventory.on() ? CombatRules.find(p, 9, 36, stack -> stack.is(ItemTags.AXES)) : AnchorMacro.NO_SLOT;
        if (axe == AnchorMacro.NO_SLOT && (stored == AnchorMacro.NO_SLOT || !Borrow.allowed(p, moving.on()))) return false;
        if (!CombatRules.roll(chance)) {
            restUntil = tickCounter + Math.max(1, CombatRules.ticks(breakCooldown));
            return false;
        }
        // Last check: a click taken here must become the axe hit.
        if (needsClick && !mc.options.keyAttack.consumeClick()) return false;
        if (axe != AnchorMacro.NO_SLOT) swap.to(p, axe); else borrow.take(p, stored, moving.on());
        victim = target;
        hitAt = tickCounter + CombatRules.ticks(hitDelay);
        if (hitAt == tickCounter && crosshairPlayer(p) == target) strikeNow(p);
        return true;
    }

    private void strikeNow(LocalPlayer p) {
        hit(p, victim);
        backAt = tickCounter + CombatRules.ticks(delay);
        restUntil = tickCounter + Math.max(1, CombatRules.ticks(breakCooldown)); // one hit per tick
        if (stun.on()) stunned = victim;
        drop();
    }

    private void drop() {
        victim = null;
        if (aimed) Rotations.clear();
        aimed = false;
    }

    private boolean breakable(LocalPlayer p, Player target) {
        return target.isBlocking() && (!facing.on() || faces(target.getYHeadRot(), p.position().subtract(target.position())));
    }

    /** Silent Aim: the closest player in reach whose shield can be broken. */
    private Player blocking(LocalPlayer p) {
        Player best = null;
        double least = p.entityInteractionRange();
        for (Player other : mc.level.players()) {
            double distance = Math.sqrt(other.getBoundingBox().distanceToSqr(p.getEyePosition()));
            if (distance > least || !CombatRules.enemy(p, other) || !breakable(p, other) || !p.hasLineOfSight(other)
                || CombatRules.yawOff(p, other.position()) > maxYaw.dbl()) continue;
            least = distance;
            best = other;
        }
        return best;
    }

    private void putBack(LocalPlayer p) {
        if (swapBack.on()) swap.back(p); else swap.forget();
        if (swapBack.on()) borrow.back(p, moving.on()); else borrow.forget();
    }

    static void hit(LocalPlayer p, Entity target) {
        if (CombatRules.inEntityRange(p, target)) strike(p, target); // Grim reach check
    }

    /** {@link #hit} for who has checked the reach. */
    static void strike(LocalPlayer p, Entity target) {
        while (mc.options.keyAttack.consumeClick()) {} // one hit per tick
        CombatRules.clicked = true;
        mc.gameMode.attack(p, target);
        p.swing(InteractionHand.MAIN_HAND);
    }

    static int findAxe(LocalPlayer p) {
        if (p.getMainHandItem().is(ItemTags.AXES)) return p.getInventory().getSelectedSlot();
        for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(ItemTags.AXES)) return i;
        return AnchorMacro.NO_SLOT;
    }

    static Player crosshairPlayer(LocalPlayer p) {
        CombatRules.pick();
        return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player other && CombatRules.enemy(p, other) ? other : null;
    }

    /** {@code target} blocks hits from where the player stands. */
    static boolean shielded(LocalPlayer p, Player target) {
        return target.isBlocking() && faces(target.getYHeadRot(), p.position().subtract(target.position()));
    }

    /** A shield covers the half circle in front of the head. */
    static boolean faces(float headYaw, Vec3 toAttacker) {
        return Vec3.directionFromRotation(0, headYaw).dot(toAttacker) >= 0;
    }
}
