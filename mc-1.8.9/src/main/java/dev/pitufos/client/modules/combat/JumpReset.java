package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.Setting;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Jumps with the hit that knocks the player back, or measures how well the player does it. */
public final class JumpReset extends Module {
    private static final String AUTO = "Auto", TRAINING = "Training";
    /** Latest jump that is compared, in ticks, and how far off the camera an attacker still counts as looked at. */
    private static final int LATEST = 3, TARGET_DEGREES = 60;
    /** Knockback lifts a player by more than this. */
    private static final double LIFT = 0.2;

    { addBindMode(); }
    private final NumberSetting chance = add(new NumberSetting("Chance", 50, 0, 100, 1).suffix("%").desc("How many of the hits you take make you jump."));
    private final NumberSetting accuracy = add(new NumberSetting("Accuracy", 40, 0, 100, 1).suffix("%")
        .desc("How many of those jumps come in time. The others come a tick or more too late and do nothing."));
    private final BoolSetting onlyTargeting = add(new BoolSetting("Only When Targeting", false).desc("Only jumps while you look to where the hit came from."));
    private final BoolSetting waterCheck = add(new BoolSetting("Water Check", false).desc("Does not jump while you touch water."));
    { addExtras(); }
    private final ModeSetting mode = add(new ModeSetting("Mode", AUTO, AUTO, TRAINING)
        .desc("Auto: jumps for you. Training: you jump, it shows how long before or after the hit."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 0, 0, LATEST * 50)
        .desc("Random time after the hit. Above 0 you are usually in the air already, and nothing happens."));

    private int tick, jumpAt = -1, hitTick = -1, jumpTick = -10;
    private boolean jumping;

    public JumpReset() {
        super("JumpReset", "Jumps when a player or mob hits you on the ground, for less knockback.", Category.COMBAT, "Sword");
        for (Setting<?> auto : new Setting<?>[] {delay, chance, accuracy, onlyTargeting, waterCheck}) auto.visibleWhen(() -> mode.is(AUTO));
    }

    @Override public void onDisable() { jumpAt = hitTick = -1; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        if (!CombatRules.playing(p)) {
            jumpAt = hitTick = -1;
            return;
        }
        if (hurtNow(p)) {
            if (!mode.is(AUTO)) hitTick = tick;
            else if ((!waterCheck.on() || !p.isInWater())
                    // The knockback goes straight away from the attacker, whom this version does not name.
                    && (!onlyTargeting.on() || CombatRules.yawOff(p, new Vec3d(p.x - p.velocityX, p.y, p.z - p.velocityZ)) <= TARGET_DEGREES)
                    && CombatRules.roll(chance)) jumpAt = tick + CombatRules.ticks(delay) + (CombatRules.roll(accuracy) ? 0 : 1 + ThreadLocalRandom.current().nextInt(LATEST));
        }
        if (jumpAt != tick) return;
        jumpAt = -1;
        if (p.onGround) KeyTaps.jump = 1;
    }

    /** Training: compares the tick of the jump key with the tick of the hit. */
    @Override
    public void onTick() {
        LocalClientPlayerEntity p = mc.player;
        if (p == null) return;
        boolean was = jumping;
        jumping = p.input.jumping;
        if (jumping && !was) jumpTick = tick;
        if (hitTick < 0 || !mode.is(TRAINING)) return;
        String result = verdict(jumpTick - hitTick);
        if (result == null && tick - hitTick < LATEST) return;
        mc.gui.setOverlayMessage("Jump Reset: " + (result == null ? "no jump" : result), false);
        hitTick = -1;
    }

    /** What a jump this many ticks after the hit is called; null outside the compared range of -1 to +3. */
    private static String verdict(int offset) {
        if (offset < -1 || offset > LATEST) return null;
        return offset == 0 ? "perfect" : offset < 0 ? "early (-50 ms)" : "late (+" + offset * 50 + " ms)";
    }

    /** A hit with knockback arrived since the last tick: on the ground nothing else pushes upwards. */
    private static boolean hurtNow(LocalClientPlayerEntity p) {
        return p.damagedTimer > 0 && p.damagedTimer == p.damagedTime && p.onGround && p.velocityY > LIFT;
    }
}
