package dev.pitufos.client.modules.movement;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerAbilities;
import net.minecraft.util.math.Vec3d;

public final class Fly extends Module {
    private static final float VANILLA_SPEED = 0.05f;
    private static final int DOUBLE_TAP_TICKS = 7; // same window as creative

    private final HeaderSetting hFlight = add(new HeaderSetting("Flight"));
    private final ModeSetting mode = add(new ModeSetting("Mode", "Vanilla", "Vanilla", "3D", "Creative", "Jetpack", "Glide")
        .desc("Vanilla: creative-style. 3D: fly where you look. Creative: double-tap jump. Jetpack: hold jump. Glide: slow fall."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 1, 0.5, 10, 0.5).suffix("x")
        .desc("Flight speed. Sprinting doubles it, as in creative.").visibleWhen(this::hovering));
    private final NumberSetting vertical = add(new NumberSetting("Vertical Speed", 1, 0.5, 10, 0.5).suffix("x")
        .desc("Speed going up and down.").visibleWhen(this::hovering));
    private final HeaderSetting hControl = add(new HeaderSetting("Controls").visibleWhen(this::hovering));
    private final BoolSetting noInertia = add(new BoolSetting("No Inertia", false).desc("Stop as soon as the keys are released.")
        .visibleWhen(() -> mode.is("Vanilla")));
    private final BoolSetting doubleJump = add(new BoolSetting("Double Jump Toggle", true)
        .desc("Tap jump twice to stop or resume flying.").visibleWhen(this::hovering));
    private final BoolSetting antiKick = add(new BoolSetting("Anti Kick", true)
        .desc("Dips every 2 seconds so vanilla servers don't kick you for floating.").visibleWhen(this::hovering));
    private final NumberSetting maxVelocity = add(new NumberSetting("Max Velocity", 0.5, 0.1, 2, 0.1)
        .desc("Fastest the jetpack climbs, in blocks per tick.").visibleWhen(() -> mode.is("Jetpack")));
    private final NumberSetting acceleration = add(new NumberSetting("Acceleration", 0.15, 0.05, 0.5, 0.05)
        .desc("Climb speed the jetpack gains each tick.").visibleWhen(() -> mode.is("Jetpack")));
    private final NumberSetting ascend = add(new NumberSetting("Ascend", 0.3, 0.05, 1, 0.05)
        .desc("Glide speed while holding jump.").visibleWhen(() -> mode.is("Glide")));
    private final NumberSetting descend = add(new NumberSetting("Descend", 0.1, 0.05, 1, 0.05)
        .desc("Glide fall speed.").visibleWhen(() -> mode.is("Glide")));

    private boolean suspended, jumpWasDown;
    private int tapTicks;
    private float baseSpeed = VANILLA_SPEED;
    private LocalClientPlayerEntity player;
    private boolean wasFlying;
    private boolean permitted;
    private boolean granted; // we set canFly ourselves (Creative mode)
    private String activeMode;
    private int kickTicks;

    public Fly() {
        super("Fly", "Flight with several modes. Jump to rise, sneak to descend.", Category.MOVEMENT, "Air");
    }

    /** Only the hosted player needs this. Never grant or persist a flight permission in the world save. */
    private static void noFall(LocalClientPlayerEntity p) {
        var server = mc.getServer();
        if (server != null) server.executeTask(() -> {
            var host = server.getPlayerManager().get(p.getUuid());
            if (host != null) host.fallDistance = 0;
        });
    }

