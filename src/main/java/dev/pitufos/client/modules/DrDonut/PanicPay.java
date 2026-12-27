package dev.pitufos.client.modules.DrDonut;

import com.google.gson.JsonObject;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.TextSetting;
import net.minecraft.world.inventory.ContainerInput;

/** Turns everything into money and sends it to another account. */
public final class PanicPay extends Macro {
    private static final int ROUNDS = 6, ARMOR = 5, OFFHAND = 45;
    private final TextSetting target = add(new TextSetting("Pay To", 17).desc("The account that gets the money. Not saved"));
    private final BoolSetting items = add(new BoolSetting("Sell Items", true).desc("Sells your whole inventory first."));
    private final BoolSetting armor = add(new BoolSetting("Sell Armor", false).desc("Also takes off your armor and off hand item and sells them."));

    public PanicPay() {
        super("PanicPay", "Sells everything and pays all your money to one player. Press again to stop.");
        armor.visibleWhen(items::on);
    }

    /** A name left over from another day would get everything. */
    @Override public void save(JsonObject o) {
        super.save(o);
        o.getAsJsonObject("settings").remove(target.name);
    }

    @Override void run() {
        String to = target.get().strip();
        if (!to.matches("\\.?[A-Za-z0-9_]{1,16}")) throw new Problem("Type the player to pay first.");
        if (items.on()) {
            if (armor.on() && until(Macro::still, 2000)) {
                for (int slot = ARMOR; slot < ARMOR + 4; slot++) strip(slot);
                strip(OFFHAND);
                game(() -> mc.player.closeContainer());
            }
            for (int i = 0; i < ROUNDS && toSell(stack -> false) > 0; i++) {
                sell(stack -> false);
                sleep(1000);
            }
        }
        int mark = command("bal");
        if (!until(() -> heard(mark, "you have $", "balance") != null, ANSWER)) throw new Problem("Could not read your balance.");
        String line = heard(mark, "you have $", "balance");
        double money = DonutText.money(line.substring(Math.max(0, line.indexOf('$'))));
        // the balance is rounded, maybe up
        for (int i = 0; i < 3 && money >= 1; i++, money -= DonutText.step(line)) {
            sleep(1000);
            long amount = (long) money;
            int paid = command("pay " + to + " " + amount);
            for (int left = 100; left > 0 && heard(paid, "you paid", "enough money") == null; left--) {
                String error = heard(paid, "not online", "not found", "cannot pay", "can't pay", "invalid", "doesn't exist");
                if (error != null) throw new Problem("Not paid: " + error);
                if (!confirm("pay", "sure", "confirm")) ticks(1);
            }
            if (heard(paid, "you paid") != null) {
                tell("Paid §a" + DonutText.shorten(amount) + "§f to §e" + to + "§f.");
                return;
            }
        }
        throw new Problem("The payment was not confirmed. Check /bal.");
    }

    private void strip(int slot) {
        if (!mc.player.inventoryMenu.getSlot(slot).getItem().isEmpty()) click(slot, 0, ContainerInput.QUICK_MOVE);
    }
}
