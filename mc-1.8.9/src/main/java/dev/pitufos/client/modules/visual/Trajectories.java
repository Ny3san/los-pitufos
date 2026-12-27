package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BinaryOperator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EnderPearlEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PotionItem;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;

/** Flight path of the projectile in hand. shortcut: no water drag. */
public final class Trajectories extends Module {
    /** How an item flies: {@code tilt} is added to the pitch, {@code arrow} passes blocks without a collision, such as tall grass. */
    private record Shot(double speed, double gravity, float tilt, boolean arrow) {}

    private static final Shot THROWN = new Shot(1.5, 0.03, 0, false), POTION = new Shot(0.5, 0.05, -20, false), EXPERIENCE = new Shot(0.7, 0.07, -20, false);
    private static final int MAX_TICKS = 200;
    /** Part of a flight tick over which the line leaves the hand and joins the real path. */
    private static final double HAND = 5;
    private static final double DRAG = 0.99, MARGIN = 0.3, MARK = 0.12;

    private final BoolSetting fullDraw = add(new BoolSetting("Full Draw Preview", true).desc("Shows a fully drawn shot while the bow is not drawn yet."));
    private final NumberSetting width = add(new NumberSetting("Line Width", 2, 0.5, 8, 0.5));
    private final ColorSetting color = add(new ColorSetting("Path Color", "#FFFFFF"));
    private final ColorSetting targetColor = add(new ColorSetting("Target Color", "#FF5555").desc("When the shot meets a player or mob."));
    private final BoolSetting pearls = add(new BoolSetting("Pearls In Flight", true)
        .desc("Where thrown pearls land, yours and others'. Servers show them up to about 64 blocks away."));
    private final ColorSetting pearlColor = add(new ColorSetting("Pearl Color", "#C77DFF"));
    /** Paths of the pearls in the air, rebuilt every tick. */
    private final List<List<Vec3d>> flights = new ArrayList<>();
    /** The last path and what it was computed for: a still camera costs nothing until the next tick. */
    private List<Vec3d> path;
    private Entity hit;
    private Shot lastShot;
    private double lastX, lastY, lastZ;
    private float lastYaw, lastPitch;
    private long lastTime;

    public Trajectories() {
        super("Trajectories", "Shows where your arrow, pearl or potion will land.", Category.VISUAL, "World");
        pearlColor.visibleWhen(pearls::on);
    }

    @Override public void onDisable() {
        path = null;
        hit = null;
        flights.clear();
    }

    /** One tick after the other: it moves, then slows down and falls. */
    private static List<Vec3d> path(Vec3d at, Vec3d speed, double gravity, BinaryOperator<Vec3d> stop) {
        List<Vec3d> out = new ArrayList<>();
        out.add(at);
        for (int tick = 0; tick < MAX_TICKS && at.y > -8; tick++) {
            Vec3d to = at.add(speed), end = stop.apply(at, to);
            out.add(end == null ? to : end);
            if (end != null) break;
            at = to;
            speed = new Vec3d(speed.x * DRAG, speed.y * DRAG - gravity, speed.z * DRAG);
        }
        return out;
    }

    @Override public void onTick() {
        flights.clear();
        if (!pearls.on() || mc.world == null || mc.player == null) return;
        // Pearls in water are stasis chambers: they bob forever and land nowhere.
        for (Entity e : mc.world.getEntities()) if (e instanceof EnderPearlEntity && !e.isInWater())
            flights.add(path(new Vec3d(e.x, e.y, e.z), new Vec3d(e.velocityX, e.velocityY, e.velocityZ), THROWN.gravity, (from, to) -> {
                HitResult block = mc.world.rayTrace(from, to);
                return block == null ? null : block.facePos;
            }));
    }

    private Shot shot(ItemStack stack) {
        if (stack == null) return null;
        Item item = stack.getItem();
        if (item == Items.BOW) {
            float drawn = mc.player.hasItemInUse() ? mc.player.getItemUseTimer() / 20f : -1, power = drawn < 0 ? fullDraw.on() ? 1 : 0 : Math.min(1, (drawn * drawn + drawn * 2) / 3);
            return power < 0.1f ? null : new Shot(power * 3, 0.05, 0, true);
        }
        if (item == Items.SNOWBALL || item == Items.ENDER_PEARL || item == Items.EGG) return THROWN;
        if (item == Items.EXPERIENCE_BOTTLE) return EXPERIENCE;
        return item instanceof PotionItem && PotionItem.isSplashPotion(stack.getMetadata()) ? POTION : null;
    }

