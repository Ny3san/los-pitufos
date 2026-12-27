package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.nio.FloatBuffer;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.TextureAtlas;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.resource.Identifier;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/** Draws your sword as a knife and plays the inspects of Counter-Strike. Only on your screen, in first person and on your own model. */
public final class CsKnife extends Module {
    private static final Identifier GLINT = new Identifier("textures/misc/enchanted_item_glint.png");
    private static final int[] SHINE = {0xFF8040CC, 0xFF8040CC, 0xFF8040CC, 0xFF8040CC};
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
    private final KeybindSetting key = add(new KeybindSetting("Inspect Key", Keyboard.KEY_H, this::inspect));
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
    /** The last positions of both ends of the blade, in front of the camera. */
    private final float[] ribbon = new float[64 * 6];
    private final long[] times = new long[64];
    private int next;
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
    public CsKnife() {
        super("CS Knife", "Your sword looks like a knife from Counter-Strike and can be inspected. Only you see it.", Category.VISUAL, "Appearance");
        instance = this;
        size.visibleWhen(() -> !skin.is("None"));
        deploy.visibleWhen(() -> !skin.is("None"));
        trailLength.visibleWhen(trail::on);
    }
    @Override public void onDisable() {
        blade = upper = lower = null;
        built = "";
        clip = null;
        Arrays.fill(times, 0);
    }
    // ---- animation
    private static boolean sword(ItemStack stack) { return stack.getItem() instanceof SwordItem; }
    private boolean inspectable(ItemStack stack) {
        return stack != null && (sword(stack) || items.is("Any Item")
            || items.is("Weapons") && stack.getItem() instanceof AxeItem);
    }
    private void inspect() {
        if (!isEnabled() || mc.player == null || mc.screen != null || mc.player.hasItemInUse() || !inspectable(mc.player.getItemInHand())) return;
        play(style.is("Twirl") ? TWIRL : CLASSIC);
    }
    private void play(Clip what) {
        clip = what;
        started = System.nanoTime();
        leaving = 0;
    }
    @Override public void onTick() {
        if (mc.player == null) return;
        ItemStack stack = mc.player.getItemInHand();
        int now = mc.player.inventory.selectedSlot;
        if (now != slot || held != (stack == null ? null : stack.getItem())) {
            slot = now;
            held = stack == null ? null : stack.getItem();
            clip = null;
            if (deploy.on() && !skin.is("None") && stack != null && sword(stack)) play(DRAW);
        } else if (clip != null && leaving == 0 && (mc.player.armSwinging || mc.player.hasItemInUse())) leaving = System.nanoTime();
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
    /** Mixin hook for the item in first person: true when the knife was drawn instead. */
    public static boolean render(ItemStack stack) { return instance.isEnabled() && mc.player != null && instance.draw(stack); }

    private boolean draw(ItemStack stack) {
        animate();
        boolean knife = sword(stack) && !skin.is("None");
        if (!knife && clip == null && !(trail.on() && sword(stack))) return false;
        if (knife) GlStateManager.pushMatrix();
        // out of the angle and the size the game gives an item, into plain blocks in front of the camera
        GlStateManager.scalef(2.5f, 2.5f, 2.5f);
        GlStateManager.rotatef(-45, 0, 1, 0);
        if (!knife) {
            if (clip != null) turn(0, 0.1f, 0);
            if (trail.on() && sword(stack)) {
                // both ends of the blade in the middle of a vanilla sword
                GlStateManager.pushMatrix();
                GlStateManager.translatef(1.13f / 16, 0.2f, 0.07f);
                GlStateManager.rotatef(-90, 0, 1, 0);
                GlStateManager.rotatef(25, 0, 0, 1);
                GlStateManager.scalef(0.68f, 0.68f, 0.68f);
                ribbon(-0.15f, -0.15f, 0.45f, 0.45f);
                GlStateManager.popMatrix();
            }
            GlStateManager.rotatef(45, 0, 1, 0);
            GlStateManager.scalef(0.4f, 0.4f, 0.4f);
            return false;
        }
        turn(0, 0, 0);
        // at rest: the blade up and away from you, a little to the middle, one side turned to you; an inspect turns it by itself
        float twist = 20 - 48 * Math.min(1, Math.abs(state[YAW]) / 40);
        GlStateManager.rotatef(112, 0, 1, 0);
        GlStateManager.rotatef(38, 0, 0, 1);
        GlStateManager.rotatef(twist, 1, 0, 0);
        model(stack, 0.031f);
        if (trail.on()) ribbon(2, 0, skin.is("Katana") ? 26 : skin.is("Karambit") ? 10.5f : 13, skin.is("Katana") ? 2.7f : skin.is("Karambit") ? -7.5f : -0.5f);
        GlStateManager.popMatrix();
        return true;
    }

    /** Mixin hook for the item in the hand of your own model, in F5 and in the inventory: true when the knife was drawn instead. */
    public static boolean renderOnBody(ItemStack stack) {
        if (!instance.isEnabled() || !sword(stack) || instance.skin.is("None")) return false;
        instance.drawOnBody(stack);
        return true;
    }

    /** Of an inspect only the spin shows here: its other moves bring the hand before the camera of first person. */
    private void drawOnBody(ItemStack stack) {
        animate();
        GlStateManager.pushMatrix();
        // where the game holds a sword (ItemRenderer and diamond_sword.json), then from the middle of its picture to the grip, along the blade
        GlStateManager.scalef(2, 2, 2);
        GlStateManager.translatef(0, 1.25f / 16, -3.5f / 16);
        GlStateManager.rotatef(90, 0, 1, 0);
        GlStateManager.rotatef(-35, 0, 0, 1);
        GlStateManager.scalef(0.425f, 0.425f, 0.425f);
        GlStateManager.translatef(-0.3125f, -0.3125f, 0);
        GlStateManager.rotatef(45, 0, 0, 1);
        model(stack, 0.046f);
        GlStateManager.popMatrix();
    }

    /** The knife with the middle of its handle at 0, 0; {@code unit} is the size of a pixel of the model in blocks. */
    private void model(ItemStack stack, float unit) {
        build();
        material(stack);
        float scale = unit * size.flt() * (skin.is("Katana") ? 0.9f : 1);
        GlStateManager.scalef(scale, scale, scale);
        GlStateManager.translatef(skin.is("Katana") ? 5 : 4, 0, 0); // the middle of the handle lies in the hand
        boolean shine = stack.hasEnchantmentGlint();
        float pivot = skin.is("Karambit") ? -11 : skin.is("Katana") ? -5 : 0, spin = state[SPIN];
        GlStateManager.disableTexture();
        GlStateManager.disableCull();
        if (upper == null) {
            GlStateManager.translatef(pivot, 0, 0);
            GlStateManager.rotatef(spin, 0, 0, 1);
            GlStateManager.translatef(-pivot, 0, 0);
            part(blade, shine);
        } else {
            // the hand holds one handle; blade and second handle swing around the pivot, half a turn folds the knife
            part(lower, shine);
            GlStateManager.rotatef(spin, 0, 0, 1);
            part(blade, shine);
            GlStateManager.pushMatrix();
            GlStateManager.rotatef((float) (90 * (1 - Math.cos(Math.toRadians(spin)))), 0, 0, 1);
            part(upper, shine);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableTexture();
        GlStateManager.enableCull();
    }

    private void turn(float x, float y, float z) {
        GlStateManager.translatef(state[0] + x, state[1] + y, state[2] + z);
        GlStateManager.rotatef(state[YAW], 0, 1, 0);
        GlStateManager.rotatef(state[YAW + 1], 1, 0, 0);
        GlStateManager.rotatef(state[ROLL], 0, 0, 1);
        if (skin.is("None")) GlStateManager.rotatef(-state[SPIN], 1, 0, 0);
        GlStateManager.translatef(-x, -y, -z);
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
        String id = Item.REGISTRY.getKey(stack.getItem()).getPath();
        palette[0] = switch (id.substring(0, Math.max(0, id.indexOf('_')))) {
            case "wooden" -> 0xFFA57C48;
            case "stone" -> 0xFF8F9094;
            case "golden" -> 0xFFF2CC3E;
            case "diamond" -> 0xFF4FD6CE;
            default -> 0xFFD3D8DF;
        };
        palette[1] = Colors.lerp(palette[0], 0xFFFFFFFF, 0.45f) | 0xFF000000;
    }
    private void part(KnifeModel model, boolean shine) {
        emit(model, palette);
        if (!shine) return;
        // the two passes of ItemRenderer
        GlStateManager.enableTexture();
        GlStateManager.depthMask(false);
        GlStateManager.depthFunc(GL11.GL_EQUAL);
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE);
        mc.getTextureManager().bind(GLINT);
        for (int pass = 0; pass < 2; pass++) {
            int period = pass == 0 ? 3000 : 4873;
            float slide = Minecraft.getTime() % period / (float) period / 8;
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translatef(pass == 0 ? slide : -slide, 0, 0);
            GlStateManager.rotatef(pass == 0 ? -50 : 10, 0, 0, 1);
            emit(model, SHINE);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        }
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(true);
        GlStateManager.disableTexture();
        mc.getTextureManager().bind(TextureAtlas.BLOCKS_LOCATION);
    }

    private static void emit(KnifeModel model, int[] palette) {
        BufferBuilder out = Tesselator.getInstance().getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        model.emit(out, palette);
        Tesselator.getInstance().end();
    }

    /** Adds the blade of this frame while it moves, and draws what is left of the last ones. */
    private void ribbon(float baseX, float baseY, float tipX, float tipY) {
        long now = System.nanoTime(), age = trailLength.intValue() * 1_000_000L;
        if (mc.player.armSwinging || clip != null && state[SPIN] % 360 != 0) {
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
            store(next * 6, baseX, baseY);
            store(next * 6 + 3, tipX, tipY);
            times[next] = now;
            next = (next + 1) % times.length;
        }
        if (now - times[(next + times.length - 1) % times.length] > age) return;
        int glow = Colors.lerp(skin.is("None") ? 0xFFFFFFFF : palette[1], 0xFFFFFFFF, 0.4f) | 0xFF000000;
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.disableTexture();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableAlphaTest();
        GlStateManager.depthMask(false);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        mc.gameRenderer.disableLightMap(); // it glows
        BufferBuilder out = Tesselator.getInstance().getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 1; i < times.length; i++) {
            int a = (next + times.length - i) % times.length, b = (next + times.length - i - 1) % times.length;
            if (now - times[b] > age || times[a] - times[b] > 100_000_000L || times[a] < times[b]) break;
            int near = Colors.mulAlpha(glow, 0.5f * (1 - (float) (now - times[a]) / age)), far = Colors.mulAlpha(glow, 0.5f * (1 - (float) (now - times[b]) / age));
            corner(out, a * 6, near & 0xFFFFFF);
            corner(out, a * 6 + 3, near);
            corner(out, b * 6 + 3, far);
            corner(out, b * 6, far & 0xFFFFFF);
        }
        Tesselator.getInstance().end();
        mc.gameRenderer.enableLightMap();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.depthMask(true);
        GlStateManager.enableAlphaTest();
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture();
        GlStateManager.popMatrix();
    }

    private void store(int o, float x, float y) {
        for (int i = 0; i < 3; i++) ribbon[o + i] = matrix.get(i) * x + matrix.get(4 + i) * y + matrix.get(12 + i);
    }

    private void corner(BufferBuilder out, int o, int color) {
        out.vertex(ribbon[o], ribbon[o + 1], ribbon[o + 2]).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).nextVertex();
    }
}
