package dev.pitufos.client.gui;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.module.ModuleManager;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.List;

public final class MenuCheck {
    public static void run() {
        var esp = new Module("PlayerESP", "Shows health", Category.VISUAL, "ESP") {};
        var finder = new Module("Base Finder", "Underground players", Category.DRDONUT, "Exploration") {};
        List<Module> all = List.of(finder, esp);
        if (!ModuleManager.filter(all, Category.DRDONUT, "   ").equals(List.of(finder))
                || !ModuleManager.filter(all, Category.COMBAT, " PLAYER ").equals(List.of(esp))
                || !ModuleManager.filter(all, Category.COMBAT, "underground").equals(List.of(finder))
                || !ModuleManager.filter(all, Category.DRDONUT, "esp   VISUAL player").equals(List.of(esp))
                || !ModuleManager.filter(all, Category.VISUAL, "basefinder").equals(List.of(finder))
                || !ModuleManager.filter(all, Category.MISC, "exploration health").isEmpty())
            throw new AssertionError("Only an empty search should be scoped to the current category");

        MenuEdit field = new MenuEdit("a😀b", 4, s -> true);
        field.input.moveByChars(-1);
        field.input.moveByChars(-1, true);
        field.input.insertText("ç");
        if (!field.value().equals("açb")) throw new AssertionError("Editing a selection must preserve the surrounding text");
        field.input.insertText("123");
        if (!field.value().equals("açb")) throw new AssertionError("Ignored field limit");

        var number = new NumberSetting("Width", 1, 0.5, 8, 0.5);
        if (!number.parse("2,26") || number.dbl() != 2.26 || number.parse(".") || number.dbl() != 2.26 || !number.parse("100") || number.dbl() != 8)
            throw new AssertionError("A typed number stays as it is, inside the limits of the slider");
        number.setProgress(0.3);
        var count = new NumberSetting("Count", 1, 1, 9, 1).whole();
        if (number.dbl() != 3 || !count.parse("2.6") || count.dbl() != 3) throw new AssertionError("The slider goes in steps, and a count is a whole number");
        var range = new RangeSetting("Delay", 0, 0, 0, 500);
        if (!range.parse("600-10") || range.parse("2-8-") || !range.get().equals(new RangeSetting.Range(10, 500)))
            throw new AssertionError("Invalid edits must preserve the last valid range");
    }
}
