package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.SwordTrail;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.TextSetting;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Hats, wings and other things on your own body. {@code CapeLayerMixin} draws them, so they show wherever the game draws you. */
public final class Cosmetics extends Module {
    private static final String[] SLOTS = {"Hat", "Face", "Back"};
    private static final int BACK = 2, FULL_LIGHT = 0xF000F0;
    private static final Identifier CAPE = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "cosmetics/cape");
    private static Cosmetics instance;
    private final ModeSetting[] worn = new ModeSetting[SLOTS.length];
    private final ColorSetting[] colors = new ColorSetting[SLOTS.length];
    private final NumberSetting size, wingSpeed;
    private final BoolSetting hideCape, custom;
    private final TextSetting ownCape;
    private final CosmeticModel.Motion motion = new CosmeticModel.Motion();
    /** What each slot wore in the last frame, and since when: a new piece settles into place. */
    private final CosmeticModel[] before = new CosmeticModel[SLOTS.length];
    private final long[] since = new long[SLOTS.length];
    private final float[] view = new float[16];
    /** The state the picture in the menu draws: it shows them while the module is off too. */
    private AvatarRenderState pictured;
    private String loaded = "";
    private int request;
    private ClientAsset.Texture cape;

    public Cosmetics() {
        super("Cosmetics", "Hats, ears, goggles, wings and bags on your own player. Only you see them.", Category.VISUAL, "Appearance");
        instance = this;
        for (int i = 0; i < SLOTS.length; i++) worn[i] = add(new ModeSetting(SLOTS[i], i == 0 ? "Top Hat" : "None", CosmeticModel.names(SLOTS[i])));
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

    private CosmeticModel model(int slot) { return CosmeticModel.of(worn[slot].get()); }

    // ---- your own cape

    @Override
    public void onTick() {
        if (ownCape.get().equals(loaded)) return;
        release();
        loaded = ownCape.get();
        if (loaded.isBlank()) return;
        String input = loaded;
        int own = request;
        CompletableFuture.supplyAsync(() -> {
            try {
                NativeImage image = NativeImage.read(SkinSource.download(input.strip()));
                if (image.getWidth() == image.getHeight() * 2) return image;
                image.close();
                throw new IllegalArgumentException("a cape is twice as wide as high");
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool()).whenCompleteAsync((image, error) -> {
            if (own != request) {
                if (image != null) image.close();
            } else if (error != null) {
                PitufosClient.LOGGER.warn("Cape {} failed", input, error);
                if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(displayName + ": this is no cape picture"));
            } else {
                mc.getTextureManager().register(CAPE, new DynamicTexture(() -> "pitufos_cape", image));
                cape = new ClientAsset.ResourceTexture(CAPE, CAPE);
            }
        }, mc);
    }

    private void release() {
        request++;
        loaded = "";
        if (cape != null) mc.getTextureManager().release(CAPE);
        cape = null;
    }

    @Override public void onDisable() { release(); }

    /** Mixin hook for the state the game has just made of your player. */
    public static void dress(AvatarRenderState state) {
        if (!instance.isEnabled()) return;
        instance.hideElytra(state);
        if (instance.cape == null) return;
        PlayerSkin skin = state.skin;
        state.skin = new PlayerSkin(skin.body(), instance.cape, skin.elytra(), skin.model(), skin.secure());
    }

    /** Wings on your back take the place of the elytra, and beat while you fly with it. */
    private void hideElytra(AvatarRenderState state) {
        if (model(BACK) != null && model(BACK).wings() && state.chestEquipment.has(DataComponents.GLIDER)) state.chestEquipment = ItemStack.EMPTY;
    }

    // ---- drawing

    /** Mixin hook on the model of every player, before the cape. True: no cape. */
    public static boolean render(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, PlayerModel model) {
        Cosmetics m = instance;
        if (mc.player == null || state != m.pictured && !(m.isEnabled() && state.id == mc.player.getId()) || state.isInvisible || state.isSpectator) return false;
        boolean elytra = state.chestEquipment.has(DataComponents.GLIDER); // takes the place of a bag
        m.motion.step((float) Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo) / 0.28f, (float) (mc.player.yo - mc.player.getY()), state.isCrouching, state.isFallFlying, m.wingSpeed.dbl() / 100);
        for (int slot = 0; slot < SLOTS.length; slot++) if (slot != BACK || !elytra) m.draw(slot, pose, out, light, state, model);
        return !elytra && m.hideCape.on() && !m.worn[BACK].is("None");
    }

    private void draw(int slot, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, PlayerModel model) {
        CosmeticModel m = model(slot);
        long now = System.nanoTime();
        if (m != before[slot]) since[slot] = now;
        before[slot] = m;
        if (m == null) return;
        float open = 1 - Math.min(1, (now - since[slot]) / 6e8f), folded = open * open * open;
        m.paint(custom.on() ? colors[slot].argb() : null);
        boolean head = m.part.equals("head");
        ModelPart part = head ? model.head : model.body;
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        // over the armor, which is a pixel thick
        boolean covered = head ? !state.headEquipment.isEmpty() : !state.chestEquipment.isEmpty() && !state.chestEquipment.has(DataComponents.GLIDER);
        float wide = size.flt() / 100 * (covered && head ? 1.14f : 1) * (1 + 0.12f * folded), middle = head ? -4 : 5;
        if (covered && !head) pose.translate(0, 0, 1);
        pose.translate(0, middle, 0);
        pose.scale(wide, wide, wide);
        pose.translate(0, -middle, 0);
        CosmeticModel.Motion moving = RenderOptimizer.on(o -> o.noAnimation) ? null : motion;
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(SwordTrail.WHITE), (p, v) -> emit(m, moving, folded, p, v, light));
        pose.popPose();
    }

    private void emit(CosmeticModel m, CosmeticModel.Motion moving, float folded, PoseStack.Pose p, VertexConsumer v, int light) {
        m.pose(moving, folded);
        m.shade(p.pose().get(view));
        float[] at = m.seen;
        for (int i = 0; i < m.quads.length; i++) {
            int c = m.quads[i], o = c * 6;
            v.addVertex(at[o], at[o + 1], at[o + 2], m.colors[c], 0.5f, 0.5f, OverlayTexture.NO_OVERLAY, i < m.glowFrom ? light : FULL_LIGHT, at[o + 3], at[o + 4], at[o + 5]);
        }
    }

    // ---- the picture above the settings

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    /** Your player, turning slowly. */
    @Override
    public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, x, y, w, () -> {});
        if (mc.player == null || !(mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1) instanceof AvatarRenderState state)) return;
        state.shadowPieces.clear();
        state.nameTag = null;
        hideElytra(state);
        state.lightCoords = 0xF000F0;
        state.bodyRot = Util.getMillis() / 25 % 360;
        state.yRot = state.xRot = 0;
        state.boundingBoxWidth /= state.scale;
        state.boundingBoxHeight /= state.scale;
        state.scale = 1;
        pictured = state;
        // pictures of entities use the coordinates of the screen, not those of the drawer
        var pose = c.pose();
        int left = Math.round(x * pose.m00() + pose.m20()), top = Math.round(y * pose.m11() + pose.m21());
        int right = Math.round((x + w) * pose.m00() + pose.m20()), bottom = Math.round((y + Preview.HEIGHT - 5) * pose.m11() + pose.m21());
        c.entity(state, 32 * pose.m11(), new Vector3f(0, state.boundingBoxHeight / 2 + 0.15f, 0), new Quaternionf().rotateZ((float) Math.PI), null, left, top, right, bottom);
    }
}
