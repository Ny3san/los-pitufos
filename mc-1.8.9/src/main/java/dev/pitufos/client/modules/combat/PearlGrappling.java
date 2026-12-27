package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.function.IntFunction;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Throws a pearl at the player closest to the crosshair. */
public final class PearlGrappling extends Combo {
    /** Heights on the body to aim at, from its middle, and how far off vanilla's random spread puts most pearls. */
    private static final double[] BODY = {0, -0.4, 0.4, -0.7, 0.7};
    private static final double SPREAD = 0.012;
    /** A pearl starts this far below the eyes and to the right of them. */
    private static final double BELOW = 0.1, BESIDE = 0.16;

    private final NumberSetting fov = add(new NumberSetting("FOV", 45, 1, 180, 1).suffix("°")
        .desc("How far from your crosshair a player may be. The closest one to the crosshair is picked."));
    private final NumberSetting range = add(new NumberSetting("Target Range", 40, 5, 60, 1).suffix(" blocks").desc("Farthest player to throw at."));
    private final BoolSetting predict = add(new BoolSetting("Predict", true).desc("Aims where a moving player will be, with your ping. Off: where you see them."));

    public PearlGrappling() {
        super("PearlGrappling", "Look at a player and press the bind: throws a pearl at them.", "Nether Pot", true);
        add(delay);
        addSwapBack(0, 0);
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
        PlayerEntity target = CombatRules.aimed(p, range.dbl(), fov.dbl());
        if (CombatRules.findInHotbar(p, Items.ENDER_PEARL) == CombatRules.NO_SLOT) fail("no ender pearl in your hotbar");
        else if (target == null) fail("no player in your FOV");
        else {
            Vec3d aim = predict.on() ? aim(p, target.getShape(), Track.of(target), CombatRules.late(p) + 1) : null; // thrown a tick from now
            if (aim == null) aim = aim(p, target.getShape(), tick -> new Vec3d(0, 0, 0), 0);
            if (aim == null) {
                fail("the pearl cannot reach " + target.getName());
                return;
            }
            Rotations.silent(p, p.getEyePosition(1).add(CombatRules.scale(aim, 8)), 180);
            begin(1);
        }
    }

    /** The server knows the rotation now. */
    @Override
    void step(LocalClientPlayerEntity p) {
        int pearl = CombatRules.findInHotbar(p, Items.ENDER_PEARL);
        if (pearl != CombatRules.NO_SLOT) {
            swap.to(p, pearl);
            CombatRules.useHeld(p);
        }
        end("thrown");
    }

    /** Direction whose pearl meets the target after it moved along {@code way}; null when it is out of range or a block is in between. */
    private static Vec3d aim(LocalClientPlayerEntity p, Box body, IntFunction<Vec3d> way, int late) {
        Vec3d center = CombatRules.center(body), to = center.subtract(p.getEyePosition(1));
        double far = CombatRules.flat(to);
        Vec3d from = p.getEyePosition(1).add(far == 0 ? 0 : -to.z / far * BESIDE, -BELOW, far == 0 ? 0 : to.x / far * BESIDE);
        Vec3d best = null;
        int most = 0;
        for (double up : BODY) {
            Vec3d aim = Ballistics.pearlAim(from, tick -> center.add(0, up, 0).add(way.apply(tick + late)));
            if (aim == null) continue;
            Vec3d side = aim.cross(new Vec3d(0, 1, 0)).normalize(), over = side.cross(aim);
            int hits = 0;
            for (Vec3d off : new Vec3d[] {new Vec3d(0, 0, 0), side, CombatRules.scale(side, -1), over, CombatRules.scale(over, -1)})
                if (Ballistics.pearlHits(from, aim.add(CombatRules.scale(off, SPREAD)), tick -> CombatRules.moved(body, way.apply(tick + late)),
                    (a, b) -> CombatRules.ray(a, b, false) != null)) hits++;
            if (hits > most) {
                most = hits;
                best = aim;
            }
        }
        return best;
    }
}
