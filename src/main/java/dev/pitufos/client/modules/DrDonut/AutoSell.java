package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.TextSetting;

/** Empties the inventory through /sell. */
public final class AutoSell extends Macro {
    static final String KEEP = "netherite, elytra, mace, trident, golden_apple, totem, shulker_box, ender_chest, spawner, diamond_sword, diamond_pickaxe";
    private final TextSetting keep = add(new TextSetting("Never Sell", KEEP, 500).desc("Parts of item names, separated by commas"));
    private final NumberSetting slots = add(new NumberSetting("Sell From", 9, 1, 36, 1).whole().suffix(" slots").desc("Sells once this many slots hold something to sell."));
    private final NumberSetting every = add(new NumberSetting("Wait", 4, 1, 60, 1).whole().suffix("s").desc("Time between two sales."));

    public AutoSell() { super("AutoSell", "Sells your inventory with /sell again and again, except for the items you keep."); }

    @Override void run() {
        for (int failed = 0; failed < 3; ) {
            var kept = listed(keep);
            // not while the player has a chest or a chat open
            if (mc.gui.screen() == null && toSell(kept) >= slots.intValue()) failed = sell(kept) || toSell(kept) == 0 ? 0 : failed + 1;
            sleep(every.intValue() * 1000L);
        }
        throw new Problem("/sell does not work here.");
    }
}
