package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Turns to a nearby player without moving the camera and hits. A hit still needs the turned crosshair on the player, in vanilla reach. */
public final class SilentAura extends Module {
    private static final String CROSSHAIR = "Crosshair", DISTANCE = "Distance", HEALTH = "Health";
    private static final String VANILLA = "Vanilla", RANGE = "Range", IGNORE = "Ignore", SKIP = "Skip";
    private static final int NOBODY = -1;

    { addBindMode(); }

    private final NumberSetting reach = add(new NumberSetting("Reach", 2.95, 1, 3, 0.05).suffix(" blocks")
        .desc("Hits from this close, from your eyes to the body. 3 is Minecraft's own reach."));
    private final BoolSetting sticky = add(new BoolSetting("Sticky Targeting", true).desc("Keeps the current target until it dies or gets away."));
    private final BoolSetting tracking = add(new BoolSetting("Continuous Tracking", true)
        .desc("Stays turned to the target between two hits. Off: turns only once the hit is ready."));
    private final BoolSetting playerOnly = add(new BoolSetting("Player Only", true).desc("Off: also hits mobs and animals."));
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", false).desc("Only with a sword, axe, mace or trident in hand."));
    private final ModeSetting cooldownMode = add(new ModeSetting("Cooldown Mode", RANGE, VANILLA, RANGE)
        .desc("Vanilla: hits at full attack charge. Range: at a random charge in Cooldown Range. A mace smash never waits."));
    private final RangeSetting cooldown = add(new RangeSetting("Cooldown Range", 88, 100, 0, 100).suffix("%")
        .desc("Random attack charge each hit waits for. 100 hits with full damage."));
    private final NumberSetting missChance = add(new NumberSetting("Miss Chance", 0, 0, 100, 1).suffix("%")
        .desc("Chance to leave out a tick in which it could hit."));
    private final NumberSetting maxYaw = add(new NumberSetting("Max Yaw", 180, 5, 180, 5).suffix("°")
        .desc("Farthest turn to the side, away from your camera."));
    private final NumberSetting fov = add(new NumberSetting("Target FOV", 180, 10, 360, 10).suffix("°")
        .desc("Width of the view in which players count, around your crosshair. 360 is all around you."));
    private final ModeSetting shielding = add(new ModeSetting("On Shielding", IGNORE, IGNORE, SKIP)
        .desc("Ignore: hits a raised shield too. Skip: waits until it is down. Auto Shield Breaker, if on, breaks it."));

    private final HeaderSetting hAim = add(new HeaderSetting("Aim Points"));
    private final BoolSetting head = add(new BoolSetting("Head", true).desc("Of the points that are on, the one closest to the height of your eyes is aimed at."));
    private final BoolSetting chest = add(new BoolSetting("Chest", true));
    private final BoolSetting legs = add(new BoolSetting("Legs", false));

    private final HeaderSetting hRender = add(new HeaderSetting("Render"));
    private final BoolSetting renderDot = add(new BoolSetting("Render Dot", false).desc("Shows the point it aims at."));
    private final NumberSetting dotSize = add(new NumberSetting("Dot Size", 0.1, 0.02, 0.5, 0.01).suffix(" blocks"));

    { addExtras(); }

    private final ModeSetting priority = add(new ModeSetting("Priority", CROSSHAIR, CROSSHAIR, DISTANCE, HEALTH)
        .desc("Which player goes first: closest to your crosshair, closest to you, or with the least health."));
    private final NumberSetting range = add(new NumberSetting("Aim Range", 4.5, 3, 8, 0.1).suffix(" blocks")
        .desc("Turns to players this close, before they are in Reach."));
    private final NumberSetting speed = add(new NumberSetting("Aim Speed", 90, 5, 180, 5).suffix("°")
        .desc("Most degrees turned per tick."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 0, 500).desc("Random time between the hit being possible and the hit."));
    private final BoolSetting onlyVulnerable = add(new BoolSetting("Only Vulnerable", true)
        .desc("Waits while the player still takes no damage from the last hit."));
    private final BoolSetting crits = add(new BoolSetting("Wait For Crits", false)
        .desc("In a jump, waits until you fall with a charged weapon and lets go of W for a tick: a sprint hit is no crit."));

    /** Counts the ticks of this module. */
    private int tick;
    /** Ids, because a player keeps its whole world in memory. */
    private int locked = NOBODY, struck = NOBODY;
    private int struckAt, charge, hitAt = -1;
    /** Where it aims; null while it does not turn. */
    private Vec3 dot;

    public SilentAura() {
        super("SilentAura", "Aims at the players around you and hits them. Your camera stays still.", Category.COMBAT, "Sword");
        cooldown.visibleWhen(() -> cooldownMode.is(RANGE));
        dotSize.visibleWhen(renderDot::on);
        charge = cooldown.roll();
    }

    @Override
    public void onDisable() {
        idle();
        locked = struck = NOBODY;
    }

