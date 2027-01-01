package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

public final class Twerk extends Module {
    private static Twerk instance;
    private long started;
    private double x, y, z;

    public Twerk() {
        super("Twerk", "Dance in place until you move, jump or take damage.", Category.VISUAL, "Appearance");
        instance = this;
        addBindMode();
    }

    @Override protected boolean startsWithGame() { return false; }

    @Override public void onEnable() {
        if (mc.player == null) {
            setEnabled(false);
            return;
        }
        started = System.nanoTime();
        x = mc.player.getX();
        y = mc.player.getY();
        z = mc.player.getZ();
    }

    @Override public void onTick() {
        var p = mc.player;
        if (p == null || p.hurtTime > 0 || !p.isAlive() || p.isPassenger() || p.position().distanceToSqr(x, y, z) > 1e-8) {
            setEnabled(false);
            return;
        }
        var k = p.input.keyPresses;
        if (k.forward() || k.backward() || k.left() || k.right() || k.jump() || k.shift()) setEnabled(false);
    }

    public static void pose(HumanoidRenderState state, HumanoidModel<?> m) {
        if (instance == null || !instance.isEnabled() || mc.player == null || m instanceof MiniMe
                || !(state instanceof AvatarRenderState s) || s.id != mc.player.getId()) return;
        double phase = (System.nanoTime() - instance.started) % 700_000_000L * (Math.TAU / 700_000_000L);
        float wave = (float) Math.sin(phase);
        float lean = .524f + .175f * wave;
        float bend = .35f + .073f * wave;
        // The vanilla legs are rigid. Pivot around the feet, then solve back to the shoulders.
        float hipY = 24 - 12 * (float) Math.cos(bend) * .985f;
        float hipZ = 12 * (float) Math.sin(bend);
        m.leftLeg.y = m.rightLeg.y = hipY;
        m.leftLeg.z = m.rightLeg.z = hipZ;
        m.leftLeg.xRot = m.rightLeg.xRot = -bend;
        m.leftLeg.zRot = -.17f;
        m.rightLeg.zRot = .17f;
        m.body.xRot = lean;
        m.head.y = m.body.y = hipY - 12 * (float) Math.cos(lean);
        m.head.z = m.body.z = hipZ - 12 * (float) Math.sin(lean);
        m.leftArm.y = m.rightArm.y = m.body.y + 2;
        m.leftArm.z = m.rightArm.z = m.body.z + 1;
        m.leftArm.xRot = m.rightArm.xRot = -.12f - .1f * wave;
    }
}
