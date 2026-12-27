package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.Arrays;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** Draws your sword as a knife and plays the inspects of Counter-Strike. Only on your screen, in first person and on your own model. */
public final class CsKnife extends Module {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "textures/white.png");
    private static final int FULL_LIGHT = 0xF000F0;
    /** Seconds an animation takes to give way to an attack or an item use. */
    private static final float LEAVE = 0.15f;

    // Keyframes: time, x, y, z in blocks, then yaw, pitch, roll and spin in degrees, on top of the resting pose.
    private static final int YAW = 3, ROLL = 5, SPIN = 6, CHANNELS = 7;
    /** Shows one side, turns the blade over and shows the other. */
    private static final Clip CLASSIC = new Clip(3.2f, 0.3f, 0.7f, new float[][] {
        {0, 0, 0, 0, 0, 0, 0, 0}, {0.15f, -0.24f, 0.16f, -0.1f, 42, -8, -62, 0}, {0.3f, -0.26f, 0.18f, -0.1f, 50, -4, -70, 0},
        {0.45f, -0.25f, 0.2f, -0.1f, 46, -6, 110, 0}, {0.6f, -0.26f, 0.18f, -0.1f, 50, -4, 118, 0}, {0.7f, -0.26f, 0.18f, -0.1f, 50, -4, 290, 0},
        {0.8f, -0.24f, 0.17f, -0.1f, 44, -8, 296, 0}, {1, 0, 0, 0, 0, 0, 360, 0}});
    /** Turns the knife around its ring, its pivot or the grip. */
    private static final Clip TWIRL = new Clip(2.4f, 0.4f, 0.6f, new float[][] {
        {0, 0, 0, 0, 0, 0, 0, 0}, {0.2f, -0.2f, 0.15f, -0.08f, 45, -6, -30, 0}, {0.4f, -0.22f, 0.18f, -0.08f, 50, -6, -34, 360},
        {0.6f, -0.22f, 0.18f, -0.08f, 50, -6, -34, 720}, {0.8f, -0.2f, 0.16f, -0.08f, 46, -6, -30, 1080}, {1, 0, 0, 0, 0, 0, 0, 1080}});
    private static final Clip DRAW = new Clip(0.75f, 0, 0, new float[][] {
        {0, 0.1f, -0.35f, 0.1f, 20, -40, 30, -540}, {0.6f, -0.05f, 0.05f, 0, 10, 8, -10, -40}, {1, 0, 0, 0, 0, 0, 0, 0}});

    private record Clip(float seconds, float loopFrom, float loopTo, float[][] keys) {}

    private static CsKnife instance;

    private final KeybindSetting key = add(new KeybindSetting("Inspect Key", GLFW.GLFW_KEY_H, this, this::inspect));
    private final ModeSetting skin = add(new ModeSetting("Knife Skin", "Butterfly", "None", "Butterfly", "Karambit", "Katana").desc("None keeps your sword and only adds the inspect."));
    private final ModeSetting style = add(new ModeSetting("Inspect", "Twirl", "Classic", "Twirl").desc("Hold the key to keep it going."));
    private final ModeSetting items = add(new ModeSetting("Items", "Swords", "Swords", "Weapons", "Any Item").desc("What you can inspect. Only swords become knives."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 1, 0.5, 2, 0.05).suffix("x"));
    private final NumberSetting size = add(new NumberSetting("Knife Size", 1, 0.5, 2, 0.05).suffix("x"));
    private final BoolSetting deploy = add(new BoolSetting("Deploy Animation", true).desc("Flips the knife open when you take it in your hand."));
    private final BoolSetting trail = add(new BoolSetting("Slash Trail", true).desc("A ribbon behind the blade."));
    private final NumberSetting trailLength = add(new NumberSetting("Trail Length", 140, 50, 350, 10).suffix(" ms"));

    private KnifeModel blade, upper, lower;
    private String built = "";
    private final int[] palette = {0, 0, 0xFF22242C, 0xFFB4B9C4};

    private Clip clip;
    private long started, leaving;
    private Item held;
    private int slot = -1;
    private final float[] state = new float[CHANNELS];
    private final Quaternionf turn = new Quaternionf();

    /** The last positions of both ends of the blade, in the space the hands are drawn in. */
    private final float[] ribbon = new float[64 * 6];
    private final long[] times = new long[64];
    private int next;
    private final Matrix4f matrix = new Matrix4f();
    private final Vector3f point = new Vector3f();

    public CsKnife() {
        super("CS Knife", "Your sword looks like a knife from Counter-Strike and can be inspected. Only you see it.", Category.VISUAL, "Appearance");
        instance = this;
        size.visibleWhen(() -> !skin.is("None"));
        deploy.visibleWhen(() -> !skin.is("None"));
        trailLength.visibleWhen(trail::on);
        Layers.onRelease(Layers.Layer.WORLD, this::release);
    }

    private void release() {
        blade = upper = lower = null;
        built = "";
        clip = null;
        Arrays.fill(times, 0);
    }

    @Override public void onDisable() { release(); }

    // ---- animation

    private static boolean sword(ItemStack stack) { return stack.is(ItemTags.SWORDS); }

    private boolean inspectable(ItemStack stack) {
        return !stack.isEmpty() && (sword(stack) || items.is("Any Item")
            || items.is("Weapons") && (stack.is(ItemTags.AXES) || stack.is(ItemTags.SPEARS) || stack.is(Items.MACE) || stack.is(Items.TRIDENT)));
    }

    private void inspect() {
        if (!isEnabled() || mc.player == null || mc.gui.screen() != null || mc.player.isUsingItem() || !inspectable(mc.player.getMainHandItem())) return;
        play(style.is("Twirl") ? TWIRL : CLASSIC);
    }

    private void play(Clip what) {
        clip = what;
        started = System.nanoTime();
        leaving = 0;
    }

    @Override public void onTick() {
        if (mc.player == null) return;
        ItemStack stack = mc.player.getMainHandItem();
        int now = mc.player.getInventory().getSelectedSlot();
        if (now != slot || !stack.is(held)) {
            slot = now;
            held = stack.getItem();
            clip = null;
            if (deploy.on() && !skin.is("None") && sword(stack)) play(DRAW);
        } else if (clip != null && leaving == 0 && (mc.player.swinging || mc.player.isUsingItem())) leaving = System.nanoTime();
    }

    /** Fills {@link #state} with the pose of this frame. */
    private void animate() {
        Arrays.fill(state, 0);
        if (clip == null) return;
        long now = System.nanoTime();
        float seconds = clip.seconds / speed.flt(), at = ((leaving == 0 ? now : leaving) - started) / 1e9f / seconds;
        if (leaving == 0 && clip.loopTo > 0 && at >= clip.loopTo && at < clip.loopTo + 0.1f && key.isDown()) {
            started += (long) ((clip.loopTo - clip.loopFrom) * seconds * 1e9);
            at -= clip.loopTo - clip.loopFrom;
        }
        float weight = leaving == 0 ? 1 : 1 - (now - leaving) / 1e9f / LEAVE;
        if (at >= 1 || weight <= 0) {
            clip = null;
            return;
        }
        int k = 1;
        while (clip.keys[k][0] < at) k++;
        float[] a = clip.keys[k - 1], b = clip.keys[k];
        float part = (at - a[0]) / (b[0] - a[0]), soft = part * part * (3 - 2 * part);
        for (int i = 0; i < CHANNELS; i++) {
            float value = a[i + 1] + (b[i + 1] - a[i + 1]) * (i == SPIN ? part : soft);
            // a pose that gives way takes the short way back
            state[i] = weight == 1 ? value : weight * (i < YAW ? value : (float) Math.IEEEremainder(value, 360));
        }
    }

    // ---- drawing

    /** Mixin hook for every item in first person: true when the knife was drawn instead. */
    public static boolean render(PoseStack pose, ItemStack stack, boolean left, SubmitNodeCollector out, int light) {
        return instance.isEnabled() && mc.player != null && instance.draw(pose, stack, left, out, light);
    }

    private boolean draw(PoseStack pose, ItemStack stack, boolean left, SubmitNodeCollector out, int light) {
        boolean main = stack == mc.player.getMainHandItem() || stack.is(held) && left == (mc.player.getMainArm() == HumanoidArm.LEFT);
        boolean knife = sword(stack) && !skin.is("None");
        if (!main && !knife) return false;
        if (main) animate(); else Arrays.fill(state, 0);
        if (!knife) {
            if (clip != null) turn(pose, left ? -1 : 1, 0, 0.1f, 0);
            if (trail.on() && sword(stack)) {
                // both ends of the blade in the middle of a vanilla sword
                matrix.set(pose.last().pose()).translate((left ? -1.13f : 1.13f) / 16, 0.2f, 0.07f).rotateXYZ(0, (float) Math.toRadians(left ? 90 : -90), (float) Math.toRadians(left ? -25 : 25)).scale(0.68f);
                float side = left ? -1 : 1;
                ribbon(out, side * -0.15f, -0.15f, side * 0.45f, 0.45f);
            }
            return false;
        }
        pose.pushPose();
        if (left) pose.scale(-1, 1, 1);
        turn(pose, 1, 0, 0, 0);
        // at rest: the blade up and away from you, a little to the middle, one side turned to you; an inspect turns it by itself
        float twist = 20 - 48 * Math.min(1, Math.abs(state[YAW]) / 40);
        pose.mulPose(turn.rotationYXZ((float) Math.toRadians(112), 0, (float) Math.toRadians(38)).rotateX((float) Math.toRadians(twist)));
        model(pose, stack, out, light, 0.031f);
        if (main && trail.on()) {
            matrix.set(pose.last().pose());
            float tipX = skin.is("Katana") ? 26 : skin.is("Karambit") ? 10.5f : 13, tipY = skin.is("Katana") ? 2.7f : skin.is("Karambit") ? -7.5f : -0.5f;
            ribbon(out, 2, 0, tipX, tipY);
        }
        pose.popPose();
        return true;
    }

    /** Mixin hook for the items in the hands of a model: true when the knife was drawn instead. Only yours, in F5 and in the inventory. */
    public static boolean renderOnBody(ArmedEntityRenderState state, PoseStack pose, ItemStack stack, HumanoidArm arm, SubmitNodeCollector out, int light) {
        if (!instance.isEnabled() || mc.player == null || !(state instanceof AvatarRenderState body) || body.id != mc.player.getId()
            || !sword(stack) || instance.skin.is("None")) return false;
        instance.drawOnBody(pose, stack, arm == mc.player.getMainArm(), out, light);
        return true;
    }

    /** Of an inspect only the spin shows here: its other moves bring the hand before the camera of first person. */
    private void drawOnBody(PoseStack pose, ItemStack stack, boolean main, SubmitNodeCollector out, int light) {
        if (main) animate(); else Arrays.fill(state, 0);
        pose.pushPose();
        // where vanilla holds a sword (handheld.json), then from the middle of its picture to the grip, along the blade
        pose.translate(0, 0.25f, 0.03125f);
        pose.mulPose(turn.rotationXYZ(0, (float) Math.toRadians(-90), (float) Math.toRadians(55)));
        pose.scale(0.85f, 0.85f, 0.85f);
        pose.translate(-0.3125f, -0.3125f, 0);
        pose.mulPose(turn.rotationZ((float) Math.toRadians(45)));
        model(pose, stack, out, light, 0.046f);
        pose.popPose();
    }

    /** The knife with the middle of its handle at 0, 0; {@code unit} is the size of a pixel of the model in blocks. */
    private void model(PoseStack pose, ItemStack stack, SubmitNodeCollector out, int light, float unit) {
        build();
        material(stack);
        float scale = unit * size.flt() * (skin.is("Katana") ? 0.9f : 1);
        pose.scale(scale, scale, scale);
        pose.translate(skin.is("Katana") ? 5 : 4, 0, 0); // the middle of the handle lies in the hand
        boolean shine = stack.hasFoil();
        float pivot = skin.is("Karambit") ? -11 : skin.is("Katana") ? -5 : 0, spin = state[SPIN];
        if (upper == null) {
            pose.rotateAround(turn.rotationZ((float) Math.toRadians(spin)), pivot, 0, 0);
            part(blade, pose, out, light, shine);
        } else {
            // the hand holds one handle; blade and second handle swing around the pivot, half a turn folds the knife
            part(lower, pose, out, light, shine);
            pose.mulPose(turn.rotationZ((float) Math.toRadians(spin)));
            part(blade, pose, out, light, shine);
            pose.pushPose();
            pose.mulPose(turn.rotationZ((float) Math.toRadians(90 * (1 - Math.cos(Math.toRadians(spin))))));
            part(upper, pose, out, light, shine);
            pose.popPose();
        }
    }

    private void turn(PoseStack pose, int side, float x, float y, float z) {
        pose.translate(state[0] * side, state[1], state[2]);
        pose.rotateAround(turn.rotationYXZ((float) Math.toRadians(state[YAW]) * side, (float) Math.toRadians(state[YAW + 1]), (float) Math.toRadians(state[ROLL]) * side), x, y, z);
        if (skin.is("None") && state[SPIN] != 0) pose.rotateAround(turn.rotationX((float) Math.toRadians(-state[SPIN])), x, y, z);
    }

    private void build() {
        if (built.equals(skin.get())) return;
        built = skin.get();
        boolean butterfly = skin.is("Butterfly");
        blade = butterfly ? KnifeModel.butterflyBlade() : skin.is("Karambit") ? KnifeModel.karambit() : KnifeModel.katana();
        upper = butterfly ? KnifeModel.butterflyHandle(1) : null;
        lower = butterfly ? KnifeModel.butterflyHandle(-1) : null;
    }

    /** The blade keeps the colour of the sword, so you still see what you hold. */
    private void material(ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        palette[0] = switch (id.substring(0, Math.max(0, id.indexOf('_')))) {
            case "wooden" -> 0xFFA57C48;
            case "stone" -> 0xFF8F9094;
            case "copper" -> 0xFFD27F58;
            case "golden" -> 0xFFF2CC3E;
            case "diamond" -> 0xFF4FD6CE;
            case "netherite" -> 0xFF4C474F;
            default -> 0xFFD3D8DF;
        };
        palette[1] = Colors.lerp(palette[0], 0xFFFFFFFF, 0.45f) | 0xFF000000;
    }

    private void part(KnifeModel model, PoseStack pose, SubmitNodeCollector out, int light, boolean shine) {
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (p, v) -> model.emit(p, v, palette, light));
        if (shine) out.order(1).submitCustomGeometry(pose, RenderTypes.entityGlint(), (p, v) -> model.emit(p, v, palette, light));
    }

    /** Adds the blade of this frame while it moves, and draws what is left of the last ones. */
    private void ribbon(SubmitNodeCollector out, float baseX, float baseY, float tipX, float tipY) {
        long now = System.nanoTime(), age = trailLength.intValue() * 1_000_000L;
        if (mc.player.swinging || clip != null && state[SPIN] % 360 != 0) {
            int o = next * 6;
            store(o, matrix.transformPosition(baseX, baseY, 0, point));
            store(o + 3, matrix.transformPosition(tipX, tipY, 0, point));
            times[next] = now;
            next = (next + 1) % times.length;
        }
        if (now - times[(next + times.length - 1) % times.length] > age) return;
        int glow = Colors.lerp(sword(mc.player.getMainHandItem()) && !skin.is("None") ? palette[1] : 0xFFFFFFFF, 0xFFFFFFFF, 0.4f);
        int newest = next;
        out.order(1).submitCustomGeometry(new PoseStack(), RenderTypes.entityTranslucentEmissive(WHITE), (p, v) -> {
            for (int i = 1; i < times.length; i++) {
                int a = (newest + times.length - i) % times.length, b = (newest + times.length - i - 1) % times.length;
                if (now - times[b] > age || times[a] - times[b] > 100_000_000L || times[a] < times[b]) return;
                int near = Colors.mulAlpha(glow | 0xFF000000, 0.5f * (1 - (float) (now - times[a]) / age)), far = Colors.mulAlpha(glow | 0xFF000000, 0.5f * (1 - (float) (now - times[b]) / age));
                corner(p, v, a * 6, near & 0xFFFFFF);
                corner(p, v, a * 6 + 3, near);
                corner(p, v, b * 6 + 3, far);
                corner(p, v, b * 6, far & 0xFFFFFF);
            }
        });
    }

    private void store(int o, Vector3f at) {
        ribbon[o] = at.x;
        ribbon[o + 1] = at.y;
        ribbon[o + 2] = at.z;
    }

    private void corner(PoseStack.Pose p, VertexConsumer v, int o, int color) {
        v.addVertex(p, ribbon[o], ribbon[o + 1], ribbon[o + 2]).setColor(color).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_LIGHT).setNormal(p, 0, 1, 0);
    }
}