    private void idle() {
        if (dot != null) Rotations.clear();
        dot = null;
        hitAt = -1;
    }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        tick++;
        // A spear stabs with a packet of its own.
        LivingEntity target = !AnchorMacro.canAct(p) || p.getMainHandItem().has(DataComponents.PIERCING_WEAPON)
            || weaponOnly.on() && !CombatRules.weapon(p.getMainHandItem()) ? null : target(p);
        if (target == null) {
            idle();
            locked = NOBODY;
            return;
        }
        locked = target.getId();
        boolean ready = worth(p, target);
        if (!ready && !tracking.on()) {
            idle();
            return;
        }
        boolean on = looksAt(p, target); // with the rotation sent in the last tick, so a hit fits it
        dot = aimPoint(p.getEyePosition(), target.getBoundingBox());
        Rotations.silent(p, dot, speed.flt());
        if (on && target instanceof Player && AutoShieldBreaker.breakFor(p) || !on || !ready
                || crits.on() && !smashes(p) && !CombatRules.critNow(p, true)) { // last: it lets go of W
            hitAt = -1;
            return;
        }
        if (hitAt < 0) hitAt = tick + CombatRules.ticks(delay);
        if (tick < hitAt) {
            if (crits.on() && !p.onGround()) KeyTaps.letGo = 1; // a sprint that starts again would cost the crit
            return;
        }
        if (CombatRules.roll(missChance)) return;
        hitAt = -1;
        struck = target.getId();
        struckAt = tick;
        charge = cooldown.roll();
        AutoShieldBreaker.hit(p, target);
    }

    private boolean looksAt(LocalPlayer p, LivingEntity target) {
        CombatRules.pick();
        return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target
            && hit.getLocation().distanceTo(p.getEyePosition()) <= reach.dbl();
    }

    private static boolean smashes(LocalPlayer p) { return p.getMainHandItem().is(Items.MACE) && AutoMace.canSmash(p); }

    private boolean worth(LocalPlayer p, LivingEntity target) {
        int need = cooldownMode.is(VANILLA) ? 100 : Math.clamp(charge, cooldown.get().low(), cooldown.get().high());
        return (smashes(p) || p.getAttackStrengthScale(0.5f) * 100 >= need)
            && (!onlyVulnerable.on() || CombatRules.vulnerable(p, target) && !(target.getId() == struck && tick - struckAt < CombatRules.IMMUNE))
            && !(shielding.is(SKIP) && target instanceof Player other && AutoShieldBreaker.shielded(p, other));
    }

    private LivingEntity target(LocalPlayer p) {
        if (sticky.on() && locked != NOBODY && mc.level.getEntity(locked) instanceof LivingEntity now && fits(p, now)) return now;
        LivingEntity best = null;
        double least = Double.MAX_VALUE;
        for (Entity entity : playerOnly.on() ? mc.level.players() : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity other) || !fits(p, other)) continue;
            double score = priority.is(HEALTH) ? other.getHealth() + other.getAbsorptionAmount() : priority.is(DISTANCE) ? other.distanceToSqr(p) : off(p, other);
            if (score >= least) continue;
            least = score;
            best = other;
        }
        return best;
    }

    private boolean fits(LocalPlayer p, LivingEntity other) {
        return other.distanceToSqr(p) <= range.dbl() * range.dbl()
            && (other instanceof Player player ? CombatRules.enemy(p, player) : !playerOnly.on() && other.isAlive() && other.isAttackable() && !(other instanceof ArmorStand))
            && off(p, other) <= fov.dbl() / 2 && CombatRules.yawOff(p, other.getBoundingBox().getCenter()) <= maxYaw.dbl() && p.hasLineOfSight(other);
    }

    private static double off(LocalPlayer p, LivingEntity other) {
        return CombatRules.angle(p, CombatRules.nearLine(p.getEyePosition(), p.getLookAngle(), other.getBoundingBox()));
    }

    private Vec3 aimPoint(Vec3 eye, AABB box) {
        double best = Double.NaN;
        if (head.on()) best = box.minY + box.getYsize() * 0.9;
        if (chest.on()) best = closer(eye.y, best, box.minY + box.getYsize() * 0.65);
        if (legs.on()) best = closer(eye.y, best, box.minY + box.getYsize() * 0.25);
        return Double.isNaN(best) ? point(eye, box) : new Vec3(box.getCenter().x, best, box.getCenter().z);
    }

    private static double closer(double to, double a, double b) { return Math.abs(a - to) <= Math.abs(b - to) ? a : b; }

    @Override
    public void onRender3d(LevelRenderContext ctx) {
        if (dot == null || !renderDot.on()) return;
        double half = dotSize.dbl() / 2;
        var batch = Render3D.begin(ctx, EspDraw.cameraPos(), true);
        batch.fill(dot.x - half, dot.y - half, dot.z - half, dot.x + half, dot.y + half, dot.z + half, 0xFFFF4040);
        batch.draw();
    }

    /** Turns silently towards {@code target}. True when the rotation sent in the last tick is on it already, so a hit fits it. */
    static boolean lock(LocalPlayer p, Player target, float speed) {
        boolean on = AutoShieldBreaker.crosshairPlayer(p) == target;
        Rotations.silent(p, point(p.getEyePosition(), target.getBoundingBox()), speed);
        return on;
    }

    /** The middle of the body, at the height of the eyes when that is on the body. */
    static Vec3 point(Vec3 eye, AABB box) {
        Vec3 center = box.getCenter();
        return new Vec3(center.x, Math.clamp(eye.y, box.minY + 0.1, box.maxY - 0.1), center.z);
    }
}
