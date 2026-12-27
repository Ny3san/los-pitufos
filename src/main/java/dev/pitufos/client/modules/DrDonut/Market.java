package dev.pitufos.client.modules.DrDonut;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** The auction house and the orders of DonutSMP. */
abstract class Market extends Macro {
    static final int LISTINGS = 45;
    private static final int OWN_BUTTON = 51, FILTER = 47, REFRESH = 49, COLLECT = 13, GRAY = 0xAAAAAA;
    enum Sale { LISTED, FULL, FAILED }

    Market(String name, String description) { super(name, description); }

    static boolean auctionOpen() {
        String title = menuOpen() ? title() : "";
        return !title.isEmpty() && !title.contains("order") && (title.contains("auction") || title.contains("market") || id(item(OWN_BUTTON)).endsWith("chest"));
    }

    final boolean openAuction(String search) {
        close();
        command("ah " + search);
        // the buttons below come together with the listings
        if (!until(() -> auctionOpen() && !item(REFRESH).isEmpty(), OPEN)) {
            close();
            return false;
        }
        sleep(300);
        return auctionOpen();
    }

    final boolean openOwnListings() {
        close();
        command("ah " + mc.player.getGameProfile().name());
        if (!until(() -> auctionOpen() && !item(OWN_BUTTON).isEmpty(), OPEN) || !press(OWN_BUTTON, ANSWER)) {
            close();
            return false;
        }
        sleep(200);
        return menuOpen();
    }

    static double unit(ItemStack listing) { return DonutText.listing(listing) / Math.max(1, listing.getCount()); }

    static boolean own(ItemStack listing) {
        String me = DonutText.key(mc.player.getGameProfile().name());
        for (String line : DonutText.lore(listing)) if (DonutText.key(line).contains(me)) return true;
        return false;
    }

    final void refresh() {
        int anvil = find(LISTINGS, size(), stack -> stack.is(Items.ANVIL));
        click(anvil >= 0 ? anvil : REFRESH);
    }

    /** Sets the filter to Recently Listed. False when it cannot be read. */
    final boolean showRecent() {
        for (int i = 0; i < 4 && auctionOpen(); i++) {
            int found = find(LISTINGS, size(), stack -> stack.is(Items.HOPPER) || name(stack).contains("filter")), filter = found >= 0 ? found : FILTER;
            String now = filter(item(filter));
            if (now.contains("recent")) return true;
            if (now.isEmpty()) return false;
            press(filter, 2000);
            sleep(250);
        }
        return false;
    }

