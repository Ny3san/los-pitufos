package dev.pitufos.client.modules.visual;

import static dev.pitufos.client.gui.MenuTest.*;
import static dev.pitufos.client.modules.combat.CombatTest.*;

import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.ItemListSetting;
import dev.pitufos.client.setting.Setting;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.block.Blocks;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.entity.living.effect.StatusEffectInstance;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.entity.projectile.ThrownEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.Vec3d;

/** Switches every visual module on in a real world, checks what can be read and takes pictures of the rest. PITUFOS_ONLY takes the same names as in CombatTest. */
public final class VisualTest {
    private static final Item[] ARMOR = {Items.DIAMOND_BOOTS, Items.IRON_LEGGINGS, Items.DIAMOND_CHESTPLATE, Items.GOLDEN_HELMET};

    private static ItemStack worn(Item item, int left, boolean enchanted) {
        ItemStack stack = new ItemStack(item);
        stack.setDamage(stack.getMaxDamage() * (100 - left) / 100);
        if (enchanted) stack.addEnchantment(Enchantment.UNBREAKING, 3);
        return stack;
    }

    private static void armor(PlayerEntity player, boolean enchanted) throws Exception {
        server(() -> { for (int i = 0; i < 4; i++) player.inventory.armor[i] = worn(ARMOR[i], 25 * (i + 1), enchanted); });
    }

    /** The server sends nobody what the rival wears, because the rival has no connection that ticks. */
    private static PlayerEntity dressed(boolean enchanted) throws Exception {
        PlayerEntity seen = mc().world.getPlayer("Rival");
        armor(seen, enchanted);
        server(() -> { seen.inventory.items[seen.inventory.selectedSlot] = worn(Items.DIAMOND_SWORD, 60, enchanted); });
        return seen;
    }

    private static void view(int perspective) throws Exception {
        game(() -> {
            mc().options.perspective = perspective;
            mc().worldRenderer.onViewChanged(); // as F5 does
        });
    }

    private static void quick(String name) throws Exception { game(() -> { Screenshot.take(new File("."), name + ".png", mc().width, mc().height, mc().getRenderTarget()); }); }

    private static void wield(ItemStack stack) throws Exception {
        server(() -> { me.inventory.items[0] = stack; });
        ticks(14); // the hand goes down and up
    }

    @SuppressWarnings("unchecked")
    private static void set(Module m, String row, Object value) throws Exception {
        game(() -> { ((Setting<Object>) m.settings.stream().filter(s -> s.name.equals(row)).findFirst().orElseThrow()).set(value); });
    }

    private static Object field(Object owner, String name) throws Exception {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return game(() -> field.get(owner));
    }

