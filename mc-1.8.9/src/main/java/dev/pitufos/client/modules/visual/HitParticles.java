package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.entity.particle.ParticleType;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;

/** A burst of particles where you hit someone. Only on your screen. */
public final class HitParticles extends Module {
    private final ModeSetting type = add(new ModeSetting("Particle", "Crit", "Crit", "Magic Crit", "Flame", "Heart", "Dust"));
    private final NumberSetting amount = add(new NumberSetting("Amount", 10, 1, 40, 1).whole());
    private final NumberSetting spread = add(new NumberSetting("Spread", 1, 0.25, 3, 0.25).suffix("x").desc("How far they fly."));
    private final ModeSetting origin = add(new ModeSetting("Origin", "Impact", "Impact", "Body").desc("Impact: the point you hit. Body: the middle of the target."));
    private final ModeSetting targets = add(new ModeSetting("Targets", "Living", "Living", "Players", "All"));
    private final BoolSetting onlyCrits = add(new BoolSetting("Only Crits", false));
    private final ColorSetting color = add(new ColorSetting("Dust Color", "#FF453A"));
    private final NumberSetting size = add(new NumberSetting("Dust Size", 1, 0.5, 2, 0.1));

    public HitParticles() {
        super("Hit Particles", "Particles where you hit someone. Only you see them.", Category.VISUAL, "World");
        color.visibleWhen(() -> type.is("Dust"));
        size.visibleWhen(() -> type.is("Dust"));
    }

    @Override public void onAttack(Entity target) {
        if (targets.is("Players") && !(target instanceof PlayerEntity) || targets.is("Living") && !(target instanceof LivingEntity)) return;
        if (onlyCrits.on() && !crit()) return;
        Box box = target.getShape();
        Vec3d eye = mc.player.getEyePosition(1), middle = new Vec3d((box.minX + box.maxX) / 2, (box.minY + box.maxY) / 2, (box.minZ + box.maxZ) / 2), from = middle;
        if (origin.is("Impact")) {
            HitResult hit = mc.crosshairTarget != null && mc.crosshairTarget.entity == target ? mc.crosshairTarget : box.clip(eye, middle);
            if (hit != null) from = hit.facePos;
        }
        ParticleType particle = switch (type.get()) {
            case "Magic Crit" -> ParticleType.CRIT_MAGIC;
            case "Flame" -> ParticleType.FLAME;
            case "Heart" -> ParticleType.HEART;
            case "Dust" -> ParticleType.REDSTONE;
            default -> ParticleType.CRIT;
        };
        // every particle reads its speed in its own way
        double speed = spread.dbl() * (type.is("Flame") ? 0.04 : type.is("Dust") ? 0.08 : 0.8);
        var random = ThreadLocalRandom.current();
        Vec3d out = eye.subtract(from).normalize(); // back towards you, not into the target
        for (int i = 0; i < amount.intValue(); i++) {
            Vec3d way = new Vec3d(out.x * 0.8 + random.nextGaussian() * 0.6, out.y * 0.8 + random.nextGaussian() * 0.6 + 0.25, out.z * 0.8 + random.nextGaussian() * 0.6).normalize();
            double fast = speed * random.nextDouble(0.6, 1), x = from.x + random.nextDouble(-0.12, 0.12), y = from.y + random.nextDouble(-0.12, 0.12), z = from.z + random.nextDouble(-0.12, 0.12);
            Particle p = mc.particleManager.addParticle(particle.getId(), x, y, z, way.x * fast, way.y * fast, way.z * fast);
            if (p == null || !type.is("Dust")) continue;
            // redstone dust takes a colour in the place of its speed
            p.setColor((color.rgb() >> 16 & 255) / 255f, (color.rgb() >> 8 & 255) / 255f, (color.rgb() & 255) / 255f);
            p.multiplySize(size.flt());
            p.velocityX = way.x * fast;
            p.velocityY = way.y * fast;
            p.velocityZ = way.z * fast;
        }
    }

    private static boolean crit() {
        var p = mc.player;
        return p.fallDistance > 0 && !p.onGround && !p.isClimbing() && !p.isInWater() && !p.isRiding() && !p.hasStatusEffect(StatusEffect.BLINDNESS);
    }
}