    @Override public void onRender3d() {
        Shot shot = shot(mc.player.getItemInHand());
        if (shot == null && flights.isEmpty()) return;
        Render3D.begin(true, width.flt());
        for (int f = 0; f < flights.size(); f++) {
            List<Vec3d> flight = flights.get(f);
            for (int i = 1; i < flight.size(); i++) {
                Vec3d a = flight.get(i - 1), b = flight.get(i);
                Render3D.line(a.x, a.y, a.z, b.x, b.y, b.z, pearlColor.argb());
            }
            mark(flight.getLast(), pearlColor.argb());
        }
        if (shot != null) held(shot);
        Render3D.end();
    }

    private static void mark(Vec3d end, int argb) { Render3D.outline(end.x - MARK, end.y - MARK, end.z - MARK, end.x + MARK, end.y + MARK, end.z + MARK, argb); }

    private void held(Shot shot) {
        var p = mc.player;
        double x = EspDraw.x(p), y = EspDraw.y(p) + p.getEyeHeight(), z = EspDraw.z(p);
        float part = EspDraw.partial(), yaw = p.lastYaw + (p.yaw - p.lastYaw) * part, pitch = p.lastPitch + (p.pitch - p.lastPitch) * part;
        if (path == null || mc.world.getTime() != lastTime || !shot.equals(lastShot) || x != lastX || y != lastY || z != lastZ || yaw != lastYaw || pitch != lastPitch) {
            compute(shot, x, y, z, yaw, pitch);
            lastTime = mc.world.getTime();
            lastShot = shot;
            lastX = x;
            lastY = y;
            lastZ = z;
            lastYaw = yaw;
            lastPitch = pitch;
        }
        // Seen from the eye the path would be a point: start it at the hand.
        double handX = -Math.cos(Math.toRadians(yaw)) * 0.14, handZ = -Math.sin(Math.toRadians(yaw)) * 0.14;
        int argb = hit == null ? color.argb() : targetColor.argb();
        for (int i = 1; i < path.size(); i++) {
            Vec3d a = path.get(i - 1), b = path.get(i);
            double from = Math.max(0, 1 - (i - 1) / HAND), to = i == path.size() - 1 ? 0 : Math.max(0, 1 - i / HAND);
            Render3D.line(a.x + handX * from, a.y - 0.15 * from, a.z + handZ * from, b.x + handX * to, b.y - 0.15 * to, b.z + handZ * to, argb);
        }
        if (hit == null) {
            mark(path.getLast(), argb);
            return;
        }
        double wide = hit.width / 2, hx = EspDraw.x(hit), hy = EspDraw.y(hit), hz = EspDraw.z(hit);
        Render3D.outline(hx - wide, hy, hz - wide, hx + wide, hy + hit.height, hz + wide, argb);
    }

    /** As the constructors of ThrownEntity and ArrowEntity: a little to the right and below the eye, and the tilt changes the height only. */
    private void compute(Shot shot, double x, double y, double z, float yaw, float pitch) {
        double side = Math.toRadians(yaw), up = Math.toRadians(pitch), flat = Math.cos(up);
        Vec3d way = new Vec3d(-Math.sin(side) * flat, -Math.sin(Math.toRadians(pitch + shot.tilt)), Math.cos(side) * flat).normalize();
        hit = null;
        path = path(new Vec3d(x - Math.cos(side) * 0.16, y - 0.1, z - Math.sin(side) * 0.16), new Vec3d(way.x * shot.speed, way.y * shot.speed, way.z * shot.speed), shot.gravity,
            (from, to) -> stop(shot, from, to));
    }

    private Vec3d stop(Shot shot, Vec3d from, Vec3d to) {
        HitResult block = shot.arrow ? mc.world.rayTrace(from, to, false, true, false) : mc.world.rayTrace(from, to);
        Vec3d end = block == null ? null : block.facePos;
        double nearest = from.squaredDistanceTo(end == null ? to : end);
        Box way = Box.of(from.x, from.y, from.z, to.x, to.y, to.z).grown(1, 1, 1);
        for (Entity entity : mc.world.getEntities(mc.player, way)) {
            if (!entity.hasCollision()) continue;
            HitResult touch = entity.getShape().grown(MARGIN, MARGIN, MARGIN).clip(from, to);
            if (touch == null || from.squaredDistanceTo(touch.facePos) >= nearest) continue;
            nearest = from.squaredDistanceTo(touch.facePos);
            end = touch.facePos;
            hit = entity;
        }
        return end;
    }
}
