package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.world.inventory.ContainerInput;

/** Keeps items listed at the lowest price, and can buy new stock through an order. */
public final class AhSell extends Market {
    private static final int PASS = 9, ORDER_CHECK = 15;
    private final TextSetting items = add(new TextSetting("Items", 500).desc(Want.HINT + ". The price is the lowest you accept for one"));
    private final NumberSetting each = add(new NumberSetting("Items Per Listing", 1, 1, 64, 1).whole());
    private final NumberSetting undercut = add(new NumberSetting("Undercut By", 100, 0, 10_000, 50).whole().suffix("$").desc("How far below the cheapest other listing it goes, for one item."));
    private final NumberSetting raise = add(new NumberSetting("Relist Higher At", 3, 1, 20, 1).whole().suffix("x").desc("Lists again for more once the market is this many undercuts above your price."));
    private final NumberSetting drops = add(new NumberSetting("Ignore Drops Over", 20, 1, 100, 1).whole().suffix("%").desc("Does not follow someone who lists for this much less than you, so one odd listing cannot pull your price down."));
    private final NumberSetting check = add(new NumberSetting("Price Check", 120, 10, 600, 10).whole().suffix("s"));
    private final NumberSetting delay = add(new NumberSetting("Listing Delay", 0, 0, 5000, 50).whole().suffix(" ms"));
    private final BoolSetting restock = add(new BoolSetting("Restock By Order", false).desc("When the first item runs out it collects your order for it, or creates one."));
    private final NumberSetting amount = add(new NumberSetting("Order Amount", 64, 1, 2304, 1).whole());
    private final TextSetting most = add(new TextSetting("Max Order Price", 16).desc("Most it pays for one, for example 1.2m"));
    private final NumberSetting beat = add(new NumberSetting("Beat Top Order By", 100, 0, 10_000, 50).whole().suffix("$").desc("Offers this much more than the best order. It never goes above Max Order Price."));
    private final NumberSetting space = add(new NumberSetting("Collect Up To", 18, 1, 36, 1).whole().suffix(" slots"));

    /** Current price of one item. */
    private final Map<Want, Long> prices = new HashMap<>();

    public AhSell() {
        super("AhSell", "Lists your items on /ah, keeps them the cheapest and can restock through /orders. Spends money when restock is on.");
        amount.visibleWhen(restock::on);
        most.visibleWhen(restock::on);
        beat.visibleWhen(restock::on);
        space.visibleWhen(restock::on);
    }

    @Override void run() {
        List<Want> wants = Want.parse(items.get());
        if (wants.isEmpty()) throw new Problem("Type what to sell first, for example netherite_ingot = 1.5m");
        for (Want want : wants) if (want.item() == null) throw new Problem("There is no item called " + want.id() + ".");
        long limit = DonutText.typed(most.get());
        if (restock.on() && (limit <= 0 || limit >= wants.getFirst().price())) throw new Problem("Max Order Price must be set, and below the price you sell for.");
        prices.clear();
        while (true) {
            long start = System.currentTimeMillis();
            if (restock.on() && stock(wants.getFirst()) == 0) restock(wants.getFirst(), limit);
            for (Want want : wants) {
                price(want);
                sell(want);
            }
            int wait = restock.on() && stock(wants.getFirst()) == 0 ? Math.min(ORDER_CHECK, check.intValue()) : check.intValue();
            do sleep(1000); while (System.currentTimeMillis() < start + wait * 1000L);
        }
    }

    private void price(Want want) {
        if (!openAuction(want.search())) return;
        double cheapest = -1;
        for (int i = 0; i < LISTINGS; i++) {
            if (!want.matches(item(i), false) || own(item(i))) continue;
            double unit = unit(item(i));
            if (unit > 0 && (cheapest < 0 || unit < cheapest)) cheapest = unit;
        }
        close();
        Long now = prices.get(want);
        if (cheapest < 0) { // nobody else sells it
            if (now == null) prices.put(want, want.price() * 2);
            return;
        }
        long next = Math.max(Math.round(cheapest) - undercut.intValue(), want.price());
        int step = Math.max(1, undercut.intValue());
        if (now != null && next < now && cheapest < now * (1 - drops.intValue() / 100.0)) return;
        if (now != null && (next < now || next > now + (long) step * raise.intValue())) {
            int back = takeBack(want);
            if (back > 0) tell("Took back " + back + " " + want.search() + ", new price §a" + DonutText.shorten(next));
        } else if (now != null) return;
        prices.put(want, next);
    }

