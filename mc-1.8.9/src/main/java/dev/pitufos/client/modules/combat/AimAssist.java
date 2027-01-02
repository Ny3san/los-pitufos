package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.AimPull;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Turns the real camera towards an enemy. The rows and their order are the ones players know from Prestige. */
public final class AimAssist extends Module {
    private static final String CLOSEST = "Closest", CROSSHAIR = "Crosshair", HURT = "Hurt Time", HEALTH = "Lowest HP", ARMOR = "Lowest Armor";
    private static final int NOBODY = -1;
    /** The game turns the camera by this many degrees per mouse unit. */
    private static final double MOUSE_UNIT = 0.15;
    /** Degrees per second for each percent of Speed. */
    private static final double DEGREES = 2.4;
    private static AimAssist instance;

    { addBindMode(); }
    private final ModeSetting priority = add(new ModeSetting("Target", CLOSEST, CLOSEST, CROSSHAIR, HEALTH, ARMOR, HURT)
        .desc("Closest to you, closest to your crosshair, the player with the least health or armor, or the one your next hit damages first."));
    private final NumberSetting fov = add(new NumberSetting("FOV", 90, 10, 360, 10).suffix("°")
        .desc("Width of the view in which targets count, around your crosshair. 360 is all around you."));
    private final NumberSetting range = add(new NumberSetting("Range", 5, 1, 10, 0.1).suffix(" blocks").desc("Farthest target to aim at."));
    private final BoolSetting sticky = add(new BoolSetting("Sticky Targeting", true).desc("Keeps the current target until it dies, leaves Range or you pull the mouse away from it."));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", false).desc("Also aims at targets behind blocks."));
    private final BoolSetting onRotate = add(new BoolSetting("Only On Rotate", true).desc("Helps only while you move the mouse, and never more than you do. Off: turns the camera on its own."));
    private final BoolSetting stopOnBreak = add(new BoolSetting("Stop On Block Break", true).desc("Pauses while you mine a block."));
    private final BoolSetting weapon = add(new BoolSetting("Weapon Only", false).desc("Only with a sword or axe in your hand."));
    private final BoolSetting leftClick = add(new BoolSetting("Require Left Click", false).desc("Only while you hold the attack key."));
    private final NumberSetting reaction = add(new NumberSetting("Reaction Delay", 0, 0, 1000, 10).whole().suffix(" ms").desc("Time after it finds a target before it helps."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 50, 1, 100, 1).suffix("%").desc("How fast it turns. 100 is 240° per second."));
    private final BoolSetting smoothen = add(new BoolSetting("Smoothen", false).desc("Glides with Smoothness instead of Speed: slower and slower as it arrives."));
    private final NumberSetting smoothness = add(new NumberSetting("Smoothness", 75, 1, 100, 1).suffix("%").desc("Higher glides more slowly."));
    private final BoolSetting predict = add(new BoolSetting("Predict Movement", true).desc("Aims ahead of moving targets."));
    private final NumberSetting multiply = add(new NumberSetting("Predict Multiply", 1, 0, 5, 0.1).suffix("x").desc("How far ahead. 1 is their movement of one tick."));
    private final BoolSetting stop = add(new BoolSetting("Stop On Hitbox", true)
        .desc("Stops once your crosshair is on the target. Off: goes on to the middle of the body."));
    { addExtras(); }
    private final NumberSetting vertical = add(new NumberSetting("Vertical Speed", 100, 0, 100, 5).suffix("%")
        .desc("How much of the turn also goes up and down. 0 turns only to the side."));
    private final NumberSetting drift = add(new NumberSetting("Aim Drift", 0, 0, 100, 5).suffix("%")
        .desc("Aims at a point that wanders over the body, up to this far from its middle."));
    private final BoolSetting invisible = add(new BoolSetting("Skip Invisible", false).desc("Never aims at invisible players."));
    private final BoolSetting sprint = add(new BoolSetting("Require Sprint", false).desc("Only while you sprint."));
    private final NumberSetting near = add(new NumberSetting("Min Range", 0, 0, 3, 0.1).suffix(" blocks").desc("Leaves your camera alone with a player closer than this. 0: never."));

    private PlayerEntity target;
    private int tick, foundAt, seen = NOBODY;
    private final AimPull pull = new AimPull();

    public AimAssist() {
        super("AimAssist", "Helps your camera onto a player while you move the mouse.", Category.COMBAT, "Sword");
        instance = this;
        smoothness.visibleWhen(smoothen::on);
        multiply.visibleWhen(predict::on);
    }

