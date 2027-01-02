package dev.pitufos.client.modules.combat;

import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.AimPull;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Turns the real camera towards an enemy. The rows and their order are the ones players know from Prestige. */
public final class AimAssist extends Module {
    private static final String PLAYERS = "Players", CRYSTALS = "Crystals";
    private static final String CLOSEST = "Closest", CROSSHAIR = "Crosshair", HEALTH = "Lowest HP", ARMOR = "Lowest Armor";
    private static final int NOBODY = -1;
    /** {@code Entity.turn} takes mouse units of this many degrees. */
    private static final double MOUSE_UNIT = 0.15;
    /** Degrees per second for each percent of Speed. */
    private static final double DEGREES = 2.4;
    private static AimAssist instance;

    { addBindMode(); }

    private final ModeSetting mode = add(new ModeSetting("Mode", PLAYERS, PLAYERS, CRYSTALS).desc("Aims at players or end crystals."));
    private final ModeSetting priority = add(new ModeSetting("Target", CLOSEST, CLOSEST, CROSSHAIR, HEALTH, ARMOR)
        .desc("Closest to you, closest to your crosshair, or the player with the least health or armor."));
    private final NumberSetting fov = add(new NumberSetting("FOV", 90, 10, 360, 10).suffix("°")
        .desc("Width of the view in which targets count, around your crosshair. 360 is all around you."));
    private final NumberSetting range = add(new NumberSetting("Range", 5, 1, 10, 0.1).suffix(" blocks").desc("Farthest target to aim at."));
    private final BoolSetting sticky = add(new BoolSetting("Sticky Targeting", true).desc("Keeps the current target until it dies, leaves Range or you pull the mouse away from it."));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", false).desc("Also aims at targets behind blocks."));
    private final BoolSetting onRotate = add(new BoolSetting("Only On Rotate", true).desc("Helps only while you move the mouse, and never more than you do. Off: turns the camera on its own."));
    private final BoolSetting stopOnBreak = add(new BoolSetting("Stop On Block Break", true).desc("Pauses while you mine a block."));
    private final BoolSetting weapon = add(new BoolSetting("Weapon Only", false).desc("Only with a sword, axe, mace, spear or trident in your hand."));
    private final BoolSetting crystalOnly = add(new BoolSetting("Crystal Only", false).desc("Only while you hold a crystal."));
    private final BoolSetting leftClick = add(new BoolSetting("Require Left Click", false).desc("Only while you hold the attack key."));
    private final BoolSetting rightClick = add(new BoolSetting("Require Right Click", false).desc("Only while you hold the use key."));
    private final NumberSetting reaction = add(new NumberSetting("Reaction Delay", 0, 0, 1000, 10).whole().suffix(" ms").desc("Time after it finds a target before it helps."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 50, 1, 100, 1).suffix("%").desc("How fast it turns. 100 is 240° per second."));
    private final BoolSetting smoothen = add(new BoolSetting("Smoothen", false).desc("Glides with Smoothness instead of Speed: slower and slower as it arrives."));
    private final NumberSetting smoothness = add(new NumberSetting("Smoothness", 75, 1, 100, 1).suffix("%").desc("Higher glides more slowly."));
    private final BoolSetting predict = add(new BoolSetting("Predict Movement", true).desc("Aims ahead of moving targets."));
    private final NumberSetting multiply = add(new NumberSetting("Predict Multiply", 1, 0, 5, 0.1).suffix("x").desc("How far ahead. 1 is their movement of one tick."));
    private final BoolSetting verticalOnly = add(new BoolSetting("Vertical Only", false).desc("Turns only up and down."));
    private final BoolSetting stop = add(new BoolSetting("Stop On Hitbox", true)
        .desc("Stops once your crosshair is on the target. Off: goes on to the middle of the body."));
    { addExtras(); }
    private final NumberSetting vertical = add(new NumberSetting("Vertical Speed", 100, 0, 100, 5).suffix("%")
        .desc("How much of the turn also goes up and down. 0 turns only to the side."));
    private final NumberSetting drift = add(new NumberSetting("Aim Drift", 0, 0, 100, 5).suffix("%")
        .desc("Aims at a point that wanders over the body, up to this far from its middle."));

    private Entity target;
    private int tick, foundAt, seen = NOBODY;
    private final AimPull pull = new AimPull();

    public AimAssist() {
        super("AimAssist", "Helps your camera onto a player while you move the mouse.", Category.COMBAT, "Sword");
        instance = this;
        crystalOnly.visibleWhen(() -> mode.is(CRYSTALS));
        rightClick.visibleWhen(() -> mode.is(CRYSTALS));
        verticalOnly.visibleWhen(() -> mode.is(CRYSTALS));
        smoothness.visibleWhen(smoothen::on);
        multiply.visibleWhen(predict::on);
        Layers.onRelease(Layers.Layer.WORLD, () -> target = null);
    }

