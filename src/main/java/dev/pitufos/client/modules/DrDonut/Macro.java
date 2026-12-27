package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.mixin.DialogScreenAccessor;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.TextSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.ButtonListDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.SimpleDialog;
import net.minecraft.server.dialog.action.Action.ValueGetter;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A module that plays through commands and menus from top to bottom in {@link #run}. It switches itself off at the end,
 * and never starts with the game. It clicks at most once per tick, in {@code onPreTick}.
 */
abstract class Macro extends Module {
    /** Ends the macro with a message for the player. */
    static final class Problem extends RuntimeException {
        Problem(String message) { super(message, null, false, false); }
    }

    static final long OPEN = 10_000, ANSWER = 4_000;
    private static final long COMMAND_GAP = 200;
    private static final int KEPT_LINES = 200, SELL_SLOTS = 54, SELL_BUTTON = 53, INVENTORY = 36;

    private Script script;
    private final List<String> lines = new ArrayList<>();
    private int forgotten;
    private long nextCommand;
    /** The dialog, or the id of the menu, that {@link #confirm} answered last. */
    private Object answered;
    /** Items that /sell gave back. */
    final Set<Item> unsellable = new HashSet<>();

    Macro(String name, String description) { super(name, description, Category.DRDONUT, "Macros"); }

    /** The body. Runs next to the game thread, see {@link Script}. */
    abstract void run();

    @Override protected boolean startsWithGame() { return false; }

    @Override public void onEnable() {
        if (mc.player == null || mc.getConnection() == null) { setEnabled(false); return; }
        lines.clear();
        unsellable.clear();
        forgotten = 0;
        nextCommand = 0;
        answered = null;
        script = new Script(name, () -> {
            try {
                run();
            } catch (Problem e) {
                tell("§c" + e.getMessage());
            }
        });
    }

    @Override public void onDisable() {
        if (script == null) return;
        script.stop();
        script = null;
        closeMenus();
    }

    @Override public void onPreTick() {
        if (mc.getConnection() == null || script == null) setEnabled(false);
        else if (mc.player != null && mc.level != null && !script.tick()) setEnabled(false);
    }

    @Override public boolean onPacket(Packet<?> packet) {
        String line = Donut.line(packet);
        if (line == null) return false;
        long wait = DonutText.wait(line);
        if (wait > 0) nextCommand = Math.max(nextCommand, System.currentTimeMillis() + wait);
        lines.add(line);
        if (lines.size() > 2 * KEPT_LINES) {
            lines.subList(0, KEPT_LINES).clear();
            forgotten += KEPT_LINES;
        }
        return false;
    }

    // ---- the rest is for the body ----

    final void game(Runnable action) { script.game(action); }
    final void ticks(int count) { script.ticks(count); }
    final void sleep(long ms) { script.sleep(ms); }
    final boolean until(java.util.function.BooleanSupplier condition, long ms) { return script.until(condition, ms); }
    final void tell(String text) { game(() -> Donut.say("§d" + displayName + "§f: " + text)); }

    /** Sends a command once the server allows the next one. Returns the place in the chat to look from. */
    final int command(String text) {
        // the server can run a command before the click or the closed menu sent just ahead of it, which then closes the new menu
        ticks(2);
        while (System.currentTimeMillis() < nextCommand) ticks(1);
        nextCommand = System.currentTimeMillis() + COMMAND_GAP;
        int mark = mark();
        game(() -> mc.getConnection().sendCommand(text));
        return mark;
    }

    final int mark() { return forgotten + lines.size(); }

    /** The first line since {@code mark} with one of the phrases; null without one. */
    final String heard(int mark, String... phrases) {
        for (int i = Math.max(0, mark - forgotten); i < lines.size(); i++)
            for (String phrase : phrases) if (lines.get(i).contains(phrase)) return lines.get(i);
        return null;
    }

    static boolean menuOpen() {
        return mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu && mc.gui.screen() instanceof AbstractContainerScreen<?>;
    }

    /** Title of the open menu or dialog. */
    static String title() {
        if (dialog() != null) return DonutText.plain(dialog().common().title());
        return menuOpen() ? DonutText.plain(mc.gui.screen().getTitle()) : "";
    }

    /** Slots of the open menu, without the player's own. */
    static int size() {
        if (!menuOpen()) return 0;
        List<Slot> slots = mc.player.containerMenu.slots;
        int n = 0;
        while (n < slots.size() && !(slots.get(n).container instanceof Inventory)) n++;
        return n;
    }

    static ItemStack item(int slot) { return slot >= 0 && slot < size() ? mc.player.containerMenu.getSlot(slot).getItem() : ItemStack.EMPTY; }
    static String name(ItemStack stack) { return stack.isEmpty() ? "" : DonutText.plain(stack.getHoverName()); }
    static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(); }

    /** The first slot from {@code from} up to {@code to} that fits; -1 without one. */
    static int find(int from, int to, Predicate<ItemStack> wanted) {
        for (int i = from, end = Math.min(to, size()); i < end; i++) if (!item(i).isEmpty() && wanted.test(item(i))) return i;
        return -1;
    }

    /** Changes whenever the open menu shows something else. */
    static int look() {
        if (!menuOpen()) return 0;
        int out = mc.player.containerMenu.containerId + 1;
        for (int i = 0, n = size(); i < n; i++) out = out * 31 + (item(i).isEmpty() ? 0 : ItemStack.hashItemAndComponents(item(i)) * 31 + item(i).getCount());
        return out;
    }

    /** One click, and the rest of the tick for the server. */
    final void click(int slot, int button, ContainerInput input) {
        game(() -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, button, input, mc.player));
        ticks(1);
    }

    final void click(int slot) { click(slot, 0, ContainerInput.PICKUP); }

    /** Clicks a button of the menu. False when nothing changes. */
    final boolean press(int slot, long ms) {
        int before = look();
        click(slot);
        return until(() -> look() != before, ms);
    }

    final void close() {
        if (!menuOpen() && dialog() == null) return;
        game(Macro::closeMenus);
        ticks(2);
    }

    /** Leaves the player's own screens alone. */
    private static void closeMenus() {
        if (dialog() != null) mc.gui.setScreen(null);
        else if (menuOpen()) mc.player.closeContainer();
    }

    static Dialog dialog() { return mc.gui.screen() instanceof DialogScreen<?> screen ? ((DialogScreenAccessor) screen).pitufos$dialog() : null; }

    static List<ActionButton> buttons(Dialog dialog) {
        List<ActionButton> out = new ArrayList<>();
        if (dialog instanceof MultiActionDialog many) out.addAll(many.actions());
        if (dialog instanceof SimpleDialog simple) out.addAll(simple.mainActions());
        if (dialog instanceof ButtonListDialog list) list.exitAction().ifPresent(out::add);
        return out;
    }

    static String label(ActionButton button) { return DonutText.plain(button.button().label()); }

    /** The button whose label holds one of the words, the first word first; null without one. */
    static ActionButton button(Dialog dialog, String... words) {
        for (String word : words) for (ActionButton button : buttons(dialog)) if (label(button).contains(word)) return button;
        return null;
    }

    /** The text of a dialog, line by line. */
    static List<String> body(Dialog dialog) {
        List<String> out = new ArrayList<>();
        for (var part : dialog.common().body())
            if (part instanceof PlainMessage message) for (String line : message.contents().getString().split("\n")) out.add(DonutText.plain(line));
        return out;
    }

    /** Presses a button of the open dialog, with {@code text} typed into its text field. shortcut: other kinds of fields are left out. */
    final void press(ActionButton button, String text) {
        game(() -> {
            if (!(mc.gui.screen() instanceof DialogScreen<?> screen)) return;
            Map<String, ValueGetter> values = new HashMap<>();
            for (var input : dialog().common().inputs())
                if (input.control() instanceof TextInput field) values.put(input.key(), ValueGetter.of(text != null ? text : field.initial()));
            screen.runAction(button.action().flatMap(action -> action.createAction(values)));
        });
        ticks(1);
    }

    /** Answers the open "are you sure" once: a dialog titled with one of {@code titles}, or a chest with a lime button. */
    final boolean confirm(String... titles) {
        Dialog dialog = dialog();
        if (dialog != null) {
            if (dialog == answered) return false;
            String title = title();
            for (String word : titles) if (title.contains(word)) {
                ActionButton yes = button(dialog, "yes", "confirm", "accept", titles[0]);
                if (yes == null) return false;
                answered = dialog;
                press(yes, null);
                return true;
            }
            return false;
        }
        if (!menuOpen()) return false;
        Integer menu = mc.player.containerMenu.containerId;
        int lime = menu.equals(answered) ? -1 : find(0, SELL_SLOTS, stack -> id(stack).startsWith("lime_"));
        if (lime < 0) return false;
        answered = menu;
        click(lime);
        return true;
    }

    /** Rule 2 in CLAUDE.md: clicks in the own inventory only while the player stands still. */
    static boolean still() {
        var p = mc.player;
        return p != null && p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()
            && p.onGround() && !p.isSprinting() && p.input.keyPresses.equals(Input.EMPTY);
    }

    static int freeSlots() {
        int n = 0;
        for (int i = 0; i < INVENTORY; i++) if (mc.player.getInventory().getItem(i).isEmpty()) n++;
        return n;
    }

    /** Fits items whose id holds one of the typed words. */
    static Predicate<ItemStack> listed(TextSetting words) {
        Set<String> parts = Donut.names(words);
        return stack -> {
            for (String part : parts) if (id(stack).contains(part)) return true;
            return false;
        };
    }

    /** Slots of the inventory with something to sell. */
    final int toSell(Predicate<ItemStack> keep) {
        int n = 0;
        for (int i = 0; i < INVENTORY; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && !keep.test(stack) && !unsellable.contains(stack.getItem())) n++;
        }
        return n;
    }

    /** Sells through /sell. What comes back is remembered as unsellable. False when nothing was sold. */
    final boolean sell(Predicate<ItemStack> keep) {
        close();
        command("sell");
        if (!until(() -> size() == SELL_SLOTS, OPEN)) {
            close();
            return false;
        }
        Map<Item, Integer> moved = new HashMap<>();
        for (int i = SELL_SLOTS; i < SELL_SLOTS + INVENTORY && size() == SELL_SLOTS; i++) {
            ItemStack stack = mc.player.containerMenu.getSlot(i).getItem();
            if (stack.isEmpty() || keep.test(stack) || unsellable.contains(stack.getItem())) continue;
            moved.merge(stack.getItem(), stack.getCount(), Integer::sum);
            click(i, 0, ContainerInput.QUICK_MOVE);
        }
        if (moved.isEmpty() || size() != SELL_SLOTS) {
            close();
            return false;
        }
        press(SELL_BUTTON, 2000);
        close();
        sleep(500);
        boolean sold = false;
        for (var entry : moved.entrySet()) {
            int left = 0;
            for (int i = 0; i < INVENTORY; i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (stack.is(entry.getKey())) left += stack.getCount();
            }
            if (left >= entry.getValue()) unsellable.add(entry.getKey()); else sold = true;
        }
        return sold;
    }
}
