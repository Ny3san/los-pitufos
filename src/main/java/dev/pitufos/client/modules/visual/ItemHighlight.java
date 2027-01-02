package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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

    /** Called between an item's icon and its bar, cooldown and count. */
    public static void draw(GuiGraphicsExtractor gui, ItemStack stack, int x, int y) {
        if (instance != null && instance.isEnabled() && stack.isDamageableItem()) instance.mark(gui, stack, x, y);
    }

    private void mark(GuiGraphicsExtractor gui, ItemStack stack, int x, int y) {
        int max = stack.getMaxDamage();
        if ((max - stack.getDamageValue()) * 100L > (long) threshold.intValue() * max) return;
        if (!applyTo.is("All") && isArmor(stack) != applyTo.is("ArmorOnly")) return;
        float alpha = pulse.on() ? 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() % 1500 / 1500.0 * 2 * Math.PI) : 1;
        if (tint.on()) gui.fill(x, y, x + 16, y + 16, color.argbScaled(alpha * 0.3f));
        gui.outline(x - 1, y - 1, 18, 18, color.argbScaled(alpha));
    }

    /** Everything else that wears out counts as a tool: weapons, bows, shields, rods. */
    private static boolean isArmor(ItemStack stack) {
        var worn = stack.get(DataComponents.EQUIPPABLE);
        return worn != null && worn.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Item[] items = {Items.DIAMOND_CHESTPLATE, Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE};
        int[] left = {8, 12, 60}; // percent
        Preview.scene(c, x, y, w, () -> {
            for (int i = 0; i < items.length; i++) {
                ItemStack stack = new ItemStack(items[i]);
                stack.setDamageValue(stack.getMaxDamage() * (100 - left[i]) / 100);
                var pose = c.pose();
                pose.pushMatrix();
                pose.translate(x + w * (i * 2 + 1) / 6f, y + Preview.MIDDLE - 6);
                pose.scale(2, 2);
                c.fakeItem(stack, -8, -8);
                mark(c, stack, -8, -8);
                c.fill(-6, 5, 7, 7, 0xFF000000);
                c.fill(-6, 5, -6 + stack.getBarWidth(), 6, stack.getBarColor() | 0xFF000000);
                pose.popMatrix();
                Preview.label(c, left[i] + "%", x + w * (i * 2 + 1) / 6, y + Preview.FLOOR - 4, 0xFFFFFFFF);
            }
        });
    }
}