    @Override
    public void onDisable() {
        target = null;
        seen = NOBODY;
    }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        tick++;
        if (pull.released(System.nanoTime())) seen = NOBODY; // the player wants another one
        Entity next = mayHelp(p) ? target(p) : null;
        target = null;
        if (next == null) {
            seen = NOBODY;
            return;
        }
        if (next.getId() != seen) {
            seen = next.getId();
            foundAt = tick;
        }
        if (tick - foundAt >= CombatRules.ticks(reaction)) target = next;
    }

    private boolean mayHelp(LocalPlayer p) {
        if (!AnchorMacro.playing(p) || stopOnBreak.on() && mc.gameMode.isDestroying() || weapon.on() && !isWeapon(p.getMainHandItem())
                || leftClick.on() && !mc.options.keyAttack.isDown()) return false;
        return mode.is(PLAYERS) || (!crystalOnly.on() || p.isHolding(Items.END_CRYSTAL)) && (!rightClick.on() || mc.options.keyUse.isDown());
    }

    private static boolean isWeapon(ItemStack held) { return CombatRules.weapon(held) || held.is(ItemTags.SPEARS); }

    private Entity target(LocalPlayer p) {
        if (sticky.on() && seen != NOBODY) {
            Entity now = mc.level.getEntity(seen);
            if (now != null && fits(p, now)) return now;
        }
        Entity best = null;
        double least = Double.MAX_VALUE;
        for (Entity other : mode.is(PLAYERS) ? mc.level.players() : mc.level.entitiesForRendering()) {
            if (!fits(p, other) || off(p, other) > fov.dbl() / 2) continue;
            double score = priority.is(CROSSHAIR) ? off(p, other) : priority.is(HEALTH) && other instanceof Player player ? player.getHealth() + player.getAbsorptionAmount()
                : priority.is(ARMOR) && other instanceof Player player ? player.getArmorValue() : other.distanceToSqr(p);
            if (score >= least) continue;
            least = score;
            best = other;
        }
        return best;
    }

    private boolean fits(LocalPlayer p, Entity other) {
        return (mode.is(PLAYERS) ? other instanceof Player player && CombatRules.enemy(p, player) : other instanceof EndCrystal && other.isAlive())
            && other.distanceToSqr(p) <= range.dbl() * range.dbl() && (walls.on() || p.hasLineOfSight(other));
    }

    private static double off(LocalPlayer p, Entity other) {
        return CombatRules.angle(p, CombatRules.nearLine(p.getEyePosition(), p.getLookAngle(), other.getBoundingBox()));
    }

    /** Mixin hook, every frame in which the mouse steers the player, by this many units. */
    public static void frame(LocalPlayer p, double dx, double dy) {
        if (instance.target != null && (dx != 0 || dy != 0 || !instance.onRotate.on())) instance.help(p, dx * MOUSE_UNIT, dy * MOUSE_UNIT);
    }

    /** A quarter of {@code box} that wanders inside it; two sines whose times do not fit each other never repeat a path. */
    static AABB drifted(AABB box, double time, double part) {
        double x = box.getXsize() * 0.375 * part, y = box.getYsize() * 0.375 * part, z = box.getZsize() * 0.375 * part;
        return box.deflate(x, y, z).move(x * Math.sin(time * 1.7), y * Math.sin(time * 1.1 + 2), z * Math.sin(time * 2.3 + 4));
    }

    private void help(LocalPlayer p, double handYaw, double handPitch) {
        long now = System.nanoTime();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = p.getEyePosition(partial), at = target.getPosition(partial).subtract(target.position());
        if (predict.on()) at = at.add(target.position().subtract(target.xo, target.yo, target.zo).scale(multiply.dbl()));
        AABB box = target.getBoundingBox().move(at);
        if (drift.dbl() > 0) box = drifted(box, now / 1e9, drift.dbl() / 100);
        // The closest point a little inside the body: on it, there is nothing left to turn.
        Vec3 to = (stop.on() ? CombatRules.nearLine(eye, p.getLookAngle(), box.deflate(0.05)) : SilentAura.point(eye, box)).subtract(eye);
        double yaw = verticalOnly.on() && mode.is(CRYSTALS) ? 0 : Mth.wrapDegrees(Math.toDegrees(Math.atan2(to.z, to.x)) - 90 - p.getYRot());
        double pitch = (-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())) - p.getXRot()) * vertical.dbl() / 100;
        // Part of the way left per second is e^-ease with Smoothen, else a fixed number of degrees.
        double ease = smoothen.on() ? 2 + (100 - smoothness.dbl()) * 0.24 : 0;
        pull.frame(now, yaw, pitch, handYaw, handPitch, speed.dbl() * DEGREES, ease, onRotate.on(), Rotations.mouseGcd());
        if (pull.yaw != 0 || pull.pitch != 0) p.turn(pull.yaw / MOUSE_UNIT, pull.pitch / MOUSE_UNIT);
    }
}
