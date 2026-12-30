package dev.pitufos.client.modules.visual;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.TextSetting;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.resource.Identifier;
import net.minecraft.text.LiteralText;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Hats, wings and other things on your own body. {@code CapeLayerMixin} draws them, so they show wherever the game draws you. */
public final class Cosmetics extends Module {
    private static final String[] SLOTS = {"Hat", "Face", "Back"};
    private static final int BACK = 2, HELMET = 3, CHESTPLATE = 2;
    /** The sheet of art/cosmetics/pictures.py: its cells, one per model in the order of the file. */
    public static final Identifier PICTURES = new Identifier(PitufosClient.MOD_ID, "textures/gui/cosmetics.png");
    public static final int PICTURE = 128, COLUMNS = 6, ROWS = 3;
    private static Cosmetics instance;
    private final ModeSetting[] worn = new ModeSetting[SLOTS.length];
    /** What the shelves of the menu show. */
    public final List<ModeSetting> slots;
    private final ColorSetting[] colors = new ColorSetting[SLOTS.length];
    private final NumberSetting size, wingSpeed;
    private final BoolSetting hideCape, custom;
    private final TextSetting ownCape;
    private final Disguise.Picture cape = new Disguise.Picture("own_cape");
    private String loaded = "";
    private final CosmeticModel.Motion motion = new CosmeticModel.Motion();
    /** What each slot wore in the last frame, and since when: a new piece settles into place. */
    private final CosmeticModel[] before = new CosmeticModel[SLOTS.length];
    private final long[] since = new long[SLOTS.length];
    private final float[] view = new float[16];
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

    public Cosmetics() {
        super("Cosmetics", "Hats, ears, goggles, wings and bags on your own player. Only you see them.", Category.VISUAL, "Appearance");
        instance = this;
        for (int i = 0; i < SLOTS.length; i++) worn[i] = add(new ModeSetting(SLOTS[i], i == 0 ? "Top Hat" : "None", CosmeticModel.names(SLOTS[i])));
        slots = List.of(worn);
        size = add(new NumberSetting("Cosmetic Size", 100, 50, 150, 5).suffix("%"));
        wingSpeed = add(new NumberSetting("Wing Speed", 100, 0, 300, 10).suffix("%").desc("How fast the wings beat. 0 holds them still."));
        hideCape = add(new BoolSetting("Hide Cape", true).desc("Leaves your cape out while you wear something on your back."));
        ownCape = add(new TextSetting("Own Cape", "", 300)).desc("PNG file or link, twice as wide as high");
        custom = add(new BoolSetting("Custom Colors", false).desc("Paints the main part of each one in your colours."));
        for (int i = 0; i < SLOTS.length; i++) {
            int slot = i;
            colors[i] = add(new ColorSetting(SLOTS[i] + " Color", "#5AA9FF"));
            colors[i].visibleWhen(() -> custom.on() && !worn[slot].is("None"));
        }
        wingSpeed.visibleWhen(() -> model(BACK) != null && model(BACK).wings());
        hideCape.visibleWhen(() -> !worn[BACK].is("None"));
    }

    public static Cosmetics get() { return instance; }

    /** The cell of a model in {@link #PICTURES}. */
    public static int picture(String name) { return CosmeticModel.ALL.indexOf(CosmeticModel.of(name)); }

    /** Why a cape of Disguise would not show, empty if it does. */
    public String capeNote() {
        if (!isEnabled()) return "";
        if (hideCape.on() && !worn[BACK].is("None")) return "Hide Cape is on: your back covers it";
        return ownCape.get().isBlank() ? "" : "Your Own Cape is worn over these";
    }

    private CosmeticModel model(int slot) { return CosmeticModel.of(worn[slot].get()); }

    // ---- your own cape

    @Override
    public void onTick() {
        if (ownCape.get().equals(loaded)) return;
        cape.release();
        loaded = ownCape.get();
        if (loaded.trim().isEmpty()) return;
        String input = loaded;
        cape.load(() -> {
            BufferedImage image = Disguise.read(SkinSource.download(input.trim()));
            if (image.getWidth() != image.getHeight() * 2) throw new IOException("a cape is twice as wide as high");
            return image;
        }, error -> {
            if (error == null) return;
            PitufosClient.LOGGER.warn("Cape {} failed", input, error);
            if (mc.player != null) mc.gui.setOverlayMessage(new LiteralText(displayName + ": this is no cape picture"), false);
        });
    }

