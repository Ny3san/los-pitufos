package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

/** "Durability: 1234 / 1561 (79%)" in item tooltips. */
public final class DurabilityNumbers extends Module {
    private final BoolSetting numbers = add(new BoolSetting("ShowNumbers", true));
    private final BoolSetting max = add(new BoolSetting("ShowMaxDurability", true)).visibleWhen(numbers::on);
    private final BoolSetting percent = add(new BoolSetting("ShowPercent", true));
    private final BoolSetting onlyDamaged = add(new BoolSetting("OnlyWhenDamaged", false).desc("Hides the line on unused items."));
    private final ColorSetting color = add(new ColorSetting("Color", "#AAAAAA"));

    public DurabilityNumbers() {
        super("Durability Numbers", "Shows durability in item tooltips", Category.VISUAL, "Items");
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> { if (isEnabled()) addLine(stack, flag, lines); });
    }

    /** Null when there is nothing to say. */
    private String line(ItemStack stack) {
        if (!stack.isDamageableItem() || onlyDamaged.on() && !stack.isDamaged() || !numbers.on() && !percent.on()) return null;
        int total = stack.getMaxDamage(), left = total - stack.getDamageValue();
        String text = numbers.on() ? left + (max.on() ? " / " + total : "") : "";
        if (percent.on()) {
            String p = left * 100L / total + "%";
            text += numbers.on() ? " (" + p + ")" : p;
        }
        return "Durability: " + text;
    }

    private void addLine(ItemStack stack, TooltipFlag flag, List<Component> lines) {
        String text = line(stack);
        if (text == null) return;
        Component line = Component.literal(text).withColor(color.rgb());
        // Advanced tooltips (F3+H) end with vanilla's own durability line and the item id.
        if (flag.isAdvanced()) {
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).getContents() instanceof TranslatableContents t && t.getKey().equals("item.durability")) {
                    lines.set(i, line);
                    return;
                }
                if (lines.get(i).getString().equals(id)) {
                    lines.add(i, line);
                    return;
                }
            }
        }
        lines.add(line);
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE);
        stack.setDamageValue(stack.getMaxDamage() / 5);
        String name = stack.getHoverName().getString(), line = line(stack);
        Preview.scene(c, x, y, w, () -> {
            int wide = Math.max(UiAtlas.width(name, 1), line == null ? 0 : UiAtlas.width(line, 1)) + 12, high = line == null ? 18 : 30;
            int left = x + (w - wide + 34) / 2, top = y + (Preview.MIDDLE * 2 - high) / 2;
            var pose = c.pose();
            pose.pushMatrix();
            pose.translate(left - 36, y + Preview.MIDDLE - 14);
            pose.scale(1.75f, 1.75f);
            c.fakeItem(stack, 0, 0);
            pose.popMatrix();
            ClickGuiScreen.roundedSurface(c, left, top, wide, high, 3, 0xF0280A50, 0xF0280A50, 0);
            ClickGuiScreen.roundedSurface(c, left + 1, top + 1, wide - 2, high - 2, 3, 0xFF140614, 0xFF140614, 0);
            UiAtlas.text(c, name, left + 6, top + 5, 0xFFFFFFFF, 1);
            if (line != null) UiAtlas.text(c, line, left + 6, top + 17, color.rgb() | 0xFF000000, 1);
        });
    }
}
