package dev.pitufos.client.modules.visual;

import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.ItemGlint;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Replaces the vanilla enchantment glint with a clean accent-coloured shader. */
public final class ItemShader extends Module {
    private static ItemShader instance;

    private final BoolSetting itemGlint = add(new BoolSetting("Item Glint", true)
        .desc("Custom animated glint on enchanted items."));
    private final BoolSetting useAccent = add(new BoolSetting("Use Accent", true)
        .desc("Follow the theme's Accent colour. Turn off to pick your own."));
    private final ColorSetting color = add(new ColorSetting("Color", "#FF3FA4")
        .desc("Glint colour when Use Accent is off."));
    private final NumberSetting intensity = add(new NumberSetting("Intensity", 80, 10, 100, 5).suffix("%")
        .desc("Brightness of the glint."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 100, 20, 200, 10).suffix("%")
        .desc("How fast the glint flows across the item."));

    public ItemShader() {
        super("Item Shader", "Premium accent-coloured glint on enchanted items, armour, shields and tridents.", Category.VISUAL, "Appearance");
        instance = this;
    }

    private int glintColor() {
        return useAccent.on() ? GuiSettings.accent(GuiSettings.THEME.index()) : color.argb();
    }

    @Override public void onEnable() { ItemGlint.tick(glintColor()); }

    @Override public void onPreTick() {
        if (itemGlint.on()) ItemGlint.tick(glintColor());
    }

    public static boolean customGlint() {
        return instance != null && instance.isEnabled() && instance.itemGlint.on();
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        int accent = GuiSettings.accent(GuiSettings.THEME.index()) | 0xFF000000;
        int glow = Colors.alpha(accent, 0x38);
        Preview.scene(c, x, y, w, () -> {
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
            ItemStack trident = new ItemStack(Items.TRIDENT);
            float time = (System.currentTimeMillis() % 3000) / 3000f;
            float pulse = 0.6f + 0.4f * (float) Math.sin(time * Math.PI * 2);
            int glowAlpha = Math.round(pulse * 0x38);
            int glowColor = Colors.alpha(accent, glowAlpha);
            // sword
            var pose = c.pose();
            pose.pushMatrix();
            pose.translate(x + w * 0.2f, y + Preview.MIDDLE - 6);
            pose.scale(2.5f, 2.5f);
            c.fakeItem(sword, -8, -8);
            pose.popMatrix();
            c.fill((int)(x + w * 0.2f - 14), y + Preview.MIDDLE - 20, (int)(x + w * 0.2f + 14), y + Preview.MIDDLE + 14, glowColor);
            Preview.label(c, "Sword", (int)(x + w * 0.2f), y + Preview.FLOOR - 4, 0xFFFFFFFF);
            // chestplate
            pose.pushMatrix();
            pose.translate(x + w * 0.5f, y + Preview.MIDDLE - 6);
            pose.scale(2.5f, 2.5f);
            c.fakeItem(chestplate, -8, -8);
            pose.popMatrix();
            c.fill((int)(x + w * 0.5f - 14), y + Preview.MIDDLE - 20, (int)(x + w * 0.5f + 14), y + Preview.MIDDLE + 14, glowColor);
            Preview.label(c, "Armor", (int)(x + w * 0.5f), y + Preview.FLOOR - 4, 0xFFFFFFFF);
            // trident
            pose.pushMatrix();
            pose.translate(x + w * 0.8f, y + Preview.MIDDLE - 6);
            pose.scale(2.5f, 2.5f);
            c.fakeItem(trident, -8, -8);
            pose.popMatrix();
            c.fill((int)(x + w * 0.8f - 14), y + Preview.MIDDLE - 20, (int)(x + w * 0.8f + 14), y + Preview.MIDDLE + 14, glowColor);
            Preview.label(c, "Trident", (int)(x + w * 0.8f), y + Preview.FLOOR - 4, 0xFFFFFFFF);
        });
    }
}
