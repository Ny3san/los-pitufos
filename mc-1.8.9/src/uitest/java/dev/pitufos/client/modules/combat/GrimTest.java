package dev.pitufos.client.modules.combat;

import static dev.pitufos.client.gui.MenuTest.*;
import static dev.pitufos.client.modules.combat.CombatTest.*;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Module;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.ConnectScreen;
import net.minecraft.client.options.KeyBinding;

/**
 * Plays the BedWars and sword modules on a local server with GrimAC and prints what it flags. {@code PITUFOS_TEST=grim}, GRIM_DIR is the
 * folder of the server: it reads its commands from in.txt, writes to server.log and has a player called Rival. Alerts start with FLAG.
 */
public final class GrimTest {
    private static final Path DIR = Path.of(String.valueOf(System.getenv("GRIM_DIR")));
    private static String name;

    private static void console(String... lines) throws Exception {
        Files.write(DIR.resolve("in.txt"), List.of(lines), StandardOpenOption.APPEND);
        ticks(6);
    }

    private static void item(int slot, String item) throws Exception {
        console("replaceitem entity " + name + " slot.hotbar." + slot + " minecraft:" + item);
        soon(() -> p().inventory.getItem(slot) != null, "the item");
    }

    private static void play(String title, Play play) throws Exception {
        String only = System.getenv("PITUFOS_ONLY");
        if (only != null && !only.isEmpty() && !List.of(only.split(",")).contains(title.split(" ")[0])) return;
        game(() -> {
            for (Module m : PitufosClient.modules().all()) {
                m.setEnabled(false);
                m.resetSettings();
            }
            KeyBinding.releaseAll();
            p().inventory.selectedSlot = 0;
        });
        console("clear " + name, "effect " + name + " clear", "tp Rival 30.5 4 30.5", "fill -12 4 -12 12 12 12 air", "fill -12 3 -12 12 3 12 grass", "fill -12 1 -12 12 2 12 dirt", "tp " + name + " 0.5 4 0.5 0 0");
        ticks(25);
        int from = log().size();
        String result = "ok";
        try {
            play.run();
        } catch (Throwable t) {
            result = "NOT DONE: " + t.getMessage();
        }
        game(KeyBinding::releaseAll);
        ticks(20);
        Map<String, Integer> flags = new TreeMap<>();
        for (String line : log().stream().skip(from).toList()) if (line.contains("FLAG " + name)) {
            flags.merge(line.split("FLAG " + name + " ")[1].split(" x")[0], 1, Integer::sum);
            System.out.println("LINE " + title + " | " + line);
        }
        System.out.println("RESULT " + title + ": " + (flags.isEmpty() ? "no flags" : flags) + ", " + result);
    }

    private static List<String> log() throws Exception { return new String(Files.readAllBytes(DIR.resolve("server.log")), java.nio.charset.StandardCharsets.ISO_8859_1).lines().toList(); }

    private static void pit() throws Exception { console("fill -12 1 2 12 3 12 air"); ticks(8); }
    private static void face() throws Exception { console("tp Rival 0.5 4 3 180 0", "effect Rival 10 999 10 true"); ticks(10); }

    private static void walk(int ticks) throws Exception {
        hold(mc().options.forwardKey, true);
        ticks(ticks);
        hold(mc().options.forwardKey, false);
        ticks(10);
        System.out.println("RESULT   at " + p().x + " " + p().y + " " + p().z);
    }

    private static void clicks(int seconds) throws Exception {
        hold(mc().options.attackKey, true);
        ticks(seconds * 20);
        hold(mc().options.attackKey, false);
    }

