package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Watches the newest listings and buys the cheap ones. */
public final class AhSniper extends Market {
    private static final long FAILED = 60_000, BOUGHT = 15_000;
    private final TextSetting item = add(new TextSetting("Item", 120).desc("item = the most you pay for one. Also sell_axe, shard_axe and drill"));
    private final BoolSetting exact = add(new BoolSetting("Exact Enchantments", false).desc("Off: more or higher enchantments are fine too."));
    private final NumberSetting hours = add(new NumberSetting("Min Time Left", 0, 0, 168, 1).whole().suffix("h").desc("For items that expire. 0 takes all."));
    private final NumberSetting refresh = add(new NumberSetting("Refresh Every", 300, 100, 2000, 50).whole().suffix(" ms"));
    private final NumberSetting stop = add(new NumberSetting("Stop After", 1, 1, 100, 1).whole().suffix(" buys"));
    private final TextSetting resale = add(new TextSetting("Resell For", 16).desc("Optional: lists what it bought for this much, for one"));

    /** Listings it leaves alone, until when. */
    private final Map<Integer, Long> skip = new HashMap<>();
    private Want want;

    public AhSniper() { super("AhSniper", "Refreshes /ah and buys an item as soon as it is listed below your price. Spends your money."); }

    @Override void run() {
        List<Want> wants = Want.parse(item.get());
        if (wants.size() != 1 || wants.getFirst().item() == null) throw new Problem("Type one item and price first, for example elytra = 40m");
        want = wants.getFirst();
        long sell = DonutText.typed(resale.get());
        if (sell > 0 && sell <= want.price()) throw new Problem("Resell For must be more than what you pay.");
        skip.clear();
        int bought = 0;
        for (int failed = 0; bought < stop.intValue(); ) {
            if (!auctionOpen()) {
                if (!openAuction(want.search())) {
                    if (++failed == 3) throw new Problem("The auction house does not open.");
                    continue;
                }
                failed = 0;
                if (!showRecent()) tell("Could not read the filter. Set it to Recently Listed yourself.");
            }
            if (!until(() -> cheap() >= 0, refresh.intValue())) {
                refresh();
                continue;
            }
            ItemStack stack = item(cheap()).copy();
            double total = DonutText.listing(stack);
            if (!buy(cheap())) continue;
            bought++;
            tell("Bought §e" + stack.getHoverName().getString() + "§f for §a" + DonutText.shorten(total) + "§f (" + bought + "/" + stop.intValue() + ").");
            if (sell > 0) {
                sleep(300);
                if (list(want, stack.getCount(), sell * stack.getCount()) != Sale.LISTED) tell("Could not list it.");
            }
        }
    }

    private static int print(ItemStack stack) { return ItemStack.hashItemAndComponents(stack) * 31 + stack.getCount(); }

    private int cheap() {
        if (!auctionOpen()) return -1;
        long now = System.currentTimeMillis();
        skip.values().removeIf(end -> end < now);
        return find(0, LISTINGS, stack -> {
            double unit = want.matches(stack, exact.on()) ? unit(stack) : -1;
            return unit > 0 && unit <= want.price() && lasts(stack) && !own(stack) && !skip.containsKey(print(stack));
        });
    }

    private boolean lasts(ItemStack stack) {
        if (hours.intValue() == 0) return true;
        for (String line : DonutText.lore(stack))
            if ((line.contains("self destruct") || line.contains("expire")) && DonutText.minutes(line) >= 0) return DonutText.minutes(line) >= hours.intValue() * 60;
        return true;
    }

    private boolean buy(int slot) {
        int print = print(item(slot)), mark = mark();
        click(slot);
        for (int left = 80; left > 0; left--) {
            if (heard(mark, "you bought") != null) {
                skip.put(print, System.currentTimeMillis() + BOUGHT);
                return true;
            }
            if (heard(mark, "enough money") != null) throw new Problem("Not enough money.");
            if (heard(mark, "already bought", "no longer available", "not available", "your own") != null) break;
            if (auctionOpen() || !confirm("buy", "sure", "purchase", "confirm")) ticks(1);
        }
        skip.put(print, System.currentTimeMillis() + FAILED);
        close();
        return false;
    }
}
