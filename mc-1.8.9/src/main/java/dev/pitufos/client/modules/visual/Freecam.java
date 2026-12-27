package dev.pitufos.client.modules.visual;

import dev.pitufos.client.mixin.MinecraftAccessor;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.entity.living.player.Input;
import net.minecraft.client.entity.living.player.KeyboardInput;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.entity.living.player.RemoteClientPlayerEntity;
import net.minecraft.client.options.KeyBinding;

/** The game draws the world from {@link #body}, a player nobody else knows. Yours stays where it is and hears no keys. */
public final class Freecam extends Module {
    private final NumberSetting speed, boost;
    private final BoolSetting stopOnHit;
    private static Freecam active;
    private LocalClientPlayerEntity owner;
    private Input original, controls;
    private final Input idle = new Input();
    private RemoteClientPlayerEntity body;
    private float yaw, pitch;
    private int lastHurt;
    /** View of the player during a frame, or -1. */
    private static int perspective = -1;

    public Freecam() {
        super("Freecam", "Move the camera freely. Jump to rise, sneak to descend, sprint to boost.", Category.VISUAL, "World");
        addBindMode();
        speed = add(new NumberSetting("Speed", 1, 0.1, 5, 0.1).suffix("x"));
        boost = add(new NumberSetting("Sprint boost", 3, 1, 10, 0.5).suffix("x"));
        stopOnHit = add(new BoolSetting("Stop When Hit", true).desc("Returns to your body as soon as you take damage."));
    }

    public static Freecam active() { return active != null && active.owner == mc.player && active.owner.world == mc.world ? active : null; }

    @Override public void onEnable() {
        if (mc.player == null || mc.world == null || mc.getCamera() != mc.player) {
            setEnabled(false);
            return;
        }
        owner = mc.player;
        lastHurt = owner.damagedTimer;
        original = owner.input;
        owner.input = idle;
        controls = new KeyboardInput(mc.options);
        yaw = owner.yaw;
        pitch = owner.pitch;
        body = new RemoteClientPlayerEntity(mc.world, owner.getGameProfile());
        move(owner.x, owner.y + owner.getEyeHeight() - body.getEyeHeight(), owner.z);
        stay();
        active = this;
        mc.worldRenderer.onViewChanged(); // from third person the camera jumps
    }

    @Override public void onDisable() {
        active = null;
        if (owner != null && owner.input == idle) owner.input = original;
        owner = null;
        original = controls = null;
        body = null;
    }

    private void move(double x, double y, double z) {
        body.x = x;
        body.y = y;
        body.z = z;
    }

    private void stay() {
        body.lastX = body.prevX = body.x;
        body.lastY = body.prevY = body.y;
        body.lastZ = body.prevZ = body.z;
    }

    private static void suppress(KeyBinding key) {
        while (key.consumeClick()) { }
        KeyBinding.set(key.getKeyCode(), false);
    }

    @Override public void onPreTick() {
        if (active() != this || mc.screen != null) return;
        suppress(mc.options.attackKey);
        suppress(mc.options.useKey);
        suppress(mc.options.pickItemKey);
    }

    @Override public void onTick() {
        if (active() != this || !owner.isAlive() || owner.input != idle || mc.getCamera() != owner) {
            setEnabled(false);
            return;
        }
        boolean hit = owner.damagedTimer > lastHurt; // it only counts down between two hits
        lastHurt = owner.damagedTimer;
        if (hit && stopOnHit.on()) {
            setEnabled(false);
            return;
        }
        stay();
        if (mc.screen != null || mc.isPaused()) return;
        controls.tick();
        double side = controls.movementSideways, ahead = controls.movementForward, up = (controls.jumping ? 1 : 0) - (controls.sneaking ? 1 : 0);
        if (controls.sneaking) { // the game already slowed them down
            side /= 0.3;
            ahead /= 0.3;
        }
        double length = Math.sqrt(side * side + ahead * ahead + up * up);
        if (length == 0) return;
        double step = speed.dbl() * (mc.options.sprintKey.isPressed() ? boost.dbl() : 1) / length, sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        move(body.x + (side * cos - ahead * sin) * step, body.y + up * step, body.z + (ahead * cos + side * sin) * step);
    }

    public void turn(float dx, float dy) {
        yaw += dx * 0.15f;
        pitch = Math.max(-90, Math.min(90, pitch - dy * 0.15f));
    }

    /** Mixin hook: the world of this frame is about to be drawn. */
    public static void beginFrame() {
        Freecam f = active();
        if (f == null) return;
        f.body.yaw = f.body.lastYaw = f.body.headYaw = f.body.lastHeadYaw = f.yaw;
        f.body.pitch = f.body.lastPitch = f.pitch;
        perspective = mc.options.perspective;
        mc.options.perspective = 0;
        ((MinecraftAccessor) mc).pitufos$camera(f.body);
    }

    public static void endFrame() {
        if (perspective < 0) return;
        mc.options.perspective = perspective;
        perspective = -1;
        ((MinecraftAccessor) mc).pitufos$camera(mc.player);
    }

    /** Between {@link #beginFrame} and {@link #endFrame}. */
    public static boolean drawing() { return perspective >= 0; }
}