    private static int[] redAndGreen(String name) throws Exception {
        quick(name);
        BufferedImage image = ImageIO.read(new File("screenshots/" + name + ".png"));
        int[] count = new int[2];
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int c = image.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            if (r > 60 && r > 3 * g && r > 3 * b) count[0]++;
            if (g > 60 && g > 3 * r && g > 3 * b) count[1]++;
        }
        return count;
    }

    @SuppressWarnings("unchecked")
    public static void run() throws Exception {
        start();
        play("PlayerESP", () -> {
            rival(1.5, Y, 5);
            dressed(false);
            Module m = on("PlayerESP");
            block(1, Y, 3, Blocks.STONE);
            for (String mode : new String[] {"Glow", "Line", "Box", "Fill", "Both", "2D", "Skeleton"}) {
                set(m, "Glow Look", mode.equals("Line") ? "Line" : "Aura");
                set(m, "Mode", mode.equals("Line") ? "Glow" : mode);
                set(m, "Health Bar", mode.equals("2D"));
                picture("esp-" + mode);
            }
            set(m, "Mode", "Box");
            set(m, "Health Bar", true);
            classicCard(m);
            picture("esp-card");
        });
        play("Tracers", () -> {
            rival(3, Y, 6);
            Module m = on("Tracers");
            picture("tracers-lines");
            set(m, "Style", "Arrows");
            rival(-6, Y, -4);
            picture("tracers-arrows");
        });
        play("Nametags", () -> {
            rival(0.5, Y, 5);
            dressed(true);
            on("Nametags");
            picture("nametags");
        });
        play("StorageESP", () -> {
            block(-2, Y, 5, Blocks.CHEST);
            block(-1, Y, 5, Blocks.CHEST);
            block(1, Y, 5, Blocks.ENDER_CHEST);
            block(3, Y, 5, Blocks.HOPPER);
            block(4, Y, 6, Blocks.FURNACE);
            for (int x = -2; x <= 0; x++) block(x, Y, 3, Blocks.STONE);
            on("StorageESP", "Machines", true, "Tracers", true);
            picture("storage");
        });
        play("ItemESP", () -> {
            block(2, Y, 5, Blocks.MOB_SPAWNER);
            server(() -> { me.world.addEntity(new ItemEntity(me.world, -1, Y + 0.5, 4, new ItemStack(Items.DIAMOND, 30))); });
            Module m = on("ItemESP");
            var list = (ItemListSetting) m.settings.stream().filter(s -> s instanceof ItemListSetting).findFirst().orElseThrow();
            game(() -> { list.toggle("minecraft:diamond"); list.toggle("minecraft:mob_spawner"); });
            look(-20, 10);
            picture("items");
        });
        play("Fullbright", () -> {
            command("time set 18000");
            ticks(30);
            picture("night");
            on("Fullbright");
            picture("fullbright");
            command("time set 6000");
        });
        play("Zoom", () -> {
            Module m = on("Zoom", "Zoom", 4.0);
            ticks(20);
            expect(Math.abs(Zoom.fov(70) - 19.9) < 0.3, "the field of view is " + Zoom.fov(70));
            picture("zoom");
            int slot = p().inventory.selectedSlot;
            mouse(-1, false, 400, 200, 120);
            ticks(16);
            expect(p().inventory.selectedSlot == slot && Zoom.fov(70) < 18, "the wheel: slot " + p().inventory.selectedSlot + ", " + Zoom.fov(70));
            game(() -> m.setEnabled(false));
            ticks(20);
            expect(Zoom.fov(70) == 70, "stayed at " + Zoom.fov(70));
        });
        play("CustomFov", () -> {
            on("Custom FOV", "FOV", 140.0);
            picture("fov");
        });
        play("HitParticles", () -> {
            Module m = on("Hit Particles", "Amount", 40.0);
            for (String type : new String[] {"Crit", "Magic Crit", "Flame", "Heart", "Dust"}) {
                set(m, "Particle", type);
                click(mc().options.attackKey);
                Thread.sleep(150);
                quick("hit-" + type.replace(' ', '-'));
                ticks(12);
            }
        });
        play("Freecam", () -> {
            armor(me, false);
            Module m = on("Freecam");
            var body = (Entity) field(m, "body");
            hold(mc().options.sneakKey, false);
            hold(mc().options.jumpKey, true);
            ticks(3);
            hold(mc().options.jumpKey, false);
            game(() -> { ((Freecam) m).turn(0, -300); });
            hold(mc().options.forwardKey, true);
            ticks(3);
            hold(mc().options.forwardKey, false);
            double[] at = {body.x, body.y, body.z};
            expect(at[1] > Y + 1.5 && Math.abs(at[2] - 0.5) > 1, "the camera is at " + at[0] + " " + at[1] + " " + at[2]);
            expect(p().x == 0.5 && p().z == 0.5 && p().y == Y && p().yaw == 0 && p().pitch == 0, "the player moved to " + p().x + " " + p().y + " " + p().z);
            expect(server(() -> me.x == 0.5 && me.z == 0.5 && me.yaw == 0), "the server moved the player");
            game(() -> { ((Freecam) m).turn(1200, 0); });
            picture("freecam");
            expect(mc().getCamera() == p(), "the camera of the game is not the player outside of a frame");
            game(() -> m.setEnabled(false));
            hold(mc().options.forwardKey, true);
            ticks(8);
            hold(mc().options.forwardKey, false);
            expect(p().z > 1, "the keys did not come back: " + p().z);
            game(() -> m.setEnabled(true));
            rival(p().x, Y, p().z + 1.5);
            server(() -> { rival.attack(me); });
            soon(() -> !m.isEnabled(), "Stop When Hit");
        });
        play("FreeLook", () -> {
            Module m = on("FreeLook");
            game(() -> { ((FreeLook) m).turn(800, -100); });
            ticks(4);
            picture("freelook");
            expect(p().yaw == 0 && p().pitch == 0, "the player turned to " + p().yaw + " " + p().pitch);
            expect(server(() -> me.yaw == 0 && me.pitch == 0), "the server turned the player");
            game(() -> m.setEnabled(false));
            expect(mc().options.perspective == 0, "the view stayed");
        });
        play("Trajectories", () -> {
            rival(-6, Y, -6);
            Module m = on("Trajectories");
            for (Object[] shot : new Object[][] {{Items.SNOWBALL, 0}, {Items.ENDER_PEARL, 0}, {Items.POTION, 16421}, {Items.EXPERIENCE_BOTTLE, 0}, {Items.BOW, 0}}) {
                Item item = (Item) shot[0];
                wield(new ItemStack(item, item == Items.BOW ? 1 : 2, (Integer) shot[1]));
                server(() -> { me.inventory.items[9] = new ItemStack(Items.ARROW, 5); });
                look(0, 10);
                ticks(4);
                String name = Item.REGISTRY.getKey(item).getPath();
                List<?> path = (List<?>) field(m, "path");
                Vec3d end = (Vec3d) path.get(path.size() - 1);
                picture("path-" + name);
                game(() -> KeyBinding.set(mc().options.useKey.getKeyCode(), true));
                game(() -> KeyBinding.click(mc().options.useKey.getKeyCode()));
                ticks(item == Items.BOW ? 26 : 1);
                game(() -> KeyBinding.set(mc().options.useKey.getKeyCode(), false));
                double[] last = {0, 0, 0};
                for (long stop = System.nanoTime() + 3_000_000_000L; System.nanoTime() < stop; Thread.sleep(5)) {
                    boolean flies = server(() -> {
                        for (Entity e : me.world.entities) if (e instanceof ThrownEntity || e instanceof net.minecraft.entity.projectile.ArrowEntity) {
                            last[0] = e.x; last[1] = e.y; last[2] = e.z;
                            return true;
                        }
                        return false;
                    });
                    if (!flies && last[2] != 0) break;
                }
                double off = Math.hypot(last[0] - end.x, last[2] - end.z);
                System.out.println("RESULT " + name + " said " + end.x + " " + end.y + " " + end.z + ", was last at " + last[0] + " " + last[1] + " " + last[2]);
                expect(off < 2.5, name + " landed " + off + " away"); // the game spreads every shot a little, and a flight tick is up to 3 blocks long
                server(() -> { for (Entity e : List.copyOf(me.world.entities)) if (!(e instanceof net.minecraft.entity.living.player.PlayerEntity)) e.remove(); });
                game(() -> p().setPosition(0.5, Y, 0.5));
                server(() -> me.networkHandler.teleport(0.5, Y, 0.5, 0, 0));
                ticks(4);
            }
        });
        play("ItemHighlight", () -> {
            Module m = on("Item Highlight", "Tint", true);
            on("Durability Numbers");
            server(() -> {
                me.inventory.items[0] = worn(Items.DIAMOND_SWORD, 10, true);
                me.inventory.items[1] = worn(Items.DIAMOND_PICKAXE, 60, false);
                me.inventory.items[2] = worn(Items.DIAMOND_BOOTS, 5, false);
            });
            ticks(6);
            picture("highlight-hotbar");
            game(() -> mc().openScreen(new SurvivalInventoryScreen(p())));
            picture("highlight-inventory");
            var normal = game(() -> p().inventory.items[1].getTooltip(p(), false));
            var advanced = game(() -> p().inventory.items[1].getTooltip(p(), true));
            expect(normal.stream().filter(l -> l.contains("Durability: 937 / 1561 (60%)")).count() == 1, "the tooltip " + normal);
            expect(advanced.stream().filter(l -> l.contains("Durability: ")).count() == 1 && advanced.get(advanced.size() - 1).contains("minecraft:"), "the advanced tooltip " + advanced);
        });
        play("CsKnife", () -> {
            wield(worn(Items.DIAMOND_SWORD, 100, false));
            Module m = on("CS Knife", "Deploy Animation", false);
            for (String skin : new String[] {"Butterfly", "Karambit", "Karambit | Urban Masked", "Katana", "None"}) {
                set(m, "Knife Skin", skin);
                String file = "knife-" + skin.replace(" | ", "-").replace(' ', '-');
                picture(file);
                for (int side = 1; side <= 2; side++) {
                    view(side);
                    // the body stays behind the head by up to 50 degrees, which shows the hand from the side
                    float yaw = side == 1 ? -50 : 0;
                    game(() -> p().yaw = yaw);
                    picture(file + "-f5-" + side);
                    for (String style : new String[] {"Classic", "Twirl"}) {
                        set(m, "Inspect", style);
                        game(() -> ((dev.pitufos.client.setting.KeybindSetting) m.settings.get(0)).action.run());
                        for (int i = 1; i <= 2; i++) {
                            Thread.sleep(400);
                            quick(file + "-f5-" + side + "-" + style + i);
                        }
                        expect((float) field(m, "lifted") > 0.9f, "the arm stays down in F5 with " + skin);
                        ticks(55);
                    }
                }
                view(0);
                game(() -> p().yaw = 0);
                game(() -> p().swingArm());
                for (int i = 1; i <= 4; i++) {
                    Thread.sleep(45);
                    quick(file + "-swing" + i);
                }
                ticks(10);
                game(() -> ((dev.pitufos.client.setting.KeybindSetting) m.settings.get(0)).action.run());
                Thread.sleep(1300);
                quick(file + "-inspect");
                ticks(45);
            }
            set(m, "Knife Skin", "Karambit");
            wield(worn(Items.GOLDEN_SWORD, 100, true));
            picture("knife-enchanted");
        });
        play("Cosmetics", () -> {
            server(() -> java.util.Arrays.fill(me.inventory.armor, null)); // the legs are looked at below
            String[] slots = {"Hat", "Face", "Back"};
            String[][] outfits = {
                {"Cowboy Hat", "None", "Backpack"}, {"Straw Hat", "Ski Goggles", "Quiver"},
                {"Hard Hat", "Headphones", "Dragon Wings"}, {"Top Hat", "Headlamp", "Mecha Wings"}, {"Bunny Ears", "None", "Angel Wings"},
                {"Santa Hat", "None", "None"},
                {"Seal Hat", "None", "None"},
                {"None", "None", "Easter Feather Wings"},
                {"Cow Horns", "None", "None"}, {"Fox Ears", "None", "None"}, {"Satellite Dish", "None", "None"}, {"Halo", "None", "None"}, {"China Hat", "None", "None"}};
            Module m = on("Cosmetics");
            for (int side = 1; side <= 2; side++) {
                view(side);
                game(() -> p().yaw = -35);
                ticks(5);
                for (String[] outfit : outfits) {
                    for (int i = 0; i < slots.length; i++) set(m, slots[i], outfit[i]);
                    ticks(14); // until it has settled
                    quick("cosmetics-" + outfit[0].replace(" ", "") + "-" + side);
                    if (side == 1 && outfit == outfits[0]) { // a brown hat, not blue sky, and trousers, not green grass: a mod that keeps the matrices moved them away
                        ticks(10);
                        BufferedImage shot = ImageIO.read(new File("screenshots/cosmetics-CowboyHat-1.png"));
                        int hat = shot.getRGB(shot.getWidth() / 2, shot.getHeight() * 315 / 720);
                        expect((hat >> 16 & 255) > (hat & 255), "the hat is not on the head: " + Integer.toHexString(hat));
                        int legs = shot.getRGB(shot.getWidth() / 2, shot.getHeight() * 520 / 720);
                        expect(Math.max(legs & 255, legs >> 16 & 255) > (legs >> 8 & 255), "the player is gone: " + Integer.toHexString(legs));
                    }
                }
            }
            server(() -> {
                me.inventory.armor[3] = new ItemStack(Items.DIAMOND_HELMET);
                me.inventory.armor[2] = new ItemStack(Items.IRON_CHESTPLATE);
            });
            for (int o = 0; o < 3; o++) {
                for (int i = 0; i < slots.length; i++) set(m, slots[i], outfits[o][i]);
                ticks(14);
                quick("cosmetics-armor-" + o);
            }
            view(1);
            hold(mc().options.sneakKey, true);
            ticks(14);
            quick("cosmetics-sneak");
            hold(mc().options.sneakKey, false);
            game(() -> mc().openScreen(new net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen(p())));
            ticks(3);
            quick("cosmetics-inventory");
            game(() -> mc().openScreen(null));
            server(() -> { me.inventory.armor[3] = me.inventory.armor[2] = null; });
            var cape = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < 64; x++) for (int y = 0; y < 32; y++) cape.setRGB(x, y, 0xFFFF40FF);
            File png = new File("test-cape.png");
            ImageIO.write(cape, "png", png);
            for (String slot : slots) set(m, slot, "None");
            set(m, "Own Cape", png.getAbsolutePath());
            soon(() -> Cosmetics.cape(p(), null) != null, "the own cape");
            ticks(5);
            quick("cosmetics-cape");
            png.delete();
        });
        play("SharedCosmetics", () -> {
            rival(-1.5, Y, 3.5);
            Module m = on("Cosmetics");
            set(m, "Hat", "Top Hat");
            set(m, "Top Hat Custom Colors", true);
            game(() -> { ((dev.pitufos.client.setting.ColorSetting) m.settings.stream().filter(s -> s.name.equals("Top Hat Color")).findFirst().orElseThrow()).setHex("#00FF00"); });
            view(1);
            ticks(15);
            int[] off = redAndGreen("shared-cosmetics-off");
            // a rival of an offline server has no uuid the client asks for, so its look is put in place here
            var known = SharedCosmetics.class.getDeclaredField("known");
            known.setAccessible(true);
            var read = SharedCosmetics.Wearer.class.getDeclaredMethod("read", com.google.gson.JsonObject.class);
            read.setAccessible(true);
            game(() -> {
                var w = new SharedCosmetics.Wearer();
                read.invoke(w, new com.google.gson.JsonParser().parse("{'look':{'worn':['Top Hat','None','Angel Wings'],'colors':['#FF0000','#FF0000','#FF0000'],'size':100,'wingSpeed':100,'hideCape':true}}").getAsJsonObject());
                ((java.util.Map<java.util.UUID, Object>) known.get(null)).put(mc().world.getPlayer("Rival").getUuid(), w);
                return null;
            });
            ticks(15);
            int[] on = redAndGreen("shared-cosmetics-on");
            var walled = SharedCosmetics.Wearer.class.getDeclaredField("walled");
            walled.setAccessible(true);
            for (var block : new net.minecraft.block.Block[] {Blocks.GLASS, Blocks.STONE, Blocks.AIR}) { // nobody sees them behind a wall, so they are not drawn
                for (int x = -4; x <= 4; x++) for (int y = Y; y < Y + 5; y++) block(x, y, 2, block);
                ticks(15);
                if (game(() -> walled.getBoolean(SharedCosmetics.of(mc().world.getPlayer("Rival").getUuid()))) != (block == Blocks.STONE)) throw new AssertionError("Behind " + block);
            }
            game(SharedCosmetics::clear);
            view(0);
            String all = "red and green pixels off " + java.util.Arrays.toString(off) + ", on " + java.util.Arrays.toString(on);
            System.out.println("RESULT SharedCosmetics: " + all);
            if (on[0] - off[0] < 500 || off[1] < 100 || Math.abs(on[1] - off[1]) > off[1] / 5) throw new AssertionError(all);
        });
        play("Online", () -> {
            rival(-1.5, Y, 3.5);
            Module bright = on("Fullbright");
            ticks(25);
            var info = mc().getNetworkHandler().getOnlinePlayer("Rival");
            var real = info.getSkinTexture();
            var known = SharedCosmetics.class.getDeclaredField("known");
            known.setAccessible(true);
            var read = SharedCosmetics.Wearer.class.getDeclaredMethod("read", com.google.gson.JsonObject.class);
            read.setAccessible(true);
            game(() -> {
                var w = new SharedCosmetics.Wearer();
                read.invoke(w, new com.google.gson.JsonParser().parse("{'look':null,'dress':{'skin':'bb384a1079b9a6f2811520c7991b6e8150d02e5a96457e44509e30822f72f38e','slim':true,'role':{'name':'Dono','color':16733525}}}").getAsJsonObject());
                ((java.util.Map<java.util.UUID, Object>) known.get(null)).put(info.getProfile().getId(), w);
                return null;
            });
            soon(() -> !info.getSkinTexture().equals(real), "the skin of a friend");
            String tab = mc().gui.getPlayerTabOverlay().getDisplayName(info);
            expect(tab.contains("\u00A7cDono") && info.getModelType().equals("slim"), "the role and arms of a friend: " + tab + " " + info.getModelType());
            quick("online-friend");
            var block = Online.class.getDeclaredField("sanction");
            block.setAccessible(true);
            var staff = Online.class.getDeclaredField("staff");
            staff.setAccessible(true);
            game(() -> {
                block.set(null, new Online.Sanction("6cdefbf7-b34e-4010-9a9a-9c27e3b1253e", "Usou macro fora do evento", System.currentTimeMillis() + 86_400_000));
                staff.set(null, true);
                return null;
            });
            ticks(30);
            expect(dev.pitufos.client.PitufosClient.modules().activeCount() == 0 && info.getSkinTexture().equals(real), "blocked: nothing runs");
            quick("online-blocked");
            for (boolean v2 : new boolean[] {false, true}) {
                game(() -> { dev.pitufos.client.config.GuiSettings.V2.set(v2); mc().openScreen(dev.pitufos.client.gui.ClickGuiScreen.open()); });
                ticks(25);
                quick("online-menu-" + (v2 ? "v2" : "classic"));
                game(() -> mc().openScreen(null));
            }
            game(() -> {
                block.set(null, null);
                staff.set(null, false);
                return null;
            });
            ticks(3);
            expect(bright.isEnabled(), "the block is over");
        });
        play("Disguise", () -> {
            var skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) if (!(x >= 54 && x < 56 && y >= 20 && y < 32)) skin.setRGB(x, y, (x / 4 + y / 4) % 2 == 0 ? 0xFFE53935 : 0xFFFFEB3B);
            var cape = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < 64; x++) for (int y = 0; y < 32; y++) cape.setRGB(x, y, 0xFF43A047);
            File png = new File("test-skin.png"), dir = new File(mc().gameDir, "pitufos-capes"), green = new File(dir, Capes.HASHES[1]);
            ImageIO.write(skin, "png", png);
            dir.mkdirs();
            ImageIO.write(cape, "png", green); // as if it had been downloaded before
            on("Disguise", "Name", "Pitufo", "Skin", png.getAbsolutePath(), "Cape", Capes.NAMES[1]);
            view(1);
            ticks(20);
            String own = mc().getSession().getUsername();
            game(() -> mc().gui.getChat().addMessage(new LiteralText("<\u00A7a" + own + "\u00A7r> hi").append(new LiteralText(" from " + own))));
            game(() -> KeyBinding.set(mc().options.playerListKey.getKeyCode(), true));
            picture("disguise");
            game(() -> KeyBinding.set(mc().options.playerListKey.getKeyCode(), false));
            expect(Disguise.rename("\u00A7c" + own + "\u00A7f: 3").equals("\u00A7cPitufo\u00A7f: 3") && Disguise.rename("x" + own).equals("x" + own), "the name in a line");
            wield(null);
            view(0);
            picture("disguise-hand");
            green.delete(); // or the menu goes on showing it as the Migrator
        });
        play("CustomCrosshair", () -> {
            Module m = on("Custom Crosshair", "Size", 12.0, "Center Dot", true, "Target Tint", true);
            for (String style : new String[] {"Cross", "T", "X", "Dot", "Circle"}) {
                set(m, "Style", style);
                picture("crosshair-" + style);
            }
        });
        play("ModuleList", () -> {
            Module m = on("Module List");
            on("Performance", "Show Stats", true);
            on("PlayerESP");
            picture("list-left");
            set(m, "Side", "Right");
            picture("list-right");
        });
        play("NoBlindness", () -> {
            server(() -> { for (int id : new int[] {StatusEffect.BLINDNESS.id, StatusEffect.NAUSEA.id}) me.addStatusEffect(new StatusEffectInstance(id, 400, 0)); });
            ticks(60);
            picture("blind");
            on("No Blindness / No Nausea");
            picture("not-blind");
        });
        play("Performance", () -> {
            on("Performance");
            Entity cow = game(() -> { var e = new net.minecraft.entity.living.mob.passive.animal.CowEntity(mc().world); e.setPosition(0, Y, 60); return e; });
            expect(Performance.tooFar(cow, 0, Y, 0) && !Performance.tooFar(cow, 0, Y, 20) && !Performance.tooFar(p(), 0, Y, 500), "the entity distance");
            server(() -> { me.world.addEntity(new ItemEntity(me.world, 1, Y + 0.5, 3, new ItemStack(Items.DIAMOND, 64))); });
            block(-1, Y, 4, Blocks.CHEST);
            picture("performance");
        });
        play("RenderOptimizer", () -> {
            armor(me, true);
            server(() -> { me.setOnFireFor(20); });
            ticks(6);
            quick("fire");
            on("Render Optimizer", "Fire", true);
            ticks(6);
            quick("no-fire");
            game(() -> module("Render Optimizer").setEnabled(false));
            server(() -> { me.extinguish(); });
            command("weather rain 100");
            command("title @a times 0 200 0");
            command("title @a title {text:\"Title\"}");
            command("scoreboard objectives add kills dummy Kills");
            command("scoreboard players set @a kills 3");
            command("scoreboard objectives setdisplay sidebar kills");
            ticks(100);
            picture("effects");
            Module m = module("Render Optimizer");
            game(() -> { for (Setting<?> s : m.settings) if (s instanceof dev.pitufos.client.setting.BoolSetting b) b.set(true); });
            on("Render Optimizer");
            picture("no-effects");
            view(1);
            server(() -> { me.extinguish(); });
            picture("clear-armor");
            view(0);
            game(() -> mc().openScreen(new SurvivalInventoryScreen(p())));
            picture("no-tint");
            command("weather clear 1000");
            command("scoreboard objectives remove kills");
        });
        play("Everything", () -> {
            dressed(true);
            block(-2, Y, 5, Blocks.CHEST);
            wield(worn(Items.IRON_SWORD, 100, true));
            game(() -> { for (Module m : dev.pitufos.client.PitufosClient.modules().all()) if (m.category == dev.pitufos.client.module.Category.VISUAL && !(m instanceof Freecam) && !(m instanceof FreeLook) && !(m instanceof Zoom)) m.setEnabled(true); });
            click(mc().options.attackKey);
            picture("everything");
        });
        end();
    }

    private VisualTest() {}
}