    /** The chosen line of the filter: the only one in its colour, else the brightest. */
    private static String filter(ItemStack stack) {
        List<String> options = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = DonutText.plain(line);
            if (!text.contains("recent") && !text.contains("lowest") && !text.contains("highest")) continue;
            options.add(text);
            colors.add(color(line));
        }
        String best = "";
        int light = -1;
        for (int i = 0; i < options.size(); i++) {
            int same = 0;
            for (int color : colors) if (color == colors.get(i)) same++;
            if (same == 1 && options.size() > 2) return options.get(i);
            int c = colors.get(i), brightness = (c >> 16 & 255) + (c >> 8 & 255) + (c & 255);
            if (brightness > light) { light = brightness; best = options.get(i); }
        }
        return best;
    }

    private static int color(Component line) {
        return line.visit((Style style, String text) -> text.strip().length() < 2 ? Optional.<Integer>empty()
            : Optional.of(style.getColor() == null ? GRAY : style.getColor().getValue()), Style.EMPTY).orElse(GRAY);
    }

    // ---- selling ----

    static int stock(Want want) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (want.matches(stack, false)) n += stack.getCount();
        }
        return n;
    }

    /** Lists {@code count} items for {@code total} together. */
    final Sale list(Want want, int count, long total) {
        close();
        int hotbar = stage(want, count);
        if (hotbar < 0) return Sale.FAILED;
        game(() -> mc.player.getInventory().setSelectedSlot(hotbar));
        ticks(2);
        int mark = command("ah sell " + total);
        for (int left = 300; left > 0; left--) {
            if (heard(mark, "too many listed items") != null) { close(); return Sale.FULL; }
            if (heard(mark, "you listed") != null) { sleep(150); close(); return Sale.LISTED; }
            if (heard(mark, "you cannot do this", "you need to wait another", "don't have enough") != null) break;
            if (!confirm("sure", "confirm", "sell")) ticks(1);
        }
        close();
        return Sale.FAILED;
    }

    /** Puts exactly {@code count} of the item into one hotbar slot. -1 when it cannot. */
    private int stage(Want want, int count) {
        for (int attempt = 0; attempt < 6; attempt++) {
            var inventory = mc.player.getInventory();
            int target = -1, source = -1;
            for (int i = 0; i < 9; i++) {
                ItemStack stack = inventory.getItem(i);
                if (want.matches(stack, false) && stack.getCount() == count) return i;
                if (target < 0 && stack.isEmpty()) target = i;
            }
            for (int i = 0; i < 36; i++) {
                ItemStack stack = inventory.getItem(i);
                if (!want.matches(stack, false)) continue;
                if (stack.getCount() == count) { source = i; break; }
                if (stack.getCount() > count) source = i;
            }
            if (source < 0) return -1;
            if (!until(Macro::still, 30_000)) throw new Problem("Stand still so it can sort your inventory.");
            boolean whole = inventory.getItem(source).getCount() == count;
            if (whole) click(slot(source), target < 0 ? 8 : target, ContainerInput.SWAP);
            else if (target < 0) click(slot(source < 8 ? 8 : 7), 0, ContainerInput.QUICK_MOVE);
            else {
                click(slot(source));
                for (int i = 0; i < count; i++) click(slot(target), 1, ContainerInput.PICKUP);
                click(slot(source));
            }
            game(() -> mc.player.closeContainer()); // like a player who closes the inventory
            ticks(3);
        }
        return -1;
    }

    /** Number of an inventory slot in the player's own menu. */
    static int slot(int inventory) { return inventory < 9 ? 36 + inventory : inventory; }

    /** Takes your listings of the item back. Returns how many. */
    final int takeBack(Want want) {
        if (!openOwnListings()) return 0;
        int taken = 0;
        Set<Integer> skipped = new HashSet<>();
        for (int i = 0; i < 100 && menuOpen() && freeSlots() > 0; i++) {
            int found = -1;
            for (int s = 0; s < size() && found < 0; s++) if (!skipped.contains(s) && want.matches(item(s), false)) found = s;
            if (found < 0) break;
            int mark = mark();
            click(found);
            ticks(2);
            if (heard(mark, "already bought") != null) skipped.add(found); else taken++;
        }
        close();
        return taken;
    }

    // ---- orders ----

    static boolean newOrder(ItemStack stack) { return id(stack).equals("gray_stained_glass_pane") && name(stack).contains("new order"); }
    static boolean ownOrdersOpen() { return menuOpen() && (title().contains("your orders") || find(0, LISTINGS, Market::newOrder) >= 0); }
    static boolean ordersOpen() { return menuOpen() && !ownOrdersOpen() && title().contains("orders"); }

    final boolean openOwnOrders() {
        close();
        command("orders");
        if (until(() -> ordersOpen() && !item(OWN_BUTTON).isEmpty(), OPEN)) {
            click(OWN_BUTTON);
            if (until(Market::ownOrdersOpen, ANSWER)) {
                sleep(200);
                return true;
            }
        }
        close();
        return false;
    }

    /** Opens the items an order of yours has received. False while it is still being filled. */
    final boolean openCollected(int order) {
        int before = look();
        click(order);
        if (!until(() -> menuOpen() && !ownOrdersOpen() && look() != before, ANSWER)) return false;
        sleep(300);
        if (find(0, size(), stack -> id(stack).equals("red_terracotta") || name(stack).contains("cancel")) >= 0) return false;
        int button = find(0, size(), stack -> name(stack).contains("collect"));
        return press(button >= 0 ? button : COLLECT, ANSWER);
    }
}
