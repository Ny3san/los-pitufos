package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.ItemGlint;
import dev.pitufos.client.render.SwordTrail;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

/** Draws your sword as a knife and plays the inspects of Counter-Strike. Only on your screen, in first person and on your own model. */
public final class CsKnife extends Module {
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

    /** Size, then in pixels of the model how far the hand is from the blade, what the knife turns around and where the blade ends; colors of handle and screws. */
    private record Skin(float scale, float hold, float pivotX, float pivotY, float tipX, float tipY, int grip, int metal, String... parts) {}
    private static final String URBAN = "Karambit | Urban Masked";
    private static final Map<String, Skin> SKINS = Map.of(
        "Butterfly", new Skin(1, 4, 0, 0, 13.9f, -0.7f, 0xFF2A2D35, 0xFFAEB5C0, "Butterfly Lower", "Butterfly", "Butterfly Upper"),
        "Karambit", new Skin(1.2f, 4, -12.23f, -1.98f, 8.3f, -9, 0xFF2A2D35, 0xFFAEB5C0, "Karambit"),
        URBAN, new Skin(1.2f, 4, -12.23f, -1.98f, 8.3f, -9, 0xFFE4E8EA, 0xFF8E979F, "Karambit"),
        "Katana", new Skin(0.9f, 5, -5, 0, 27, 3, 0xFF23262F, 0xFF4A4C52, "Katana"));
    private static final Identifier URBAN_PAINT = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "textures/knife/urban_masked.png");
    /** Where the game holds a sword on a body (handheld.json), then from the middle of its picture to the grip, along the blade. */
    private static final Matrix4f GRIP = new Matrix4f().translate(0, 0.25f, 0.03125f).rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(55))
        .scale(0.85f).translate(-0.3125f, -0.3125f, 0).rotateZ((float) Math.toRadians(45));
    private static final Matrix4f OUT_OF_GRIP = GRIP.invert(new Matrix4f());

    private static CsKnife instance;

    private final KeybindSetting key = add(new KeybindSetting("Inspect Key", GLFW.GLFW_KEY_H, this, this::inspect));
    private final ModeSetting skin = add(new ModeSetting("Knife Skin", "Butterfly", "None", "Butterfly", "Karambit", URBAN, "Katana").desc("None keeps your sword and only adds the inspect."));
    private final ModeSetting style = add(new ModeSetting("Inspect", "Twirl", "Classic", "Twirl").desc("Hold the key to keep it going."));
    private final ModeSetting items = add(new ModeSetting("Items", "Swords", "Swords", "Weapons", "Any Item").desc("What you can inspect. Only swords become knives."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 1, 0.5, 2, 0.05).suffix("x"));
    private final NumberSetting size = add(new NumberSetting("Knife Size", 1, 0.5, 2, 0.05).suffix("x"));
    private final BoolSetting deploy = add(new BoolSetting("Deploy Animation", true).desc("Flips the knife open when you take it in your hand."));
    private final BoolSetting trail = add(new BoolSetting("Slash Trail", true).desc("A ribbon behind the blade."));
    private final NumberSetting trailLength = add(new NumberSetting("Trail Length", 140, 50, 350, 10).suffix(" ms"));

    private List<CosmeticModel> models;
    /** What {@link CosmeticModel#seen} shows: glint and outline take the same corners. */
    private CosmeticModel shaded;
    private int shadedBlade;
    private final float[] shadedView = new float[16], view = new float[16];

    private Clip clip;
    private long started, leaving;
    private Item held;
    private int slot = -1;
    private final float[] state = new float[CHANNELS];
    /** How far the arm of your model is up, for the test. */
    private float lifted;
    private final Quaternionf turn = new Quaternionf();

    private final Matrix4f matrix = new Matrix4f(), held3d = new Matrix4f();
    private final SwordTrail ribbon = new SwordTrail();

    public CsKnife() {
        super("CS Knife", "Your sword looks like a knife from Counter-Strike and can be inspected. Only you see it.", Category.VISUAL, "Appearance");
        instance = this;
        size.visibleWhen(() -> !skin.is("None"));
        deploy.visibleWhen(() -> !skin.is("None"));
        trailLength.visibleWhen(trail::on);
        Layers.onRelease(Layers.Layer.WORLD, this::release);
    }

    private void release() {
        models = null;
        shaded = null;
        clip = null;
        ribbon.clear();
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
                SwordTrail.vanillaBlade(matrix, pose, left);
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
            Skin shape = SKINS.get(skin.get());
            ribbon(out, 2, 0, shape.tipX, shape.tipY);
        }
        pose.popPose();
        return true;
    }

    /** Mixin hook for the items in the hands of a model: true when the knife was drawn instead. Only yours, in F5 and in the inventory. */
    public static boolean renderOnBody(ArmedEntityRenderState state, PoseStack pose, ItemStack stack, HumanoidArm arm, SubmitNodeCollector out, int light) {
        return own(state) && instance.drawOnBody(pose, stack, arm == mc.player.getMainArm(), out, light);
    }

    private static boolean own(Object state) {
        return instance.isEnabled() && mc.player != null && state instanceof AvatarRenderState body && body.id == mc.player.getId();
    }

    /** How far an inspect has brought the hand up, 0 to 1. */
    private float raised() { return Math.min(1, Math.abs(state[YAW]) / 40); }

    /** Around the blade, in F5: its side turns to a camera behind or before you, and stays there while it spins. */
    private float rollOnBody() { return clip == CLASSIC ? 80 * raised() + state[ROLL] : 10 * raised(); }

    /** The item in the hand of your model. */
    private boolean drawOnBody(PoseStack pose, ItemStack stack, boolean main, SubmitNodeCollector out, int light) {
        boolean knife = sword(stack) && !skin.is("None");
        if (main) animate(); else Arrays.fill(state, 0);
        if (!knife && (!main || clip == null)) return false;
        held3d.set(GRIP).rotateX((float) Math.toRadians(rollOnBody()));
        if (!knife) { // the game goes on and draws its own item, turned
            pose.mulPose(held3d.rotateZ((float) Math.toRadians(state[SPIN])).mul(OUT_OF_GRIP));
            return false;
        }
        pose.pushPose();
        pose.mulPose(held3d);
        model(pose, stack, out, light, 0.046f);
        pose.popPose();
        return true;
    }

    /** Mixin hook after the game has posed a model: an inspect lifts your hand, or your body hides it in F5. */
    public static void lift(HumanoidRenderState state, HumanoidModel<?> model) {
        CsKnife m = instance;
        if (m.clip == null || !own(state)) return;
        m.animate();
        boolean left = mc.player.getMainArm() == HumanoidArm.LEFT;
        ModelPart arm = left ? model.leftArm : model.rightArm;
        float much = m.lifted = m.raised();
        arm.xRot += (-1.75f - arm.xRot) * much;
        arm.yRot += ((left ? -0.5f : 0.5f) - arm.yRot) * much;
        arm.zRot *= 1 - much;
    }

    /** The knife with the middle of its handle at 0, 0; {@code unit} is the size of a pixel of the model in blocks. */
    private void model(PoseStack pose, ItemStack stack, SubmitNodeCollector out, int light, float unit) {
        if (models == null) models = CosmeticModel.load("knives.json");
        Skin shape = SKINS.get(skin.get());
        float scale = unit * size.flt() * shape.scale, spin = (float) Math.toRadians(state[SPIN]);
        pose.scale(scale, scale, scale);
        pose.translate(shape.hold + (clip == TWIRL ? raised() * Math.max(0, -shape.pivotX - shape.hold) : 0), 0, 0); // the middle of the handle lies in the hand, or the ring that spins on a finger
        // the hand holds one handle of a butterfly; blade and second handle swing around the pivot, half a turn folds the knife
        boolean butterfly = shape.parts.length > 1;
        if (butterfly) part(shape, 0, pose, stack, out, light);
        pose.rotateAround(turn.rotationZ(spin), shape.pivotX, shape.pivotY, 0);
        part(shape, butterfly ? 1 : 0, pose, stack, out, light);
        if (!butterfly) return;
        pose.mulPose(turn.rotationZ((float) Math.toRadians(90 * (1 - Math.cos(spin)))));
        part(shape, 2, pose, stack, out, light);
    }

    private void turn(PoseStack pose, int side, float x, float y, float z) {
        pose.translate(state[0] * side, state[1], state[2]);
        pose.rotateAround(turn.rotationYXZ((float) Math.toRadians(state[YAW]) * side, (float) Math.toRadians(state[YAW + 1]), (float) Math.toRadians(state[ROLL]) * side), x, y, z);
        if (skin.is("None") && state[SPIN] != 0) pose.rotateAround(turn.rotationX((float) Math.toRadians(-state[SPIN])), x, y, z);
    }

    /** The blade keeps the colour of the sword, so you still see what you hold; only a painted knife hides it. */
    private int blade(ItemStack stack) {
        if (skin.is(URBAN)) return 0xFFF2F5F7;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return switch (id.substring(0, Math.max(0, id.indexOf('_')))) {
            case "wooden" -> 0xFFA57C48;
            case "stone" -> 0xFF8F9094;
            case "copper" -> 0xFFD27F58;
            case "golden" -> 0xFFF2CC3E;
            case "diamond" -> 0xFF4FD6CE;
            case "netherite" -> 0xFF4C474F;
            default -> 0xFFD3D8DF;
        };
    }

    private void part(Skin shape, int index, PoseStack pose, ItemStack stack, SubmitNodeCollector out, int light) {
        CosmeticModel m = CosmeticModel.of(models, shape.parts[index]);
        int blade = blade(stack);
        boolean foil = stack.hasFoil();
        pose.pushPose();
        pose.mulPose(turn.rotationX((float) Math.PI)); // y points down in the file
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(skin.is(URBAN) ? URBAN_PAINT : SwordTrail.WHITE), (p, v) -> emit(m, shape, blade, p, v, light));
        if (foil || ItemShader.everyItem(ItemDisplayContext.NONE)) {
            RenderType glint = ItemShader.customGlint() ? ItemGlint.entityGlint() : RenderTypes.entityGlint();
            out.order(1).submitCustomGeometry(pose, glint, (p, v) -> emit(m, shape, blade, p, v, light));
        }
        ItemShader.outline(pose, out, foil, m, p -> shade(m, shape, blade, p));
        pose.popPose();
    }

    private float[] shade(CosmeticModel m, Skin shape, int blade, PoseStack.Pose p) {
        p.pose().get(view);
        if (m == shaded && blade == shadedBlade && shape.grip == m.palette[2] && Arrays.equals(view, shadedView)) return m.seen;
        m.pose(null, 0);
        shaded = m;
        shadedBlade = m.palette[0] = blade;
        m.palette[1] = Colors.lerp(blade, 0xFFFFFFFF, 0.45f) | 0xFF000000;
        m.palette[2] = shape.grip;
        m.palette[3] = shape.metal;
        System.arraycopy(view, 0, shadedView, 0, 16);
        m.shade(view);
        return m.seen;
    }

    private void emit(CosmeticModel m, Skin shape, int blade, PoseStack.Pose p, VertexConsumer v, int light) {
        float[] seen = shade(m, shape, blade, p), at = m.at;
        int turned = p.pose().determinant() < 0 ? 3 : 0; // the left hand is a mirror image, and the game lights a face by its winding
        for (int i = 0; i < m.quads.length; i++) {
            int c = m.quads[i ^ turned], o = c * 6;
            // the paint falls on the knife from the side
            v.addVertex(seen[o], seen[o + 1], seen[o + 2], m.colors[c], (at[o] + 0.7f * at[o + 2]) / 16, (at[o + 1] + 0.7f * at[o + 2]) / 16,
                OverlayTexture.NO_OVERLAY, light, seen[o + 3], seen[o + 4], seen[o + 5]);
        }
    }

    private void ribbon(SubmitNodeCollector out, float baseX, float baseY, float tipX, float tipY) {
        ItemStack stack = mc.player.getMainHandItem();
        int glow = sword(stack) && !skin.is("None") ? Colors.lerp(blade(stack), 0xFFFFFFFF, 0.67f) : 0xFFFFFFFF;
        ribbon.draw(out, matrix, baseX, baseY, tipX, tipY, mc.player.swinging || clip != null && state[SPIN] % 360 != 0, trailLength.intValue() * 1_000_000L, glow, 0.5f);
    }

    /** Whether this module draws the trail of a sword itself. */
    public static boolean hasTrail() { return instance.isEnabled() && instance.trail.on(); }
}
