package dev.pitufos.client.modules.visual;

import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.ItemGlint;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Replaces the vanilla enchantment glint with a clean accent-coloured shader. */
public final class ItemShader extends Module {
    private static final Item[] SHOWN = {Items.NETHERITE_SWORD, Items.TOTEM_OF_UNDYING, Items.DIAMOND_CHESTPLATE, Items.BOW};
    private static ItemShader instance;

    private final BoolSetting itemGlint = add(new BoolSetting("Item Glint", true)
        .desc("Custom animated glint on enchanted items."));
    private final BoolSetting allItems = add(new BoolSetting("All Items", true)
        .desc("Also on items without an enchantment, in hands and on the ground."));
    private final BoolSetting useAccent = add(new BoolSetting("Use Accent", true)
        .desc("Follow the theme's Accent colour. Turn off to pick your own."));
    private final ColorSetting color = add(new ColorSetting("Color", "#FF3FA4")
        .desc("Glint colour when Use Accent is off."));
    private final NumberSetting intensity = add(new NumberSetting("Intensity", 80, 10, 100, 5).suffix("%")
        .desc("Brightness of the glint."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 100, 20, 200, 10).suffix("%")
        .desc("How fast the glint flows across the item."));

    public ItemShader() {
        super("Item Shader", "A flowing glow in your colour on items, armour, shields and tridents.", Category.VISUAL, "Appearance");
        instance = this;
    }

    @Override public void onEnable() { update(); }
    @Override public void onPreTick() { update(); }

    private void update() {
        int rgb = useAccent.on() ? GuiSettings.accent(GuiSettings.THEME.index()) : color.argb();
        ItemGlint.update(rgb, intensity.flt() / 100, speed.flt() / 100);
    }

    /** Mixin hook: whether an item without an enchantment glows too. */
    public static boolean everyItem() { return customGlint() && instance.allItems.on(); }

    public static boolean customGlint() {
        return instance != null && instance.isEnabled() && instance.itemGlint.on();
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    /** The real items through the real shader; with the module off they show the vanilla glint. */
    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, x, y, w, () -> {
            for (int i = 0; i < SHOWN.length; i++) {
                ItemStack stack = new ItemStack(SHOWN[i]);
                stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                var pose = c.pose();
                pose.pushMatrix();
                pose.translate(x + w * (i + 0.5f) / SHOWN.length, y + Preview.MIDDLE);
                pose.scale(2.5f, 2.5f);
                c.fakeItem(stack, -8, -8);
                pose.popMatrix();
            }
        });
    }
}
