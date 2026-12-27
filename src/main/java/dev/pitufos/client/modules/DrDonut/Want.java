package dev.pitufos.client.modules.DrDonut;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** An item to trade, typed as "diamond_sword sharpness 5 looting 3 = 2.5m". The enchantments are the least it must have. */
public record Want(String id, Map<String, Integer> enchants, long price) {
    static final String HINT = "item = price, more after a comma. Enchantments go after the item: diamond_sword sharpness 5 = 2m";

    /** Every entry that can be read. Whoever lists items must check {@link #item} too. */
    public static List<Want> parse(String text) {
        List<Want> out = new ArrayList<>();
        for (String entry : text.split("[,;\n]")) {
            int equals = entry.lastIndexOf('=');
            if (equals < 0) continue;
            long price = DonutText.typed(entry.substring(equals + 1));
            List<String> words = new ArrayList<>(Arrays.asList(DonutText.plain(entry.substring(0, equals)).split(" ")));
            Map<String, Integer> enchants = new LinkedHashMap<>();
            while (words.size() >= 3 && DonutText.level(words.getLast()) > 0) {
                int level = DonutText.level(words.removeLast());
                enchants.put(DonutText.key(words.removeLast()), level);
            }
            String id = String.join("_", words);
            if (price > 0 && !id.isEmpty()) out.add(new Want(id, enchants, price));
        }
        return out;
    }

    /** Null for an unknown name. */
    Item item() {
        return switch (id) {
            case "sell_axe", "shard_axe" -> Items.NETHERITE_AXE;
            case "drill" -> Items.NETHERITE_PICKAXE;
            default -> {
                Identifier key = Identifier.tryParse(id);
                Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(key);
                yield item == Items.AIR ? null : item;
            }
        };
    }

    /** What to type after /ah or /order. */
    String search() { return id.replace('_', ' '); }

    boolean matches(ItemStack stack, boolean exact) {
        if (stack.isEmpty() || !stack.is(item())) return false;
        String name = DonutText.plain(stack.getHoverName());
        // DonutSMP's own tools are netherite tools with a name
        if (id.equals("sell_axe") && !name.contains("sell") || id.equals("drill") && !name.contains("drill")
            || id.equals("shard_axe") && (!name.contains("shard") || name.contains("sell"))) return false;
        var present = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (exact && present.size() != enchants.size()) return false;
        int found = 0;
        for (var entry : present.entrySet()) {
            Integer wanted = enchants.get(entry.getKey().unwrapKey().map(key -> DonutText.key(key.identifier().getPath())).orElse(""));
            if (wanted != null && (exact ? entry.getIntValue() == wanted : entry.getIntValue() >= wanted)) found++;
        }
        return found == enchants.size();
    }
}
