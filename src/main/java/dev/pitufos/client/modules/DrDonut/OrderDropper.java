package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Drops what an order has received, page by page. */
public final class OrderDropper extends Market {
    private final NumberSetting slot = add(new NumberSetting("Order", 1, 1, 45, 1).whole().desc("Which of your orders, counted from the first slot."));
    private final NumberSetting pages = add(new NumberSetting("Pages To Drop", 1, 1, 100, 1).whole());
    private final NumberSetting delay = add(new NumberSetting("Drop Delay", 500, 0, 5000, 50).whole().suffix(" ms"));

    public OrderDropper() { super("OrderDropper", "Opens one of your orders and drops the collected items in front of you, then switches off."); }

    @Override void run() {
        int dropped = 0;
        for (; dropped < pages.intValue(); dropped++) {
            if (!menuOpen()) open();
            int[] items = {0};
            for (int i = 0; i < LISTINGS; i++) items[0] += item(i).getCount();
            if (items[0] == 0) {
                int next = find(LISTINGS, size(), stack -> name(stack).contains("next") || stack.is(Items.ARROW));
                if (next < 0 || !press(next, ANSWER) || find(0, LISTINGS, stack -> true) < 0) break;
            }
            int button = find(LISTINGS, size(), OrderDropper::drops);
            if (button < 0) throw new Problem("The order has no Drop button.");
            press(button, ANSWER);
            sleep(delay.intValue());
        }
        close();
        tell("Dropped " + dropped + (dropped == 1 ? " page." : " pages."));
    }

    private static boolean drops(ItemStack stack) { return stack.is(Items.DROPPER) || name(stack).equals("drop"); }

    private void open() {
        if (!openOwnOrders()) throw new Problem("Your orders do not open.");
        ItemStack order = item(slot.intValue() - 1);
        if (order.isEmpty() || id(order).endsWith("stained_glass_pane")) throw new Problem("There is no order in slot " + slot.intValue() + ".");
        if (!openCollected(slot.intValue() - 1) || !until(() -> find(LISTINGS, size(), OrderDropper::drops) >= 0, ANSWER)) throw new Problem("The order has nothing to collect yet.");
        sleep(300);
    }
}
