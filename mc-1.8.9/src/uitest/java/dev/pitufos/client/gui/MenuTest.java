package dev.pitufos.client.gui;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.config.Lang;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import java.nio.ByteBuffer;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Opens the menu in a world, uses it with the mouse and the keyboard, and takes pictures. {@code gradlew runUiTest}; PITUFOS_TEST=combat plays {@link dev.pitufos.client.modules.combat.CombatTest}, bedwars {@link dev.pitufos.client.modules.combat.BedWarsTest}, grim {@link dev.pitufos.client.modules.combat.GrimTest}, visual {@link dev.pitufos.client.modules.visual.VisualTest}, misc {@link dev.pitufos.client.modules.misc.MiscTest}, donut {@link dev.pitufos.client.modules.DrDonut.DonutTest}. */
public final class MenuTest implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Thread test = new Thread(() -> {
            try {
                switch (String.valueOf(System.getenv("PITUFOS_TEST"))) {
                    case "combat" -> dev.pitufos.client.modules.combat.CombatTest.run();
                    case "bedwars" -> dev.pitufos.client.modules.combat.BedWarsTest.run();
                    case "grim" -> dev.pitufos.client.modules.combat.GrimTest.run();
                    case "visual" -> dev.pitufos.client.modules.visual.VisualTest.run();
                    case "misc" -> dev.pitufos.client.modules.misc.MiscTest.run();
                    case "donut" -> dev.pitufos.client.modules.DrDonut.DonutTest.run();
                    default -> run();
                }
                System.out.println("UITEST passed");
                System.out.flush();
                Runtime.getRuntime().halt(0);
            } catch (Throwable t) {
                t.printStackTrace();
                System.out.println("UITEST FAILED " + t);
                System.out.flush();
                Runtime.getRuntime().halt(1);
            }
        }, "UI test");
        test.setDaemon(true);
        test.start();
    }

    public static <T> T game(Callable<T> action) throws Exception { return Minecraft.getInstance().executeTask(action).get(); }
    public static void game(Runnable action) throws Exception { game(() -> { action.run(); return null; }); }

    public static void expect(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void until(Callable<Boolean> done, String what) throws Exception {
        for (int i = 0; i < 400; i++, Thread.sleep(100)) if (Minecraft.getInstance() != null && game(done)) return;
        throw new AssertionError("waited for " + what + ", the screen is " + Minecraft.getInstance().screen);
    }

    private static PitufosV2Screen menu() { return (PitufosV2Screen) Minecraft.getInstance().screen; }
    public static void openCard(Module m) throws Exception { game(() -> menu().selectModule(m)); }

    /** The classic menu with a module open, for its picture above the settings. */
    public static void classicCard(Module m) throws Exception {
        game(() -> Minecraft.getInstance().openScreen(new ClickGuiScreen()));
        game(() -> ((ClickGuiScreen) Minecraft.getInstance().screen).selectModule(m));
    }

    public static void picture(String name) throws Exception {
        Thread.sleep(900);
        shot(name);
    }

    /** At once, for what does not last. */
    public static void shot(String name) throws Exception {
        game(() -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.take(new java.io.File("."), name + ".png", mc.width, mc.height, mc.getRenderTarget());
        });
    }

    /** Puts an event where the game reads the real ones. */
    public static void device(Class<?> device, Consumer<ByteBuffer> event) throws Exception {
        var field = device.getDeclaredField("readBuffer");
        field.setAccessible(true);
        game(() -> {
            var buffer = (ByteBuffer) field.get(null);
            buffer.compact();
            event.accept(buffer);
            buffer.flip();
            return null;
        });
        Thread.sleep(200);
    }

    /** The same with Pylon, the mod of OneClient that replaces the input; false without it. */
    private static boolean pylon(String device, String put, Object... event) throws Exception {
        Class<?> type;
        try { type = Class.forName("pl.tomgirl.pylon.window." + device); } catch (ClassNotFoundException e) { return false; }
        for (var method : type.getDeclaredMethods()) if (method.getName().equals(put) && method.getParameterCount() == event.length) {
            method.setAccessible(true);
            game(() -> method.invoke(type.getMethod("instance").invoke(null), event));
        }
        Thread.sleep(200);
        return true;
    }

    public static void type(int key, char ch) throws Exception {
        for (byte state = 1; state >= 0; state--) {
            byte down = state;
            if (!pylon("KeyboardSdl", "putKeyboardEvent", key, down, (int) ch, System.nanoTime(), false)) device(Keyboard.class, b -> b.putInt(key).put(down).putInt(ch).putLong(System.nanoTime()).put((byte) 0));
        }
    }

    /** x and y in pixels from the top left; no button is -1. */
    public static void mouse(int button, boolean down, int x, int y, int wheel) throws Exception {
        if (!pylon("MouseSdl", "putMouseEvent", (byte) button, down, (double) x, (double) (Minecraft.getInstance().height - 1 - y), (double) wheel, System.nanoTime())) device(Mouse.class, b -> b.put((byte) button).put((byte) (down ? 1 : 0)).putInt(x).putInt(Minecraft.getInstance().height - 1 - y).putInt(wheel).putLong(System.nanoTime()));
    }

    /** Clicks what the last frame put at this place of the menu. */
    private static void click(double x, double y, int button) throws Exception {
        game(() -> {
            var m = menu();
            m.clicked(x * m.uiScale, y * m.uiScale, button, false);
            m.released();
        });
        Thread.sleep(150);
    }

    /** The button is the first thing in the settings drawer. */
    private static void pressSwitch() throws Exception {
        game(() -> {
            ClickGuiScreen screen = (ClickGuiScreen) Minecraft.getInstance().screen;
            screen.clicked((screen.dX1 + screen.dX2) / 2.0 * screen.uiScale, (screen.dY1 + 14) * screen.uiScale, 0, false);
            screen.released();
        });
    }

    private static void run() throws Exception {
        while (Minecraft.getInstance() == null) Thread.sleep(200);
        until(() -> Minecraft.getInstance().screen instanceof TitleScreen, "the title");
        game(() -> { Minecraft.getInstance().options.pauseOnUnfocus = false; }); // a click in another window opened the pause menu over the test
        game(() -> Minecraft.getInstance().startGame("uitest", "uitest", new WorldSettings(1, WorldSettings.GameMode.CREATIVE, false, false, WorldGeneratorType.FLAT)));
        until(() -> Minecraft.getInstance().player != null && Minecraft.getInstance().screen == null, "the world");
        Thread.sleep(2000);

        expect(PitufosClient.modules().all().size() == 69, "module count");
        for (Module m : PitufosClient.modules().all()) expect(ClickGuiScreen.GROUP_ORDER.contains(m.group), "unknown group " + m.group);
        // every text of the settings has a Portuguese one
        var known = new com.google.gson.JsonParser().parse(new java.io.InputStreamReader(MenuTest.class.getResourceAsStream("/assets/pitufosclient/pt.json"), "UTF-8")).getAsJsonObject();
        var texts = new java.util.TreeSet<String>();
        var settings = new java.util.ArrayList<dev.pitufos.client.setting.Setting<?>>(GuiSettings.ALL);
        settings.add(GuiSettings.LANGUAGE);
        for (Module m : PitufosClient.modules().all()) {
            texts.add(m.description);
            settings.addAll(m.settings);
        }
        for (var s : settings) {
            texts.add(s.displayName);
            texts.add(s.description);
            if (s instanceof dev.pitufos.client.setting.ModeSetting mode) texts.addAll(java.util.List.of(mode.modes));
        }
        texts.removeIf(text -> text.isEmpty() || known.has(text));
        for (String text : texts) System.out.println("UITEST no Portuguese: " + text);

        game(() -> KeyBinding.click(Keyboard.KEY_RSHIFT));
        expect(game(() -> Minecraft.getInstance().screen instanceof PitufosV2Screen), "the key did not open the menu");
        picture("v2-1-flower");

        // the petal of Combat is the third one, clockwise from the top
        game(() -> GuiSettings.REDUCE_MOTION.set(true));
        Thread.sleep(200);
        double angle = 0.07 + 2 * 2 * Math.PI / 5;
        float[] at = game(() -> new float[] {menu().vw / 2f, menu().vh / 2f - 2});
        click(at[0] + Math.sin(angle) * 98, at[1] - Math.cos(angle) * 98, 0);
        game(() -> GuiSettings.REDUCE_MOTION.set(false));
        picture("v2-2-combat");
        Module first = game(() -> menu().results == null ? null : PitufosClient.modules().all().stream().filter(m -> m.category == Category.COMBAT && m.group.equals("UHC")).findFirst().orElseThrow());
        boolean before = first.isEnabled();
        click(60, 78 + 21 + 15 + 12, 0);
        expect(first.isEnabled() != before, "a click did not switch " + first.name);
        click(15 + 2 * 26 + 10, 78, 0);
        picture("v2-3-part");
        expect(game(() -> menu().listedNames()).equals("[Scaffold, Eagle, AutoBlockIn, AutoTool]"), "the BedWars filter: " + game(() -> menu().listedNames()));
        click(15 + 3 * 26 + 10, 78, 0);
        Thread.sleep(200);
        picture("v2-3-hg");
        expect(game(() -> menu().listedNames()).equals("[AutoArmor, AutoSoup, AutoRecraft]"), "the HG filter: " + game(() -> menu().listedNames()));
        click(15 + 4 * 26 + 10, 78, 0);
        Thread.sleep(200);
        expect(game(() -> menu().listedNames()).equals("[SilentAura]"), "the Blatant filter: " + game(() -> menu().listedNames()));
        click(15 + 10, 78, 0);
        click(60, 78 + 21 + 15 + 12, 1);
        picture("v2-3-card");
        game(() -> menu().keyPressed((char) 0, Keyboard.KEY_ESCAPE));
        game(() -> menu().keyPressed((char) 0, Keyboard.KEY_ESCAPE));

        game(() -> menu().clicked(menu().vw / 2.0 * menu().uiScale, (menu().vh - 20) * menu().uiScale, 0, false));
        game(() -> menu().released());
        for (char ch : "esp".toCharArray()) game(() -> menu().keyPressed(ch, Keyboard.getKeyIndex(String.valueOf(ch).toUpperCase())));
        expect(game(() -> menu().search).equals("esp"), "typing in the search");
        picture("v2-4-search");
        game(() -> menu().filter(""));

        // Portuguese, chosen in the settings and kept in the file
        game(() -> GuiSettings.LANGUAGE.set(Lang.PORTUGUESE));
        game(() -> menu().openDrawer(ClickGuiScreen.Drawer.SETTINGS));
        picture("pt-settings");
        game(() -> { GuiSettings.PANEL.setHex("#2E6BFF"); menu().openDrawer(ClickGuiScreen.Drawer.APPEARANCE); });
        picture("v2-5-one-colour");
        game(GuiSettings.PANEL::reset);
        game(() -> menu().setDrawer(ClickGuiScreen.Drawer.MODULE));
        for (String name : new String[] {"HitSelect", "Fly"}) {
            game(() -> menu().selectModule(PitufosClient.modules().all().stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow()));
            picture("pt-" + name);
        }
        game(() -> menu().filter("jogador"));
        expect(game(() -> !menu().results.isEmpty()), "the search does not know the Portuguese text");
        game(() -> menu().filter(""));
        game(dev.pitufos.client.config.ConfigManager::save);
        game(() -> GuiSettings.LANGUAGE.reset());
        game(Profiles::init);
        expect(GuiSettings.LANGUAGE.is(Lang.PORTUGUESE), "the language is not in the file");
        game(() -> GuiSettings.LANGUAGE.reset());
        game(dev.pitufos.client.config.ConfigManager::save);
        expect(texts.isEmpty(), texts.size() + " texts without Portuguese");

        for (var drawer : new ClickGuiScreen.Drawer[] {ClickGuiScreen.Drawer.SETTINGS, ClickGuiScreen.Drawer.CONFIGS, ClickGuiScreen.Drawer.APPEARANCE, ClickGuiScreen.Drawer.FRIENDS, ClickGuiScreen.Drawer.KEYBINDS}) {
            game(() -> menu().openDrawer(drawer));
            picture("v2-5-" + drawer.name().toLowerCase());
        }
        // the page of the configs, in Portuguese, whose words are the longer ones
        game(() -> { Profiles.save("Crystal PvP"); Profiles.describe("Crystal PvP", "Crystal e sword no survival", "Crystal, Sword, Legit"); });
        game(() -> { GuiSettings.LANGUAGE.set(Lang.PORTUGUESE); menu().openDrawer(ClickGuiScreen.Drawer.CONFIGS); });
        picture("v2-5-configs-saved");
        game(() -> menu().editing = "Crystal PvP");
        picture("v2-5-configs-edit");
        game(() -> menu().configsTab(ClickGuiScreen.ConfigTab.CREATE));
        picture("v2-5-configs-create");
        game(() -> { menu().configsTab(ClickGuiScreen.ConfigTab.MINE); GuiSettings.LANGUAGE.reset(); Profiles.delete("Crystal PvP"); });
        game(() -> menu().setDrawer(ClickGuiScreen.Drawer.MODULE));

        var sample = new dev.pitufos.client.setting.ColorSetting("Accent Color", "#FF000080");
        game(() -> { menu().palette = sample; });
        picture("v2-picker");
        game(() -> {
            var ui = menu();
            int left = 173 + 12, h = Math.min(300, ui.vh - 54 - 62);
            int top = 54 + 47, bar = top + Math.min(146, h - 190) + 7;
            float scale = ui.uiScale;
            ui.clicked((left + 10) * scale, (bar + 3) * scale, 0, false);
            ui.dragged((left + 126) * scale, (bar + 3) * scale);
            ui.released();
            expect(sample.b > 248 && sample.r < 8 && sample.g < 8, "hue drag");
            ui.clicked((left + 30) * scale, (top + 10) * scale, 0, false);
            ui.dragged((left + 250) * scale, (bar + 50) * scale);
            expect(sample.rgb() == 0, "clamped black");
            ui.dragged((left - 10) * scale, (top - 5) * scale);
            ui.released();
            expect(sample.rgb() == 0xffffff && sample.a == 128, "white with original alpha");
            ui.palette = null;
        });

        // the same through the events of the game: keys, buttons and the wheel
        game(() -> Minecraft.getInstance().openScreen(null));
        Thread.sleep(300);
        type(Keyboard.KEY_RSHIFT, (char) 0);
        expect(game(() -> Minecraft.getInstance().screen instanceof PitufosV2Screen), "Right Shift did not open the menu");
        type(Keyboard.KEY_RSHIFT, (char) 0);
        expect(game(() -> Minecraft.getInstance().screen == null), "Right Shift did not close the menu");
        type(Keyboard.KEY_RSHIFT, (char) 0);
        Thread.sleep(700);
        int keysX = game(() -> {
            float x = menu().vw - 12;
            for (String name : menu().vw < 860 ? new String[] {"Settings", "Friends"} : new String[] {"Settings", "Friends", "Appearance"}) x -= menu().tws(name, 0.85f) + 16 + 5;
            return Math.round((x - 12) * menu().uiScale * Minecraft.getInstance().width / menu().width);
        });
        mouse(0, true, keysX, 684, 0);
        mouse(0, false, keysX, 684, 0);
        expect(game(() -> menu().drawer) == ClickGuiScreen.Drawer.KEYBINDS, "a click on Keybinds");
        Thread.sleep(500);
        mouse(-1, false, 730, 450, -120);
        expect(game(() -> menu().drawerScroll) > 0, "the wheel");
        type(Keyboard.KEY_ESCAPE, (char) 27);
        type(Keyboard.KEY_ESCAPE, (char) 27);
        if (game(() -> Minecraft.getInstance().screen != null)) type(Keyboard.KEY_ESCAPE, (char) 27);
        expect(game(() -> Minecraft.getInstance().screen == null), "Escape did not close the menu");
        Module keyed = PitufosClient.modules().all().stream().filter(m -> m.name.equals("Triggerbot")).findFirst().orElseThrow();
        game(() -> {
            keyed.bind.set(Keyboard.KEY_G);
            return null;
        });
        boolean was = keyed.isEnabled();
        type(Keyboard.KEY_G, 'g');
        expect(keyed.isEnabled() != was, "the key of a module");
        type(Keyboard.KEY_RSHIFT, (char) 0);

        // every card and every page of settings, so nothing throws while it draws
        for (Module m : PitufosClient.modules().all()) {
            game(() -> menu().selectModule(m));
            Thread.sleep(60);
        }
        Module items = PitufosClient.modules().all().stream().filter(m -> m.settings.stream().anyMatch(s -> s instanceof dev.pitufos.client.setting.ItemListSetting)).findFirst().orElseThrow();
        var list = (dev.pitufos.client.setting.ItemListSetting) items.settings.stream().filter(s -> s instanceof dev.pitufos.client.setting.ItemListSetting).findFirst().orElseThrow();
        game(() -> Minecraft.getInstance().openScreen(new ItemPickerScreen(menu(), list)));
        picture("v2-6-items");
        game(() -> ((ItemPickerScreen) Minecraft.getInstance().screen).keyPressed((char) 0, Keyboard.KEY_ESCAPE));
        expect(game(() -> Minecraft.getInstance().screen instanceof PitufosV2Screen), "the picker did not go back");

        // the classic menu: the button in the settings goes there and back
        game(() -> { menu().setDrawer(ClickGuiScreen.Drawer.SETTINGS); });
        picture("v1-0-switch");
        pressSwitch();
        expect(game(() -> Minecraft.getInstance().screen.getClass() == ClickGuiScreen.class && !GuiSettings.V2.on()), "the classic menu did not open");
        ClickGuiScreen classic = (ClickGuiScreen) Minecraft.getInstance().screen;
        picture("v1-1-settings");
        game(() -> { GuiSettings.V2.set(true); Profiles.init(); });
        expect(game(() -> !GuiSettings.V2.on()), "the chosen menu was not saved");
        for (Module m : PitufosClient.modules().all()) {
            game(() -> classic.selectModule(m));
            Thread.sleep(40);
        }
        game(() -> classic.selectModule(first));
        picture("v1-2-grid");
        game(() -> { GuiSettings.GRID.set(false); GuiSettings.FOG.set(true); classic.scrolled(classic.width / 2.0 - 60, classic.height / 2.0, -1); });
        picture("v1-3-list");
        game(() -> { GuiSettings.GRID.reset(); GuiSettings.FOG.reset(); });
        for (ClickGuiScreen.Drawer d : ClickGuiScreen.Drawer.values()) {
            game(() -> classic.setDrawer(d));
            picture("v1-4-" + d.name().toLowerCase());
        }
        // the Cosmetics page: a click on a card wears it and switches the module on
        game(() -> { classic.setDrawer(ClickGuiScreen.Drawer.COSMETICS); classic.openShelf(0); });
        Thread.sleep(400);
        game(() -> { // the second card
            int x = (classic.vw - 740) / 2 + 183 + 84 + 40, y = (classic.vh - 418) / 2 + 41 + 104;
            classic.clicked(x * classic.uiScale, y * classic.uiScale, 0, false);
            classic.released();
        });
        var cosmetics = dev.pitufos.client.modules.visual.Cosmetics.get();
        expect(game(() -> cosmetics.isEnabled() && cosmetics.slots.get(0).index() == 1), "a click on a hat did not put it on");
        picture("classic-cosmetics-hat");
        game(() -> { cosmetics.slots.get(2).set("Dragon Wings"); classic.openShelf(2); });
        picture("classic-cosmetics-back");
        game(() -> classic.openShelf(3));
        Thread.sleep(3000);
        picture("classic-cosmetics-capes");
        game(() -> classic.openShelf(4));
        picture("classic-cosmetics-name");
        game(() -> { cosmetics.setEnabled(false); cosmetics.resetSettings(); classic.setDrawer(ClickGuiScreen.Drawer.MODULE); });
        game(() -> classic.filter("esp"));
        picture("v1-5-search");
        game(() -> {
            classic.filter("");
            GuiSettings.THEME.set("Custom");
            GuiSettings.PANEL.setHex("#2E6BFF");
            classic.setDrawer(ClickGuiScreen.Drawer.APPEARANCE);
        });
        picture("v1-6-one-colour");
        for (double strength : new double[] {0, 100}) {
            game(() -> GuiSettings.GRADIENT.set(strength));
            picture("v1-6-gradient-" + (int) strength);
        }
        game(GuiSettings.GRADIENT::reset);
        // a click on Rose shows at once and is in the file a moment later
        int rose = GuiSettings.accent(1);
        game(() -> { classic.clicked(classic.width * 0.828, classic.height * 0.39, 0, false); classic.released(); });
        expect(game(() -> GuiSettings.THEME.is("Rose") && Profiles.preview(Profiles.active()).accent() != rose), "the theme did not change, or the click waited for the disk");
        Thread.sleep(1500);
        expect(game(() -> Profiles.preview(Profiles.active()).accent() == rose), "the theme is not in the file");
        game(() -> { GuiSettings.THEME.reset(); GuiSettings.PANEL.reset(); });
        game(() -> { classic.filter(""); classic.setDrawer(ClickGuiScreen.Drawer.SETTINGS); });
        Thread.sleep(300);
        pressSwitch();
        expect(game(() -> Minecraft.getInstance().screen instanceof PitufosV2Screen && GuiSettings.V2.on()), "the flower did not come back");

        // what was changed is in the file
        expect(game(() -> Profiles.save("uitest") && Profiles.describe("uitest", "about", "Sword") && Profiles.save("uitest")), "saving a config");
        expect(game(() -> Profiles.preview("uitest").description().equals("about") && Profiles.preview("uitest").tags().equals("Sword")), "the description of a config is gone");
        boolean on = first.isEnabled();
        game(first::toggle);
        expect(game(() -> Profiles.load("uitest")) && first.isEnabled() == on, "loading a config");
        game(() -> Profiles.delete("uitest"));
        game(() -> Minecraft.getInstance().openScreen(null));
        expect(game(() -> !Minecraft.getInstance().gameRenderer.hasShader()), "the blur stayed");
        picture("v2-7-closed");
    }
}
