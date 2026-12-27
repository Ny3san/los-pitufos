package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** A burst of particles where you hit someone. Only on your screen. */
public final class HitParticles extends Module {
    private static HitParticles instance;

    private final ModeSetting type = add(new ModeSetting("Particle", "Crit", "Crit", "Magic Crit", "Spark", "Flame", "Soul Flame", "End Rod", "Totem", "Heart", "Dust"));
    private final NumberSetting amount = add(new NumberSetting("Amount", 10, 1, 40, 1));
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
        instance = this;
    }

    /** Mixin hook: before the hit, while the charge and the fall that make a crit are still there. */
    public static void hit(Entity target) { if (instance.isEnabled() && mc.level != null && mc.player != null) instance.burst(target); }

    private void burst(Entity target) {
        if (targets.is("Players") && !(target instanceof Player) || targets.is("Living") && !(target instanceof LivingEntity)) return;
        if (onlyCrits.on() && !crit()) return;
        Vec3 eye = mc.player.getEyePosition(), middle = target.getBoundingBox().getCenter(), from = middle;
        if (origin.is("Impact")) from = mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target ? hit.getLocation() : target.getBoundingBox().clip(eye, middle).orElse(middle);
        ParticleOptions particle = particle();
        double speed = spread.dbl() * speed();
        var random = ThreadLocalRandom.current();
        Vec3 out = eye.subtract(from).normalize().scale(0.8); // back towards you, not into the target
        for (int i = 0; i < amount.intValue(); i++) {
            Vec3 way = out.add(random.nextGaussian() * 0.6, random.nextGaussian() * 0.6 + 0.25, random.nextGaussian() * 0.6)
                .normalize().scale(speed * random.nextDouble(0.6, 1));
            mc.level.addParticle(particle, from.x + random.nextDouble(-0.12, 0.12), from.y + random.nextDouble(-0.12, 0.12), from.z + random.nextDouble(-0.12, 0.12),
                way.x, way.y, way.z);
        }
    }

    private static boolean crit() {
        var p = mc.player;
        return p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater() && !p.isPassenger() && !p.isSprinting();
    }

    private ParticleOptions particle() {
        return switch (type.get()) {
            case "Magic Crit" -> ParticleTypes.ENCHANTED_HIT;
            case "Spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "Flame" -> ParticleTypes.FLAME;
            case "Soul Flame" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "End Rod" -> ParticleTypes.END_ROD;
            case "Totem" -> ParticleTypes.TOTEM_OF_UNDYING;
            case "Heart" -> ParticleTypes.HEART;
            case "Dust" -> new DustParticleOptions(color.argb() & 0xFFFFFF, size.flt());
            default -> ParticleTypes.CRIT;
        };
    }

    /** Every particle reads its speed in its own way. */
    private double speed() {
        return switch (type.get()) {
            case "Spark" -> 0.16;
            case "Flame", "Soul Flame" -> 0.04;
            case "End Rod" -> 0.1;
            case "Totem" -> 0.45;
            default -> 0.8;
        };
    }
}
