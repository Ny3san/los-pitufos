package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import java.util.List;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Formatting;

/** "Durability: 1234 / 1561 (79%)" in item tooltips. */
public final class DurabilityNumbers extends Module {
    private static DurabilityNumbers instance;
    private final BoolSetting numbers = add(new BoolSetting("ShowNumbers", true));
    private final BoolSetting max = add(new BoolSetting("ShowMaxDurability", true)).visibleWhen(numbers::on);
    private final BoolSetting percent = add(new BoolSetting("ShowPercent", true));
    private final BoolSetting onlyDamaged = add(new BoolSetting("OnlyWhenDamaged", false).desc("Hides the line on unused items."));
    private final ColorSetting color = add(new ColorSetting("Color", "#AAAAAA").desc("Shown as the nearest of the 16 text colors."));

    public DurabilityNumbers() {
        super("Durability Numbers", "Shows durability in item tooltips", Category.VISUAL, "Items");
        instance = this;
    }

    /** Mixin hook: the finished tooltip. */
    public static List<String> tooltip(ItemStack stack, List<String> lines, boolean advanced) {
        if (instance != null && instance.isEnabled()) instance.addLine(stack, lines, advanced);
        return lines;
    }

    private void addLine(ItemStack stack, List<String> lines, boolean advanced) {
        if (!stack.isDamageable() || onlyDamaged.on() && !stack.isDamaged() || !numbers.on() && !percent.on()) return;
        int total = stack.getMaxDamage(), left = total - stack.getDamage();
        String text = numbers.on() ? left + (max.on() ? " / " + total : "") : "", part = left * 100L / total + "%";
        if (percent.on()) text += numbers.on() ? " (" + part + ")" : part;
        text = "\u00A7" + Integer.toHexString(nearest(color.rgb())) + "Durability: " + text;
        int at = lines.size();
        // Advanced tooltips (F3+H) end with the game's own durability line and the item id.
        if (advanced) for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).startsWith("Durability: ")) lines.remove(at = i);
            else if (lines.get(i).equals(Formatting.DARK_GRAY.toString() + Item.REGISTRY.getKey(stack.getItem()))) at = i;
            else continue;
            break;
        }
        lines.add(at, text);
    }

    /** The font of the game has 16 colours: 0-7 dark, 8-15 light. */
    private static int nearest(int rgb) {
        int best = 0, distance = Integer.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            int light = (i >> 3) * 85, r = (i >> 2 & 1) * 170 + light, g = (i >> 1 & 1) * 170 + light, b = (i & 1) * 170 + light;
            if (i == 6) r += 85; // gold
            int dr = r - (rgb >> 16 & 255), dg = g - (rgb >> 8 & 255), db = b - (rgb & 255), d = dr * dr + dg * dg + db * db;
            if (d >= distance) continue;
            distance = d;
            best = i;
        }
        return best;
    }
}