    @Override
    public void onDisable() {
        cape.release();
        loaded = "";
    }

    /** Mixin hook: the cape of a player. */
    public static Identifier cape(ClientPlayerEntity player, Identifier real) {
        return player == mc.player && instance.isEnabled() && instance.cape.ready ? instance.cape.id : real;
    }

    // ---- drawing

    /** Mixin hook on every player, before the cape. True: no cape. */
    public static boolean render(ClientPlayerEntity player, PlayerModel model, float partial) {
        Cosmetics m = instance;
        if (player != mc.player || !m.isEnabled() || player.isInvisible()) return false;
        m.motion.step((float) Math.hypot(player.x - player.prevX, player.z - player.prevZ) / 0.28f, (float) (player.prevY - player.y), player.isSneaking(), false, m.wingSpeed.dbl() / 100);
        GlStateManager.disableTexture();
        GlStateManager.disableCull();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        for (int slot = 0; slot < SLOTS.length; slot++) m.draw(slot, player, model, partial);
        GlStateManager.enableTexture();
        GlStateManager.enableCull();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.color4f(1, 1, 1, 1);
        return m.hideCape.on() && !m.worn[BACK].is("None");
    }

    private void draw(int slot, ClientPlayerEntity player, PlayerModel model, float partial) {
        CosmeticModel m = model(slot);
        long now = System.nanoTime();
        if (m != before[slot]) since[slot] = now;
        before[slot] = m;
        if (m == null) return;
        float open = 1 - Math.min(1, (now - since[slot]) / 6e8f), folded = open * open * open;
        m.paint(custom.on() ? colors[slot].argb() : null);
        boolean head = m.part.equals("head");
        ModelPart part = head ? model.head : model.body;
        GlStateManager.pushMatrix();
        if (player.isSneaking()) GlStateManager.translatef(0, 0.2f, 0); // as the game moves the model
        part.transform(1 / 16f);
        GlStateManager.scalef(1 / 16f, 1 / 16f, 1 / 16f);
        // over the armor, which is a pixel thick
        boolean covered = head ? player.getArmor(HELMET) != null : player.getArmor(CHESTPLATE) != null;
        float wide = size.flt() / 100 * (covered && head ? 1.14f : 1) * (1 + 0.12f * folded), middle = head ? -4 : 5;
        if (covered && !head) GlStateManager.translatef(0, 0, 1);
        GlStateManager.translatef(0, middle, 0);
        GlStateManager.scalef(wide, wide, wide);
        GlStateManager.translatef(0, -middle, 0);
        m.pose(RenderOptimizer.on(o -> o.noAnimation) ? null : motion, folded);
        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        matrix.get(view);
        matrix.clear();
        m.shade(view);
        // shade has placed them already. Not through GlStateManager: Argentum keeps its matrices and loses them at an identity
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        emit(m, 0, m.shownGlowFrom);
        if (m.shownGlowFrom < m.shownCount) {
            GL11.glPushAttrib(GL11.GL_CURRENT_BIT); // keeps the light of the player
            GLX.multiTexCoord2f(GLX.GL_TEXTURE1, 240, 240);
            GlStateManager.disableLighting();
            emit(m, m.shownGlowFrom, m.shownCount);
            GlStateManager.enableLighting();
            GL11.glPopAttrib();
        }
        GL11.glPopMatrix();
        GlStateManager.popMatrix();
    }

    private static void emit(CosmeticModel m, int from, int until) {
        BufferBuilder out = Tesselator.getInstance().getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int i = from; i < until; i++) {
            int c = m.shown[i], o = c * 6, color = m.colors[c];
            out.vertex(m.seen[o], m.seen[o + 1], m.seen[o + 2]).texture(0, 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).normal(whole(m.seen[o + 3]), whole(m.seen[o + 4]), whole(m.seen[o + 5])).nextVertex();
        }
        Tesselator.getInstance().end();
    }

    /** The game stores (byte) ((int) n * 127), which makes 0 of a slanted normal. 127 * 127 is 1 in a byte, so this arrives as n * 127. */
    static float whole(float n) { return Math.round(n * 127) * 127; }
}