    @Override public void onTick() {
        var current = mc.player;
        if (current == null || mc.world == null || !current.isAlive() || current.isRiding() || current.isSpectator()) {
            release();
            return;
        }
        if (!mode.get().equals(activeMode)) {
            release();
            activeMode = mode.get();
        }
        PlayerAbilities abilities = current.abilities;
        if (current != player) {
            baseSpeed = abilities.getFlySpeed();
            suspended = false;
        }
        boolean serverCanFly = abilities.canFly && !granted;
        if (current != player || permitted != serverCanFly) {
            player = current;
            permitted = serverCanFly;
            wasFlying = abilities.flying;
        }
        if (mode.is("Creative")) {
            if (!abilities.canFly) abilities.canFly = granted = true;
            noFall(current);
            return;
        }
        var keys = current.input;
        if (tapTicks > 0) tapTicks--;
        boolean toggle = hovering() && doubleJump.on();
        if (toggle && keys.jumping && !jumpWasDown) {
            if (tapTicks > 0) {
                suspended = !suspended;
                tapTicks = 0;
            } else tapTicks = DOUBLE_TAP_TICKS;
        }
        jumpWasDown = keys.jumping;
        if (!toggle) suspended = false;

        // keep fall protection after a mid-air stop, until the player lands
        if (!suspended || !current.onGround) noFall(current);
        // Vanilla cancels flight on landing. Wait for takeoff to avoid toggling every ground tick.
        boolean fly = hovering() && !suspended && (abilities.flying || !current.onGround || keys.jumping);
        if (abilities.flying != fly) {
            abilities.flying = fly;
            if (permitted) current.syncAbilities();
        }
        // 3D sets the whole velocity itself, so vanilla's input acceleration is off
        abilities.setFlySpeed(!fly ? baseSpeed : mode.is("3D") ? 0 : VANILLA_SPEED * speed.flt());

        double x = current.velocityX, y = current.velocityY, z = current.velocityZ;
        if (mode.is("Jetpack")) {
            if (keys.jumping) current.velocityY = Math.min(y + acceleration.dbl(), maxVelocity.dbl());
            return;
        }
        if (mode.is("Glide")) {
            if (!current.onGround) current.velocityY = keys.jumping ? ascend.dbl() : -descend.dbl();
            return;
        }
        if (!fly) return;

        int up = (keys.jumping ? 1 : 0) - (keys.sneaking ? 1 : 0);
        if (mode.is("3D")) {
            int forward = (int) Math.signum(keys.movementForward);
            int right = (int) -Math.signum(keys.movementSideways);
            double boost = 0.5 * (current.isSprinting() ? 2 : 1);
            Vec3d look = current.getLookVector();
            double yaw = Math.toRadians(current.yaw);
            Vec3d move = new Vec3d(look.x * forward - Math.cos(yaw) * right, look.y * forward, look.z * forward - Math.sin(yaw) * right).normalize();
            x = move.x * boost * speed.dbl();
            y = move.y * boost * speed.dbl() + up * 0.375 * vertical.dbl();
            z = move.z * boost * speed.dbl();
        } else {
            // next tick vanilla adds 3 * flyingSpeed before moving, so aim for the difference
            if (up != 0) y = up * (0.375 * vertical.dbl() - 3 * abilities.getFlySpeed());
            else if (noInertia.on()) y = 0;
            if (noInertia.on() && keys.movementForward == 0 && keys.movementSideways == 0) x = z = 0;
        }
        // the server counts a tick as floating unless it drops more than 0.03125; it kicks after 80
        kickTicks = (kickTicks + 1) % 40;
        if (antiKick.on() && up >= 0 && kickTicks < 3 && !current.onGround) y = kickTicks == 0 ? -0.04 : kickTicks == 1 ? 0.04 : 0;
        current.velocityX = x;
        current.velocityY = y;
        current.velocityZ = z;
    }

    private boolean hovering() { return mode.is("Vanilla") || mode.is("3D"); }

    @Override public void onDisable() { release(); }

    private void release() {
        if (player != null && player == mc.player && !player.isSpectator()) {
            PlayerAbilities abilities = player.abilities;
            abilities.setFlySpeed(baseSpeed);
            if (granted) {
                abilities.canFly = abilities.creativeMode;
                abilities.flying &= abilities.canFly;
            }
            if (abilities.canFly == permitted && abilities.flying != wasFlying) {
                abilities.flying = wasFlying;
                if (permitted) player.syncAbilities();
            }
        }
        player = null;
        granted = false;
        activeMode = null;
        suspended = false;
        tapTicks = 0;
    }
}
