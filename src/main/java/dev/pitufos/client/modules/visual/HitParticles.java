package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** A burst of particles where you hit someone. Only on your screen. */
public final class HitParticles extends Module {
    private static HitParticles instance;

    private final ModeSetting type = add(new ModeSetting("Particle", "Crit", "Crit", "Magic Crit", "Spark", "Flame", "Soul Flame", "End Rod", "Totem", "Heart", "Dust"));
    private final NumberSetting amount = add(new NumberSetting("Amount", 10, 1, 40, 1).whole());
    private final NumberSetting spread = add(new NumberSetting("Spread", 1, 0.25, 3, 0.25).suffix("x").desc("How far they fly."));
    private final NumberSetting lifetime = add(new NumberSetting("Lifetime", 0, 0, 5000, 50).whole().suffix("ms").desc("How long they stay. 0 leaves each particle its own time."));
    private final ModeSetting origin = add(new ModeSetting("Origin", "Impact", "Impact", "Body").desc("Impact: the point you hit. Body: the middle of the target."));
    private final ModeSetting targets = add(new ModeSetting("Targets", "Living", "Living", "Players", "All"));
    private final BoolSetting onlyCrits = add(new BoolSetting("Only Crits", false));
    private final BoolSetting totemPop = add(new BoolSetting("Totem Pop", true).desc("Twice as many when another player loses a totem."));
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

    /** The server showed {@code p} using up a totem. Your own would cover your view. */
    public static void popped(Player p) {
        if (instance.isEnabled() && instance.totemPop.on() && p != mc.player) instance.emit(p.getBoundingBox().getCenter(), Vec3.ZERO, instance.amount.intValue() * 2);
    }

    private void burst(Entity target) {
        if (targets.is("Players") && !(target instanceof Player) || targets.is("Living") && !(target instanceof LivingEntity)) return;
        if (onlyCrits.on() && !crit()) return;
        Vec3 eye = mc.player.getEyePosition(), middle = target.getBoundingBox().getCenter(), from = middle;
        if (origin.is("Impact")) from = mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target ? hit.getLocation() : target.getBoundingBox().clip(eye, middle).orElse(middle);
        emit(from, eye.subtract(from).normalize().scale(0.8), amount.intValue()); // back towards you, not into the target
    }

    private void emit(Vec3 from, Vec3 out, int count) {
        ParticleOptions particle = particle();
        double speed = spread.dbl() * speed();
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            Vec3 way = out.add(random.nextGaussian() * 0.6, random.nextGaussian() * 0.6 + 0.25, random.nextGaussian() * 0.6)
                .normalize().scale(speed * random.nextDouble(0.6, 1));
            var made = mc.particleEngine.createParticle(particle, from.x + random.nextDouble(-0.12, 0.12), from.y + random.nextDouble(-0.12, 0.12), from.z + random.nextDouble(-0.12, 0.12),
                way.x, way.y, way.z);
            if (made != null && lifetime.intValue() > 0) made.setLifetime(lifetime.intValue() / 50);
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

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Identifier texture = Identifier.withDefaultNamespace("textures/particle/" + switch (type.get()) {
            case "Magic Crit" -> "enchanted_hit";
            case "Spark" -> "glow";
            case "Flame" -> "flame";
            case "Soul Flame" -> "soul_fire_flame";
            case "End Rod", "Totem" -> "glitter_7";
            case "Heart" -> "heart";
            case "Dust" -> "generic_7";
            default -> "critical_hit";
        } + ".png");
        int argb = type.is("Dust") ? color.argb() | 0xFF000000 : type.is("Totem") ? 0xFFB8E04A : 0xFFFFFFFF;
        float side = 6 * (type.is("Dust") ? size.flt() : 1), age = System.currentTimeMillis() % 1100 / 1100f;
        Preview.scene(c, x, y, w, () -> {
            int feet = y + Preview.FLOOR + 6;
            Preview.doll(c, x + w / 2, feet, 2);
            float middleY = feet - (origin.is("Impact") ? 46 : 32);
            for (int i = 0; i < amount.intValue(); i++) {
                double angle = i * 2.39996; // the golden angle spreads them evenly
                float away = (float) Math.sqrt(age) * spread.flt() * 34 * (0.6f + 0.4f * (i * 7 % 10) / 10);
                var pose = c.pose();
                pose.pushMatrix();
                pose.translate(x + w / 2f + (float) Math.cos(angle) * away, middleY + (float) Math.sin(angle) * away);
                pose.scale(side / 8, side / 8);
                c.blit(RenderPipelines.GUI_TEXTURED, texture, -4, -4, 0, 0, 8, 8, 8, 8, 8, 8, Colors.mulAlpha(argb, 1 - age * age));
                pose.popMatrix();
            }
        });
    }
}
