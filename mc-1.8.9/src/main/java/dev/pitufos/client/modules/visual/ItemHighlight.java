package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;

/** Border around worn-out items, in the hotbar and in every inventory screen. */
public final class ItemHighlight extends Module {
    private static ItemHighlight instance;
    private final NumberSetting threshold = add(new NumberSetting("ThresholdPercent", 15, 1, 100, 1).whole().suffix("%"));
    private final ModeSetting applyTo = add(new ModeSetting("ApplyTo", "All", "All", "ArmorOnly", "ToolsOnly"));
    private final ColorSetting color = add(new ColorSetting("Color", "#FF0000"));
    private final BoolSetting tint = add(new BoolSetting("Tint", false).desc("Also tints the item softly."));
    private final BoolSetting pulse = add(new BoolSetting("Pulse", false).desc("Fades the highlight in and out."));

    public ItemHighlight() {
        super("Item Highlight", "Marks items that are about to break", Category.VISUAL, "Items");
        instance = this;
    }

    /** Mixin hook: between the icon of an item and its count and bar. */
    public static void draw(ItemStack stack, int x, int y) {
        if (instance != null && instance.isEnabled() && stack != null && stack.isDamageable()) instance.mark(stack, x, y);
    }

    private void mark(ItemStack stack, int x, int y) {
        int max = stack.getMaxDamage();
        if ((max - stack.getDamage()) * 100L > (long) threshold.intValue() * max) return;
        if (!applyTo.is("All") && stack.getItem() instanceof ArmorItem != applyTo.is("ArmorOnly")) return;
        float alpha = pulse.on() ? 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() % 1500 / 1500.0 * 2 * Math.PI) : 1;
        int line = color.argbScaled(alpha);
        GlStateManager.disableLighting();
        GlStateManager.disableDepthTest();
        if (tint.on()) GuiElement.fill(x, y, x + 16, y + 16, color.argbScaled(alpha * 0.3f));
        GuiElement.fill(x - 1, y - 1, x + 17, y, line);
        GuiElement.fill(x - 1, y + 16, x + 17, y + 17, line);
        GuiElement.fill(x - 1, y, x, y + 16, line);
        GuiElement.fill(x + 16, y, x + 17, y + 16, line);
        GlStateManager.color4f(1, 1, 1, 1);
        GlStateManager.enableLighting(); // as the game does after the bar
        GlStateManager.enableDepthTest();
    }
}
