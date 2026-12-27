package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;

/** The mouse turns only the camera. The player keeps looking, walking and hitting the old way. */
public final class FreeLook extends Module {
    private static final int BEHIND = 1;
    private static FreeLook active;
    private final BoolSetting thirdPerson;
    private LocalClientPlayerEntity owner;
    /** View to go back to, -1 when it was not changed. */
    private int before = -1;
    private float yaw, pitch;
    /** What the player really looks at while the camera's angles are on them. */
    private float ownYaw, ownLastYaw, ownPitch, ownLastPitch;
    private boolean applied;

    public FreeLook() {
        super("FreeLook", "Look around without turning your player. Nothing changes for the server.", Category.VISUAL, "World");
        addBindMode("Hold");
        thirdPerson = add(new BoolSetting("Third Person", true).desc("Shows you from behind meanwhile."));
    }

    public static FreeLook active() {
        return active != null && active.owner == mc.player && mc.getCamera() == mc.player && Freecam.active() == null ? active : null;
    }

    @Override public void onEnable() {
        owner = mc.player;
        if (owner == null) {
            setEnabled(false);
            return;
        }
        yaw = owner.yaw;
        pitch = owner.pitch;
        if (thirdPerson.on() && mc.options.perspective != BEHIND) {
            before = mc.options.perspective;
            mc.options.perspective = BEHIND;
            mc.worldRenderer.onViewChanged(); // the chunks behind the player
        }
        active = this;
    }

    @Override public void onDisable() {
        // F5 meanwhile was the player's choice
        if (before >= 0 && mc.options.perspective == BEHIND) {
            mc.options.perspective = before;
            mc.worldRenderer.onViewChanged();
        }
        before = -1;
        active = null;
        owner = null;
    }

    @Override public void onTick() { if (owner != mc.player) setEnabled(false); }

    public void turn(float dx, float dy) {
        yaw += dx * 0.15f;
        pitch = Math.max(-90, Math.min(90, pitch - dy * 0.15f));
    }

    /** Mixin hook: puts the angles of the camera on the player, for as long as the game asks them for the view. */
    public static void apply() {
        FreeLook f = active();
        if (f == null || f.applied) return;
        f.applied = true;
        var p = f.owner;
        f.ownYaw = p.yaw;
        f.ownLastYaw = p.lastYaw;
        f.ownPitch = p.pitch;
        f.ownLastPitch = p.lastPitch;
        p.yaw = p.lastYaw = f.yaw;
        p.pitch = p.lastPitch = f.pitch;
    }

    /** True when the angles of the camera were on the player. */
    public static boolean restore() {
        FreeLook f = active;
        if (f == null || !f.applied) return false;
        f.applied = false;
        var p = f.owner;
        p.yaw = f.ownYaw;
        p.lastYaw = f.ownLastYaw;
        p.pitch = f.ownPitch;
        p.lastPitch = f.ownLastPitch;
        return true;
    }
}
