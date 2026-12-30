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
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.resource.Identifier;
import net.minecraft.text.LiteralText;

/** Hats, wings and other things on your own body. {@code CapeLayerMixin} draws them, so they show wherever the game draws you. */
public final class Cosmetics extends Module {
    private static final String[] SLOTS = {"Hat", "Face", "Body", "Back", "Arm"};
    private static final int BACK = 3, HELMET = 3, CHESTPLATE = 2;
    private static Cosmetics instance;
    private final ModeSetting[] worn = new ModeSetting[SLOTS.length];
    private final ColorSetting[] colors = new ColorSetting[SLOTS.length];
    private final NumberSetting size, wingSpeed;
    private final BoolSetting hideCape, custom;
    private final TextSetting ownCape;
    private final Disguise.Picture cape = new Disguise.Picture("own_cape");
    private String loaded = "";

    public Cosmetics() {
        super("Cosmetics", "Hats, masks, vests, wings and shields on your own player. Only you see them.", Category.VISUAL, "Appearance");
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
        wingSpeed.visibleWhen(() -> model(BACK) != null && model(BACK).right != null);
        hideCape.visibleWhen(() -> !worn[BACK].is("None"));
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
        GlStateManager.disableTexture();
        GlStateManager.disableCull();
        for (int slot = 0; slot < SLOTS.length; slot++) m.draw(slot, player, model, partial);
        GlStateManager.enableTexture();
        GlStateManager.enableCull();
        GlStateManager.color4f(1, 1, 1, 1);
        return m.hideCape.on() && !m.worn[BACK].is("None");
    }

    private void draw(int slot, ClientPlayerEntity player, PlayerModel model, float partial) {
        CosmeticModel m = model(slot);
        if (m == null) return;
        m.palette[0] = custom.on() ? 0xFF000000 | colors[slot].argb() : m.color;
        boolean head = m.part.equals("head"), body = m.part.equals("body");
        ModelPart part = head ? model.head : body ? model.body : model.leftArm;
        GlStateManager.pushMatrix();
        if (player.isSneaking()) GlStateManager.translatef(0, 0.2f, 0); // as the game moves the model
        part.transform(1 / 16f);
        GlStateManager.scalef(1 / 16f, 1 / 16f, 1 / 16f);
        if (!head && !body && player.getModelType().equals("slim")) GlStateManager.translatef(-1, 0, 0);
        // over the armor, which is a pixel thick
        boolean covered = head ? player.getArmor(HELMET) != null : body && player.getArmor(CHESTPLATE) != null;
        float wide = size.flt() / 100 * (covered ? body ? 1.24f : 1.14f : 1), middle = head ? -4 : 5;
        if (covered && slot == BACK) {
            GlStateManager.translatef(0, 0, 1);
            wide = size.flt() / 100;
        }
        GlStateManager.translatef(0, middle, 0);
        GlStateManager.scalef(wide, covered && body && slot != BACK ? size.flt() / 100 : wide, wide);
        GlStateManager.translatef(0, -middle, 0);
        CsKnife.emit(m.still, m.palette);
        if (m.right != null) {
            float beat = 24 + 13 * (float) Math.sin((player.ticks + partial) * 0.12 * wingSpeed.dbl() / 100);
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translatef(side * 1.2f, 2, 3);
                GlStateManager.rotatef(-side * beat, 0, 1, 0);
                CsKnife.emit(side > 0 ? m.right : m.left, m.palette);
                GlStateManager.popMatrix();
            }
        }
        GlStateManager.popMatrix();
    }
}