    public static void run() throws Exception {
        while (mc() == null) Thread.sleep(200);
        until(() -> mc().screen instanceof TitleScreen, "the title");
        game(() -> {
            mc().options.pauseOnUnfocus = false;
            mc().mouse = REAL_MOUSE;
            mc().openScreen(new ConnectScreen(mc().screen, mc(), "127.0.0.1", 25599));
        });
        until(() -> p() != null && mc().screen == null, "the server");
        name = p().getName();
        console("gamemode 0 " + name);
        ticks(60);

        play("None walk", () -> { walk(40); hold(mc().options.jumpKey, true); walk(20); hold(mc().options.jumpKey, false); });
        play("None hits", () -> {
            item(0, "diamond_sword");
            face();
            for (int i = 0; i < 40; i++) { click(mc().options.attackKey); Thread.sleep(90 + (long) (Math.random() * 60)); }
        });
        play("None place", () -> {
            item(0, "wool 64");
            look(0, 60);
            for (int i = 0; i < 4; i++) { click(mc().options.useKey); ticks(6); }
        });
        for (float yaw : new float[] {0, 30, -45}) play("Scaffold " + (int) yaw, () -> {
            pit();
            item(2, "wool 64");
            look(yaw, 10);
            on("Scaffold");
            walk(45);
        });
        play("Scaffold 50%", () -> {
            pit();
            item(2, "wool 64");
            on("Scaffold", "Chance", 50.0);
            walk(60);
        });
        play("Scaffold jumping", () -> {
            pit();
            item(2, "wool 64");
            on("Scaffold");
            hold(mc().options.jumpKey, true);
            walk(45);
        });
        play("Scaffold tower", () -> {
            item(2, "wool 64");
            on("Scaffold");
            hold(mc().options.jumpKey, true);
            ticks(50);
            System.out.println("RESULT   at " + p().y);
        });
        play("Eagle", () -> {
            pit();
            item(0, "wool 64");
            look(180, 82);
            on("Eagle");
            hold(mc().options.useKey, true);
            hold(mc().options.backKey, true);
            ticks(80);
            System.out.println("RESULT   at " + p().y + " " + p().z);
        });
        for (String mode : new String[] {"Legit", "Blatant"}) {
            play("AutoBlockIn " + mode, () -> {
                item(2, "wool 64");
                game(on("AutoBlockIn", "Mode", mode)::onKeybind);
                ticks(80);
                int left = p().inventory.getItem(2).size;
                System.out.println("RESULT   placed " + (64 - left));
            });
            play("AutoClick " + mode, () -> {
                item(0, "diamond_sword");
                face();
                on("AutoClick", "Mode", mode);
                clicks(10);
            });
        }
        play("BlockHit", () -> {
            item(0, "diamond_sword");
            face();
            on("BlockHit");
            on("AutoClick");
            clicks(8);
        });
        play("RodMacro", () -> {
            item(0, "diamond_sword");
            item(3, "fishing_rod");
            face();
            Module m = on("RodMacro");
            for (int i = 0; i < 5; i++) { game(m::onKeybind); ticks(20); }
        });
        play("AutoTool", () -> {
            item(0, "diamond_sword");
            item(5, "diamond_pickaxe");
            console("fill 0 5 2 0 5 4 stone");
            on("AutoTool");
            clicks(4);
        });
        play("AutoTool sword", () -> {
            item(0, "stick");
            item(5, "diamond_sword");
            face();
            on("AutoTool", "Sword", true);
            for (int i = 0; i < 5; i++) {
                clicks(1);
                ticks(8);
            }
        });
        for (String mode : new String[] {"Legit", "Blatant"}) play("AutoArmor " + mode, () -> {
            console("replaceitem entity " + name + " slot.armor.chest minecraft:iron_chestplate");
            item(4, "iron_helmet");
            item(6, "diamond_leggings");
            console("replaceitem entity " + name + " slot.inventory.11 minecraft:diamond_chestplate");
            ticks(10);
            on("AutoArmor", "Mode", mode);
            if (mode.equals("Legit")) game(() -> mc().openScreen(new net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen(p())));
            ticks(40);
            game(() -> { if (mc().screen != null) p().closeMenu(); });
            walk(20);
            System.out.println("RESULT   wears " + game(() -> java.util.Arrays.toString(p().inventory.armor)));
            expect(game(() -> p().inventory.getArmor(2).getItem() == net.minecraft.item.Items.DIAMOND_CHESTPLATE && p().inventory.getArmor(3) != null && p().inventory.getArmor(1) != null), "the armor is not on");
        });
        for (String mode : new String[] {"Legit", "Blatant"}) play("AutoRecraft " + mode, () -> {
            item(4, "bowl 12");
            item(5, "brown_mushroom 12");
            item(6, "red_mushroom 16");
            on("AutoRecraft", "Mode", mode);
            if (mode.equals("Legit")) game(() -> mc().openScreen(new net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen(p())));
            ticks(60);
            game(() -> { if (mc().screen != null) p().closeMenu(); });
            walk(20);
            expect(game(() -> java.util.Arrays.stream(p().inventory.items).filter(s -> s != null && s.getItem() == net.minecraft.item.Items.MUSHROOM_STEW).count()) == 6, "the soups are missing");
        });
        // the console answers as the plugin of a soup server does
        play("AutoSoup", () -> {
            item(0, "diamond_sword");
            for (int slot = 3; slot < 6; slot++) item(slot, "mushroom_stew");
            on("AutoSoup");
            hold(mc().options.forwardKey, true);
            for (int i = 0; i < 3; i++) {
                console("effect " + name + " instant_damage 1 1");
                soon(() -> p().inventory.selectedSlot > 2, "the soup");
                int slot = game(() -> p().inventory.selectedSlot);
                console("replaceitem entity " + name + " slot.hotbar." + slot + " minecraft:bowl", "effect " + name + " instant_health 1 2");
                soon(() -> p().inventory.selectedSlot == 0, "the sword");
                ticks(10);
            }
            hold(mc().options.forwardKey, false);
        });
        // the counter-check: Grim has to see this one
        play("Fly", () -> {
            on("Fly");
            hold(mc().options.jumpKey, true);
            walk(30);
        });
        System.out.println("RESULT flags in all: " + log().stream().filter(l -> l.contains("FLAG " + name)).count());
    }

    private GrimTest() {}
}
