package dev.pitufos.client.modules.combat;

import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Turns to a nearby player without moving the camera and hits. A hit still needs the turned crosshair on the player, in vanilla reach. */
public final class SilentAura extends Module {
    private static final String CROSSHAIR = "Crosshair", DISTANCE = "Distance", HEALTH = "Health";
    private static final int NOBODY = -1;

    { addBindMode(); }
    private final NumberSetting reach = add(new NumberSetting("Reach", 2.95, 1, 3, 0.05).suffix(" blocks")
        .desc("Hits from this close, from your eyes to the body. 3 is Minecraft's own reach."));
    private final BoolSetting sticky = add(new BoolSetting("Sticky Targeting", true).desc("Keeps the current target until it dies or gets away."));
    private final BoolSetting tracking = add(new BoolSetting("Continuous Tracking", true)
        .desc("Stays turned to the target between two hits. Off: turns only once the hit is ready."));
    private final BoolSetting playerOnly = add(new BoolSetting("Player Only", true).desc("Off: also hits mobs and animals."));
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", false).desc("Only with a sword or axe in hand."));
    private final NumberSetting missChance = add(new NumberSetting("Miss Chance", 0, 0, 100, 1).suffix("%")
        .desc("Chance to leave out a tick in which it could hit."));
    private final NumberSetting maxYaw = add(new NumberSetting("Max Yaw", 180, 5, 180, 5).suffix("°")
        .desc("Farthest turn to the side, away from your camera."));
    private final NumberSetting fov = add(new NumberSetting("Target FOV", 180, 10, 360, 10).suffix("°")
        .desc("Width of the view in which players count, around your crosshair. 360 is all around you."));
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
    private final RangeSetting delay = add(CombatRules.ms("Delay", 0, 0, 500).desc("Random time between the hit being possible and the hit."));
    private final BoolSetting onlyVulnerable = add(new BoolSetting("Only Vulnerable", true)
        .desc("Waits while the player still takes no damage from the last hit. Off: hits every tick, or as often as Delay lets it."));
    private final BoolSetting crits = add(new BoolSetting("Wait For Crits", false).desc("In a jump, waits until you fall."));

    /** Counts the ticks of this module. */
    private int tick;
    /** Ids, because a player keeps its whole world in memory. */
    private int locked = NOBODY, struck = NOBODY;
    private int struckAt, hitAt = -1;
    /** Where it aims; null while it does not turn. */
    private Vec3d dot;

    public SilentAura() {
        super("SilentAura", "Aims at the players around you and hits them. Your camera stays still.", Category.COMBAT, "Sword");
        dotSize.visibleWhen(renderDot::on);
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
        LocalClientPlayerEntity p = mc.player;
        tick++;
        LivingEntity target = !CombatRules.canAct(p) || weaponOnly.on() && !CombatRules.weapon(p.getItemInHand()) ? null : target(p);
        if (target == null) {
            idle();
            locked = NOBODY;
            return;
        }
        locked = target.getNetworkId();
        boolean ready = !onlyVulnerable.on() || CombatRules.vulnerable(p, target) && !(locked == struck && tick - struckAt < CombatRules.IMMUNE);
        if (!ready && !tracking.on()) {
            idle();
            return;
        }
        boolean on = looksAt(p, target); // with the rotation sent in the last tick, so a hit fits it
        dot = aimPoint(p.getEyePosition(1), target.getShape());
        Rotations.silent(p, dot, speed.flt());
        if (!on || !ready || crits.on() && !CombatRules.critOrGround(p)) {
            hitAt = -1;
            return;
        }
        if (hitAt < 0) hitAt = tick + CombatRules.ticks(delay);
        if (tick < hitAt || CombatRules.roll(missChance)) return;
        hitAt = -1;
        struck = locked;
        struckAt = tick;
        CombatRules.hit(p, target);
    }

    private boolean looksAt(LocalClientPlayerEntity p, LivingEntity target) {
        return CombatRules.crosshairEntity() == target && mc.crosshairTarget.facePos.distanceTo(p.getEyePosition(1)) <= reach.dbl();
    }

    private LivingEntity target(LocalClientPlayerEntity p) {
        if (sticky.on() && locked != NOBODY && mc.world.getEntity(locked) instanceof LivingEntity now && fits(p, now)) return now;
        LivingEntity best = null;
        double least = Double.MAX_VALUE;
        for (Entity entity : playerOnly.on() ? mc.world.players : mc.world.entities) {
            if (!(entity instanceof LivingEntity other) || !fits(p, other)) continue;
            double score = priority.is(HEALTH) ? other.getHealth() + other.getAbsorption() : priority.is(DISTANCE) ? other.squaredDistanceTo(p) : CombatRules.off(p, other);
            if (score >= least) continue;
            least = score;
            best = other;
        }
        return best;
    }

    private boolean fits(LocalClientPlayerEntity p, LivingEntity other) {
        return other.squaredDistanceTo(p) <= range.dbl() * range.dbl()
            && (other instanceof PlayerEntity player ? CombatRules.enemy(p, player) : !playerOnly.on() && other.isAlive() && other.canBePunched() && !(other instanceof ArmorStandEntity))
            && CombatRules.off(p, other) <= fov.dbl() / 2 && CombatRules.yawOff(p, CombatRules.center(other.getShape())) <= maxYaw.dbl() && p.canSee(other);
    }

    private Vec3d aimPoint(Vec3d eye, Box box) {
        double best = Double.NaN, tall = box.maxY - box.minY;
        if (head.on()) best = box.minY + tall * 0.9;
        if (chest.on()) best = closer(eye.y, best, box.minY + tall * 0.65);
        if (legs.on()) best = closer(eye.y, best, box.minY + tall * 0.25);
        Vec3d center = CombatRules.center(box);
        return Double.isNaN(best) ? point(eye, box) : new Vec3d(center.x, best, center.z);
    }

    private static double closer(double to, double a, double b) { return Math.abs(a - to) <= Math.abs(b - to) ? a : b; }

    @Override
    public void onRender3d() {
        if (dot == null || !renderDot.on()) return;
        double half = dotSize.dbl() / 2;
        Render3D.box(new Box(dot.x - half, dot.y - half, dot.z - half, dot.x + half, dot.y + half, dot.z + half), 0xFFFF4040);
    }

    /** The middle of the body, at the height of the eyes when that is on the body. */
    static Vec3d point(Vec3d eye, Box box) {
        Vec3d center = CombatRules.center(box);
        return new Vec3d(center.x, Math.clamp(eye.y, box.minY + 0.1, box.maxY - 0.1), center.z);
    }
}