    @Override
    public void onDisable() {
        target = null;
        seen = NOBODY;
    }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        if (pull.released(System.nanoTime())) seen = NOBODY; // the player wants another one
        PlayerEntity next = mayHelp(p) ? target(p) : null;
        target = null;
        if (next == null) {
            seen = NOBODY;
            return;
        }
        if (next.getNetworkId() != seen) {
            seen = next.getNetworkId();
            foundAt = tick;
        }
        if (tick - foundAt >= CombatRules.ticks(reaction)) target = next;
    }

    private boolean mayHelp(LocalClientPlayerEntity p) {
        return CombatRules.playing(p) && !(sprint.on() && !p.isSprinting()) && !(stopOnBreak.on() && mc.interactionManager.isMiningBlock())
            && !(weapon.on() && !CombatRules.weapon(p.getItemInHand())) && !(leftClick.on() && !mc.options.attackKey.isPressed());
    }

    private PlayerEntity target(LocalClientPlayerEntity p) {
        if (sticky.on() && seen != NOBODY && mc.world.getEntity(seen) instanceof PlayerEntity now && fits(p, now)) return now;
        PlayerEntity best = null;
        double least = Double.MAX_VALUE;
        for (PlayerEntity other : mc.world.players) {
            if (!fits(p, other) || CombatRules.off(p, other) > fov.dbl() / 2) continue;
            double score = priority.is(CROSSHAIR) ? CombatRules.off(p, other) : priority.is(HEALTH) ? other.getHealth() + other.getAbsorption()
                : priority.is(HURT) ? other.damagedTimer * 100 + other.squaredDistanceTo(p) : priority.is(ARMOR) ? other.getArmorProtection() : other.squaredDistanceTo(p);
            if (score >= least) continue;
            least = score;
            best = other;
        }
        return best;
    }

    private boolean fits(LocalClientPlayerEntity p, PlayerEntity other) {
        return CombatRules.enemy(p, other) && !(invisible.on() && other.isInvisible()) && other.squaredDistanceTo(p) <= range.dbl() * range.dbl() && other.squaredDistanceTo(p) >= near.dbl() * near.dbl() && (walls.on() || p.canSee(other));
    }

    /** Mixin hook, every frame in which the mouse steers the player, by this many units. */
    public static void frame(LocalClientPlayerEntity p, float dx, float dy, float partial) {
        if (instance.target != null && (dx != 0 || dy != 0 || !instance.onRotate.on())) instance.help(p, dx * MOUSE_UNIT, -dy * MOUSE_UNIT, partial);
    }

    /** A quarter of {@code box} that wanders inside it; sines whose times do not fit each other never repeat a path. */
    private static Box drifted(Box box, double time, double part) {
        double x = (box.maxX - box.minX) * 0.375 * part, y = (box.maxY - box.minY) * 0.375 * part, z = (box.maxZ - box.minZ) * 0.375 * part;
        return box.contract(x, y, z).moved(x * Math.sin(time * 1.7), y * Math.sin(time * 1.1 + 2), z * Math.sin(time * 2.3 + 4));
    }

    private void help(LocalClientPlayerEntity p, double handYaw, double handPitch, float partial) {
        long now = System.nanoTime();
        Vec3d eye = p.getEyePosition(partial), step = new Vec3d(target.x - target.lastX, target.y - target.lastY, target.z - target.lastZ);
        Box box = CombatRules.moved(target.getShape(), CombatRules.scale(step, partial - 1 + (predict.on() ? multiply.dbl() : 0)));
        if (drift.dbl() > 0) box = drifted(box, now / 1e9, drift.dbl() / 100);
        // The closest point a little inside the body: on it, there is nothing left to turn.
        Vec3d to = (stop.on() ? CombatRules.nearLine(eye, CombatRules.look(p), box.contract(0.05, 0.05, 0.05)) : SilentAura.point(eye, box)).subtract(eye);
        double yaw = MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(to.z, to.x)) - 90 - p.yaw);
        double pitch = (-Math.toDegrees(Math.atan2(to.y, CombatRules.flat(to))) - p.pitch) * vertical.dbl() / 100;
        // Part of the way left per second is e^-ease with Smoothen, else a fixed number of degrees.
        double ease = smoothen.on() ? 2 + (100 - smoothness.dbl()) * 0.24 : 0;
        pull.frame(now, yaw, pitch, handYaw, handPitch, speed.dbl() * DEGREES, ease, onRotate.on(), Rotations.mouseGcd());
        if (pull.yaw != 0 || pull.pitch != 0) p.updateLocalPlayerCamera((float) (pull.yaw / MOUSE_UNIT), (float) (-pull.pitch / MOUSE_UNIT)); // the mouse goes up for a smaller pitch
    }
}