    private void sell(Want want) {
        Long price = prices.get(want);
        int size = Math.min(each.intValue(), want.item().getDefaultMaxStackSize()), listed = 0;
        for (int i = 0; price != null && i < PASS && stock(want) >= size; i++) {
            Sale sale = list(want, size, price * size);
            if (sale != Sale.LISTED) break;
            listed++;
            sleep(delay.intValue());
        }
        if (listed > 0) tell("Listed " + listed + " " + want.search() + " for §a" + DonutText.shorten(price) + "§f each.");
    }

    private void restock(Want want, long limit) {
        if (!openOwnOrders()) return;
        int own = find(0, LISTINGS, stack -> stack.is(want.item()));
        if (own < 0) {
            order(want, limit);
            return;
        }
        if (openCollected(own)) {
            int slots = Math.min(space.intValue(), freeSlots()), taken = 0;
            sleep(300);
            for (int i = 0; i < size() && taken < slots; i++) {
                if (!item(i).is(want.item())) continue;
                click(i, 0, ContainerInput.QUICK_MOVE);
                taken++;
            }
            if (taken > 0) tell("Collected " + taken + " stacks of " + want.search() + ".");
        }
        close();
    }

    private void order(Want want, long limit) {
        close();
        command("order " + want.search());
        double[] top = {-1};
        until(() -> {
            int found = find(0, LISTINGS, stack -> want.matches(stack, false));
            if (found >= 0) top[0] = DonutText.order(item(found));
            return top[0] > 0;
        }, OPEN);
        close();
        long price = top[0] <= 0 ? limit : Math.min((long) top[0] + beat.intValue(), limit);
        if (!openOwnOrders()) return;
        int free = find(0, LISTINGS, Market::newOrder);
        if (free < 0) {
            close();
            tell("You have no free order slot.");
            return;
        }
        click(free);
        until(() -> dialog() != null, OPEN);
        answer("item", "search", want.search());
        ActionButton item = null;
        for (ActionButton button : buttons(dialog())) if (DonutText.key(label(button)).equals(DonutText.key(want.id()))) item = button;
        if (item == null) throw new Problem("The order menu does not offer " + want.search() + ".");
        next(item, null);
        if (title().contains("enchant")) {
            for (var wanted : want.enchants().entrySet()) enchant(wanted.getKey(), wanted.getValue());
            next(button(dialog(), want.enchants().isEmpty() ? "skip" : "continue", "confirm", "done", "next"), null);
        } else if (!want.enchants().isEmpty()) throw new Problem("The order menu has no enchantments for " + want.search() + ".");
        if (!title().contains("how many")) answer("amount", "next", amount.intValue() + ""); else answer("how many", "next", amount.intValue() + "");
        answer("price", "review", price + "");
        review(price);
        int mark = mark();
        next(button(dialog(), "create", "confirm"), "");
        close();
        tell((heard(mark, "you ordered") != null ? "Ordered " : "Sent the order for ") + amount.intValue() + " " + want.search() + " for §a" + DonutText.shorten(price) + "§f each.");
    }

    /** The last look before money is spent: what the server shows must be what was asked for. */
    private void review(long price) {
        if (!title().contains("review")) throw new Problem("The order menu went another way: " + title());
        for (String line : body(dialog())) {
            double wanted = line.startsWith("amount") ? amount.intValue() : line.startsWith("price") ? price : -1;
            if (wanted < 0) continue;
            double shown = DonutText.money(line);
            if (shown >= 0 && Math.abs(shown - wanted) > DonutText.step(line)) throw new Problem("The order would be wrong (" + line + "), so it was not sent.");
        }
    }

    private void answer(String title, String button, String text) {
        if (dialog() == null || !title().contains(title)) throw new Problem("The order menu went another way: " + title());
        next(button(dialog(), button, "next", "continue"), text);
    }

    /** Presses the button and waits for the next dialog. */
    private void next(ActionButton button, String text) {
        if (button == null) throw new Problem("The order menu misses a button: " + title());
        Dialog before = dialog();
        press(button, text);
        if (!until(() -> dialog() != null && dialog() != before, OPEN) && !"".equals(text)) throw new Problem("The order menu did not answer.");
    }

    /** The levels of an enchantment are buttons after one with its name. */
    private void enchant(String key, int level) {
        String header = "";
        for (ActionButton button : buttons(dialog())) {
            String label = label(button);
            int number = DonutText.level(label);
            if (number == 0) { if (!label.isBlank()) header = DonutText.key(label); }
            else if (number == level && header.startsWith(key)) {
                next(button, null);
                return;
            }
        }
        throw new Problem("The order menu does not offer " + key + " " + level + ".");
    }
}
