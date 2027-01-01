package dev.pitufos.gametest;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.JavaOps;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.Setting;
import dev.pitufos.client.setting.TextSetting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the DrDonut macros against a stand-in for DonutSMP: menus, dialogs and chat lines as those modules expect them.
 * It shows that the macros work through such menus, not that the real server still looks like this.
 */
public final class DonutGameTest implements FabricClientGameTest {
    /** One listing of the auction house. */
    private record Offer(ItemStack stack, long price, String seller) {}

    private final List<String> failures = new ArrayList<>(), log = new ArrayList<>();
    private final List<Offer> market = new ArrayList<>();
    private final Map<String, String> order = new LinkedHashMap<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private String filter = "Lowest Price";
    private int collectable, pages, listings;
    private boolean ordered;

    @Override public void runTest(ClientGameTestContext context) {
        List<String> only = Arrays.asList(System.getenv().getOrDefault("PITUFOS_ONLY", "Donut").split(","));
        Map<String, Runnable> tests = new LinkedHashMap<>();
        tests.put("Alerts", this::alerts);
        tests.put("Finders", this::finders);
        tests.put("Marks", this::marks);
        tests.put("Player", this::player);
        tests.put("AutoSell", this::autoSell);
        tests.put("Sniper", this::sniper);
        tests.put("AhSell", this::auctionSeller);
        tests.put("Orders", this::orders);
        tests.put("Dropper", this::dropper);
        tests.put("Pay", this::pay);
        tests.put("Teleports", this::teleports);
        tests.put("Home", this::home);
        tests.put("Protect", this::protect);
        if (!only.contains("Donut")) tests.keySet().removeIf(name -> !only.contains("Donut" + name));
        if (System.getenv("DRAY_DIR") != null || tests.isEmpty()) return;
        this.context = context;
        commands();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            server = world.getServer();
            context.waitTicks(100);
            for (Runnable test : tests.values()) {
                try {
                    test.run();
                } catch (Throwable t) {
                    t.printStackTrace();
                    failures.add("threw " + t);
                }
                if (PitufosClient.modules().crashes > 0) failures.add("a module threw, see the log");
                PitufosClient.modules().crashes = 0;
            }
        }
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " failed:\n" + String.join("\n", failures));
        System.out.println("RESULT all Donut passed");
    }

    // ---- scenarios

    private void alerts() {
        reset();
        set("StaffAlert", "Staff Names", "Opponent");
        on("StaffAlert");
        on("PlayerAlert");
        on("FakeStats");
        context.waitTicks(5);
        server.runOnServer(s -> Opponent.join(s, "Opponent").setPos(me(s).position().add(3, 0, 3)));
        expect(wait(60, () -> chat("Player!") == 1), "PlayerAlert: no message");
        expect(wait(100, () -> chat("STAFF NEAR") == 1), "StaffAlert: " + chat("STAFF NEAR") + " alarms");
        // the same player, now known only by the tag of its team
        off("StaffAlert");
        set("StaffAlert", "Staff Names", "");
        // a clan, after the name, is not staff
        server.runOnServer(s -> {
            var clan = s.getScoreboard().addPlayerTeam("clan");
            clan.setPlayerSuffix(net.minecraft.network.chat.Component.literal(" [DONO]"));
            s.getScoreboard().addPlayerToTeam("Opponent", clan);
        });
        on("StaffAlert");
        context.waitTicks(80);
        expect(chat("[DONO]") == 0, "StaffAlert: took a clan for staff");
        off("StaffAlert");
        server.runOnServer(s -> {
            var team = s.getScoreboard().addPlayerTeam("staff");
            team.setPlayerPrefix(net.minecraft.network.chat.Component.literal("[ADMIN] ").withStyle(net.minecraft.ChatFormatting.BLUE));
            s.getScoreboard().addPlayerToTeam("Opponent", team);
        });
        on("StaffAlert");
        expect(wait(100, () -> chat("Staff online: §e[ADMIN] Opponent") == 1), "StaffAlert: the tag was not announced");
        expect(chat("STAFF NEAR! §e[ADMIN] Opponent") == 1, "StaffAlert: no alarm for the tag");
        context.takeScreenshot("donut-alerts");
        // and by a text that rides on it, as some servers draw name tags
        off("StaffAlert");
        server.runOnServer(s -> {
            s.getScoreboard().removePlayerTeam(s.getScoreboard().getPlayerTeam("staff"));
            var text = new net.minecraft.world.entity.Display.TextDisplay(net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY, me(s).level());
            text.setText(net.minecraft.network.chat.Component.literal("helper Opponent"));
            var opponent = s.getPlayerList().getPlayerByName("Opponent");
            text.setPos(opponent.position());
            me(s).level().addFreshEntity(text);
            // the server itself lets nothing ride on a player, plugins only send the packet
            var ride = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer()).writeVarInt(opponent.getId()).writeVarIntArray(new int[] {text.getId()});
            me(s).connection.send(net.minecraft.network.protocol.game.ClientboundSetPassengersPacket.STREAM_CODEC.decode(ride));
        });
        on("StaffAlert");
        expect(wait(100, () -> chat("Staff online: §e[helper] Opponent") == 1), "StaffAlert: the name tag was not announced");
        server.runOnServer(s -> me(s).level().getEntitiesOfClass(net.minecraft.world.entity.Display.class, me(s).getBoundingBox().inflate(16)).forEach(d -> d.discard()));
        // in another world, out of the tab list: only /msg still names them, and that is no vanish
        off("StaffAlert");
        set("StaffAlert", "Staff Names", "Opponent");
        set("StaffAlert", "Ask Server", true);
        staffAt(300, false);
        on("StaffAlert");
        expect(wait(200, () -> chat("§f joined") == 1), "StaffAlert: staff of another world is not online");
        context.waitTicks(40);
        expect(chat("is in vanish") == 0, "StaffAlert: took another world for vanish");
        // here, and then hidden: first from the tab list, then the body too
        staffAt(3, true);
        expect(wait(100, () -> client(mc -> mc.level.players().size()) == 2), "StaffAlert: no body");
        context.waitTicks(20);
        staffAt(3, false);
        expect(wait(40, () -> chat("is in vanish") == 1), "StaffAlert: missed the vanish");
        staffAt(300, false);
        expect(wait(100, () -> client(mc -> mc.level.players().size()) == 1), "StaffAlert: the body stays");
        context.waitTicks(120);
        expect(chat("is back to normal") == 0, "StaffAlert: forgot the vanish at once");
        expect(wait(150, () -> chat("is back to normal") == 1), "StaffAlert: still hidden long after the body went");
        expect(chat("§f left") == 0, "StaffAlert: took the vanish for leaving");
        off("StaffAlert");
        set("StaffAlert", "Ask Server", false);
        set("StaffAlert", "Staff Names", "");
        server.runOnServer(s -> s.getPlayerList().getPlayers().stream().filter(p -> p instanceof Opponent).toList().forEach(p -> s.getPlayerList().remove(p)));
        context.waitTicks(10);
    }

    /** Puts the other player this far away, in the tab list or not. */
    private void staffAt(int distance, boolean listed) {
        server.runOnServer(s -> {
            var opponent = s.getPlayerList().getPlayerByName("Opponent");
            me(s).connection.send(listed ? net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(opponent))
                : new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(List.of(opponent.getUUID())));
            opponent.setPos(me(s).position().add(distance, 0, 3));
        });
    }

    /** All base finders and the map, while blocks change around them. */
    private void finders() {
        reset();
        List<String> names = client(mc -> PitufosClient.modules().all().stream()
            .filter(m -> m.category == Category.DRDONUT && List.of("Bases", "Ores", "Map", "Spawners").contains(m.group)).map(m -> m.name).toList());
        for (String name : names) if (!name.equals("Render Toggle")) on(name);
        for (int i = 0; i < 6; i++) {
            server.runCommand("fill -20 -60 20 20 -58 40 " + (i % 2 == 0 ? "spawner" : "air"));
            server.runCommand("fill -20 -60 -40 20 -58 -20 " + (i % 2 == 0 ? "amethyst_cluster" : "air"));
            server.runCommand("setblock 5 -60 5 ancient_debris");
            context.waitTicks(20);
        }
        context.takeScreenshot("donut-finders");
        for (String name : names) if (!name.equals("Render Toggle")) expect(client(mc -> module(name).isEnabled()), name + " went off");
        int distance = client(mc -> mc.options.renderDistance().get());
        client(mc -> { module("Render Toggle").onKeybind(); return null; });
        context.waitTicks(5);
        client(mc -> { module("Render Toggle").setEnabled(false); return null; });
        context.waitTicks(5);
        expect(distance == client(mc -> mc.options.renderDistance().get()), "RenderToggle: the render distance did not come back");
    }

    /** What the three finders without a block of their own mark, and that they leave everything else alone. */
    private void marks() {
        reset();
        String[] names = {"Chunk Changes", "Light Changes", "Player Signals"};
        for (String name : names) on(name);
        int home = client(mc -> mc.player.getBlockX() >> 4), row = client(mc -> mc.player.getBlockZ() >> 4), x = home << 4, z = row << 4;
        server.runCommand("setblock " + x + " 40 " + z + " stone");
        server.runCommand("summon item " + (x + 3) + " -59 " + (z + 3) + " {Item:{id:\"minecraft:stone\"},PickupDelay:32767}");
        context.waitTicks(80); // Player Signals waits for the world to settle
        for (String name : names) expect(marks(name) == 0, name + ": marks " + marks(name) + " chunks in a quiet world");
        // an item that someone picks up whom the server does not show
        server.runOnServer(s -> {
            var item = me(s).level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, me(s).getBoundingBox().inflate(16)).getFirst();
            me(s).connection.send(new net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket(item.getId(), 987654, 1));
        });
        // redstone below Y 0, outside the chunks around the player
        server.runCommand("setblock " + (x + 64) + " -50 " + z + " redstone_block");
        context.waitTicks(10);
        int hidden = marks("Player Signals"), redstone = marks("Light Changes");
        // the player leaves, someone builds, the player comes back
        Vec3 at = client(mc -> mc.player.position());
        server.runCommand("forceload add " + x + " " + z);
        server.runOnServer(s -> me(s).teleportTo(at.x + 2000, at.y, at.z));
        context.waitTicks(60);
        server.runCommand("setblock " + x + " 40 " + z + " obsidian");
        server.runOnServer(s -> me(s).teleportTo(at.x, at.y, at.z));
        int changed = wait(200, () -> marks("Chunk Changes") > 0) ? marks("Chunk Changes") : 0;
        result("Marks: chunk changes " + changed + ", light changes " + redstone + ", player signals " + hidden);
        expect(changed == 1, "Chunk Changes: marked " + changed + " chunks instead of 1");
        expect(redstone == 1, "Light Changes: marked " + redstone + " chunks instead of 1");
        expect(hidden == 1, "Player Signals: marked " + hidden + " chunks instead of 1");
        for (String name : names) off(name);
        server.runCommand("forceload remove all");
        server.runCommand("setblock " + x + " 40 " + z + " air");
        server.runCommand("setblock " + (x + 64) + " -50 " + z + " air");
        server.runCommand("kill @e[type=item]");
    }

    private int marks(String name) { return client(mc -> ((Map<?, ?>) CombatGameTest.read(module(name), "marks")).size()); }

    private void player() {
        reset();
        on("NoFall");
        on("SpeedMine");
        on("AntiTrap");
        on("TridentUtil");
        context.waitTicks(10);
        Vec3 at = client(mc -> mc.player.position());
        server.runOnServer(s -> me(s).teleportTo(at.x, at.y + 8, at.z));
        context.waitTicks(4);
        on("AirStuck");
        context.waitTicks(3);
        double stuck = client(mc -> mc.player.getY());
        context.waitTicks(20);
        expect(client(mc -> mc.player.getY()) == stuck, "AirStuck: the player moved");
        off("AirStuck");
        context.waitTicks(60);
        float health = server.computeOnServer(s -> me(s).getHealth());
        result("NoFall: health " + health + " after 8 blocks");
        expect(health == 20, "NoFall: took fall damage");
    }

    private void autoSell() {
        reset();
        for (int i = 9; i < 14; i++) give(i, new ItemStack(Items.DIRT, 64));
        give(20, new ItemStack(Items.DIAMOND_SWORD));
        set("AutoSell", "Sell From", 3);
        set("AutoSell", "Wait", 1);
        on("AutoSell");
        expect(wait(200, () -> count(Items.DIRT) == 0), "AutoSell: did not sell");
        context.waitTicks(30);
        expect(count(Items.DIAMOND_SWORD) == 1, "AutoSell: sold the sword");
        expect(client(mc -> module("AutoSell").isEnabled()), "AutoSell: went off");
        off("AutoSell");
    }

    private void sniper() {
        reset();
        market.add(new Offer(sword(3), 900, "Bob"));
        market.add(new Offer(sword(5), 5_000, "Bob"));
        filter = "Lowest Price";
        set("AhSniper", "Item", "diamond_sword sharpness 5 = 1k");
        set("AhSniper", "Resell For", "3k");
        on("AhSniper");
        context.waitTicks(80);
        expect(filter.equals("Recently Listed"), "AhSniper: the filter is " + filter);
        expect(log.stream().noneMatch(l -> l.startsWith("bought")), "AhSniper: bought the wrong one: " + log);
        market.addFirst(new Offer(sword(5), 950, "Alice"));
        expect(wait(300, () -> log.contains("bought 950")), "AhSniper: did not buy: " + log);
        expect(wait(200, () -> log.contains("listed 1 for 3000")), "AhSniper: did not resell: " + log);
        expect(wait(100, () -> !client(mc -> module("AhSniper").isEnabled())), "AhSniper: still on after the last buy");
    }

    private void auctionSeller() {
        reset();
        give(12, new ItemStack(Items.NETHERITE_INGOT, 5));
        market.add(new Offer(new ItemStack(Items.NETHERITE_INGOT, 2), 4_000, "Bob"));
        set("AhSell", "Items", "netherite_ingot = 1.5k");
        set("AhSell", "Items Per Listing", 2);
        set("AhSell", "Price Check", 10);
        on("AhSell");
        // 2000 each at Bob's, 100 less, two together
        expect(wait(500, () -> log.stream().filter("listed 2 for 3800"::equals).count() == 2), "AhSell: " + log);
        expect(count(Items.NETHERITE_INGOT) == 1, "AhSell: " + count(Items.NETHERITE_INGOT) + " left");
        market.add(new Offer(new ItemStack(Items.NETHERITE_INGOT), 1_700, "Bob"));
        expect(wait(900, () -> log.stream().filter("listed 2 for 3200"::equals).count() == 2), "AhSell: did not follow the price: " + log);
        off("AhSell");
    }

    private void orders() {
        reset();
        ordered = false;
        set("AhSell", "Items", "netherite_ingot = 1.5k");
        set("AhSell", "Items Per Listing", 1);
        set("AhSell", "Restock By Order", true);
        set("AhSell", "Order Amount", 10);
        set("AhSell", "Max Order Price", "1.2k");
        on("AhSell");
        expect(wait(700, () -> ordered), "Orders: none created: " + order);
        expect(order.toString().equals("{item=netherite ingot, amount=10, price=1100}"), "Orders: " + order);
        collectable = 3;
        expect(wait(700, () -> log.stream().anyMatch(l -> l.startsWith("listed 1"))), "Orders: did not collect and list: " + log);
        off("AhSell");
        set("AhSell", "Restock By Order", false);
    }

    private void dropper() {
        reset();
        ordered = true;
        collectable = 64;
        set("OrderDropper", "Pages To Drop", 2);
        set("OrderDropper", "Drop Delay", 100);
        // the first slot is the pane for a new order, the order is behind it
        set("OrderDropper", "Order", 2);
        on("OrderDropper");
        expect(wait(400, () -> !client(mc -> module("OrderDropper").isEnabled())), "OrderDropper: did not end");
        expect(pages == 2, "OrderDropper: dropped " + pages + " pages");
    }

    private void pay() {
        reset();
        give(9, new ItemStack(Items.DIAMOND, 10));
        server.runOnServer(s -> me(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA)));
        context.waitTicks(5); // the client has to know about it
        set("PanicPay", "Pay To", "Alice");
        set("PanicPay", "Sell Armor", true);
        on("PanicPay");
        expect(wait(600, () -> log.contains("paid Alice 1200000")), "PanicPay: " + log);
        expect(count(Items.DIAMOND) + count(Items.ELYTRA) == 0, "PanicPay: did not sell everything, " + count(Items.DIAMOND) + " diamonds, " + count(Items.ELYTRA) + " elytra");
        context.waitTicks(10);
        expect(!client(mc -> module("PanicPay").isEnabled()), "PanicPay: still on");
        var saved = client(mc -> { var json = new com.google.gson.JsonObject(); module("PanicPay").save(json); return json.toString(); });
        expect(!saved.contains("Alice"), "PanicPay: saves who gets the money");
    }

    private void teleports() {
        reset();
        set("TpMacro", "Player", "Alice");
        set("TpMacro", "Interval", 500);
        on("TpMacro");
        expect(wait(200, () -> log.stream().filter("tpa Alice"::equals).count() >= 3), "TpMacro: " + log);
        off("TpMacro");
        set("TpKillBot", "Delay", 0);
        set("TpKillBot", "Letters", "abz");
        set("TpKillBot", "Never Request", "Zed");
        on("TpKillBot");
        expect(wait(400, () -> log.contains("tpahere Alice") && log.contains("tpahere Bob")), "TpKillBot: " + log);
        expect(!log.contains("tpahere Zed"), "TpKillBot: asked Zed");
        expect(client(mc -> module("SilentAura").isEnabled()), "TpKillBot: SilentAura is off");
        off("TpKillBot");
        expect(!client(mc -> module("SilentAura").isEnabled()), "TpKillBot: SilentAura stays on");
    }

    private void home() {
        reset();
        set("HomeMeta", "Delay", 0);
        on("HomeMeta");
        expect(wait(200, () -> log.contains("home 3")), "HomeMeta: " + log);
        expect(log.equals(List.of("delhome 3", "sethome 3", "rtp", "home 3")), "HomeMeta: " + log);
    }

    private void protect() {
        reset();
        server.runCommand("tp @a[limit=1] 1000.5 -60 1000.5");
        context.waitTicks(60);
        server.runCommand("fill 1000 -60 1010 1010 -60 1010 stone");
        server.runCommand("setblock 1003 -60 1003 spawner");
        server.runCommand("setblock 998 -60 999 ender_chest");
        give(1, server.computeOnServer(s -> enchanted(s, new ItemStack(Items.NETHERITE_PICKAXE), Enchantments.SILK_TOUCH, 1)));
        set("SpawnerProtect", "Disconnect", false);
        on("SpawnerProtect");
        context.waitTicks(10);
        expect(isSpawner(), "SpawnerProtect: started without a reason");
        server.runCommand("fill 1000 -60 1010 1010 -60 1010 air");
        expect(wait(300, () -> !isSpawner()), "SpawnerProtect: did not mine the spawner");
        // vanilla spawners drop nothing, DonutSMP's do
        server.runCommand("summon item 1003 -60 1003 {Item:{id:\"minecraft:spawner\",count:2}}");
        boolean stored = wait(500, () -> server.computeOnServer(s -> me(s).getEnderChestInventory().countItem(Items.SPAWNER)) == 2);
        expect(stored, "SpawnerProtect: not stored, " + count(Items.SPAWNER) + " in the inventory");
        wait(100, () -> !client(mc -> module("SpawnerProtect").isEnabled()));
        expect(!client(mc -> module("SpawnerProtect").isEnabled() || mc.options.keyUp.isDown() || mc.options.keyShift.isDown()), "SpawnerProtect: still on or holds a key");
    }

    private boolean isSpawner() { return client(mc -> mc.level.getBlockState(new net.minecraft.core.BlockPos(1003, -60, 1003)).is(net.minecraft.world.level.block.Blocks.SPAWNER)); }

    // ---- the stand-in server

    private void commands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            for (String name : List.of("sell", "ah", "orders", "order", "bal", "pay", "tpa", "tpahere", "rtp", "home", "sethome", "delhome", "fake")) {
                var text = Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                    command(c.getSource().getPlayerOrException(), name, StringArgumentType.getString(c, "text"));
                    return 1;
                });
                if (name.equals("tpahere")) text.suggests((c, builder) -> {
                    for (String player : List.of("Alice", "Bob", "Zed")) if (player.toLowerCase().startsWith(builder.getRemainingLowerCase())) builder.suggest(player);
                    return builder.buildFuture();
                });
                dispatcher.register(Commands.literal(name).executes(c -> {
                    command(c.getSource().getPlayerOrException(), name, "");
                    return 1;
                }).then(text));
            }
        });
    }

    private void command(ServerPlayer me, String name, String text) {
        switch (name) {
            case "sell" -> sell(me);
            case "ah" -> {
                if (text.startsWith("sell ")) dialog(me, "Are you sure?", null, List.of(), "Confirm", "fake list " + text.substring(5));
                else auction(me);
            }
            case "orders" -> {
                SimpleContainer items = new SimpleContainer(54);
                items.setItem(51, named(Items.CHEST, "Your Orders"));
                menu(me, "Orders (Page 1)", items, slot -> { if (slot == 51) ownOrders(me); });
            }
            case "order" -> {
                SimpleContainer items = new SimpleContainer(54);
                items.setItem(0, lore(new ItemStack(Items.NETHERITE_INGOT), "$1K each"));
                menu(me, "Orders (Page 1)", items, slot -> {});
            }
            case "bal" -> say(me, "You have $1.2M.");
            case "pay" -> dialog(me, "Confirm payment", null, List.of(), "Confirm", "fake pay " + text);
            case "fake" -> fake(me, text);
            case "rtp" -> { log.add("rtp"); me.teleportTo(me.getX() + 50, me.getY(), me.getZ()); }
            default -> log.add(name + " " + text);
        }
    }

    private void fake(ServerPlayer me, String text) {
        String step = text.split(" ")[0], value = text.substring(step.length()).strip();
        switch (step) {
            case "list" -> {
                ItemStack held = me.getMainHandItem().copy();
                me.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                log.add("listed " + held.getCount() + " for " + value);
                market.add(new Offer(held, Long.parseLong(value), me.getGameProfile().name()));
                say(me, "You listed " + held.getHoverName().getString() + " for $" + value);
            }
            case "pay" -> { log.add("paid " + value); say(me, "You paid " + value); }
            case "item" -> { order.put("item", value); dialog(me, "Select Item", null, List.of(), "Netherite Ingot", "fake enchant"); }
            case "enchant" -> dialog(me, "How many?", "amount", List.of(), "Next", "fake amount $(text)");
            case "amount" -> { order.put("amount", value); dialog(me, "Price per item", "price", List.of(), "Review Order", "fake price $(text)"); }
            case "price" -> {
                order.put("price", value);
                dialog(me, "Review Order", null, List.of("Amount: " + order.get("amount"), "Price: $1.1K each"), "Create Order", "fake create");
            }
            case "create" -> { ordered = true; say(me, "You ordered it"); }
            default -> failures.add("unknown step " + text);
        }
    }

    private void sell(ServerPlayer me) {
        SimpleContainer items = new SimpleContainer(54);
        me.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x6, id, inventory, items, 6) {
            @Override public void clicked(int slot, int button, ContainerInput input, Player player) {
                if (slot != 53) { super.clicked(slot, button, input, player); return; }
                items.clearContent();
                items.setItem(53, named(Items.DYE.lime(), "Sold"));
                say(me, "You sold it");
            }
        }, Component.literal("Sell")));
    }

    private void auction(ServerPlayer me) {
        SimpleContainer items = new SimpleContainer(54);
        List<Offer> shown = List.copyOf(market);
        for (int i = 0; i < shown.size(); i++) items.setItem(i, lore(shown.get(i).stack.copy(), "Price: $" + shown.get(i).price, "Seller: " + shown.get(i).seller));
        ItemStack hopper = named(Items.HOPPER, "Filter");
        List<Component> options = new ArrayList<>();
        for (String option : List.of("Lowest Price", "Highest Price", "Recently Listed"))
            options.add(Component.literal("- " + option).withStyle(style -> style.withColor(option.equals(filter) ? 0x55FF55 : 0xAAAAAA)));
        hopper.set(DataComponents.LORE, new ItemLore(options));
        items.setItem(47, hopper);
        items.setItem(49, named(Items.ANVIL, "Refresh"));
        items.setItem(51, named(Items.CHEST, "Your Items"));
        menu(me, "Auction (Page 1)", items, slot -> {
            if (slot == 47) filter = filter.equals("Lowest Price") ? "Highest Price" : filter.equals("Highest Price") ? "Recently Listed" : "Lowest Price";
            if (slot == 47 || slot == 49) auction(me);
            else if (slot == 51) ownListings(me);
            else if (slot < shown.size()) confirm(me, shown.get(slot));
        });
    }

    private void confirm(ServerPlayer me, Offer offer) {
        SimpleContainer items = new SimpleContainer(27);
        items.setItem(15, new ItemStack(Items.DYE.lime()));
        menu(me, "Confirm purchase", items, slot -> {
            if (slot != 15) return;
            me.closeContainer();
            if (!market.remove(offer)) { say(me, "This item was already bought"); return; }
            me.getInventory().add(offer.stack.copy());
            log.add("bought " + offer.price);
            say(me, "You bought it for $" + offer.price);
        });
    }

    private void ownListings(ServerPlayer me) {
        SimpleContainer items = new SimpleContainer(54);
        List<Offer> own = market.stream().filter(o -> o.seller.equals(me.getGameProfile().name())).toList();
        for (int i = 0; i < own.size(); i++) items.setItem(i, own.get(i).stack.copy());
        items.setItem(49, named(Items.BARRIER, "Back"));
        menu(me, "Your Items", items, slot -> {
            if (slot >= own.size()) return;
            market.remove(own.get(slot));
            me.getInventory().add(own.get(slot).stack.copy());
            ownListings(me);
        });
    }

    private void ownOrders(ServerPlayer me) {
        SimpleContainer items = new SimpleContainer(54);
        items.setItem(0, named(Items.STAINED_GLASS_PANE.gray(), "New Order"));
        if (ordered) items.setItem(1, new ItemStack(Items.NETHERITE_INGOT));
        menu(me, "Your Orders", items, slot -> {
            if (slot == 0) { me.closeContainer(); dialog(me, "Item", "search", List.of(), "Search", "fake item $(text)"); }
            else if (slot == 1 && ordered) ownOrder(me);
        });
    }

    private void ownOrder(ServerPlayer me) {
        SimpleContainer items = new SimpleContainer(27);
        if (collectable == 0) items.setItem(15, named(Items.DYED_TERRACOTTA.red(), "Cancel Order"));
        else items.setItem(13, named(Items.CHEST, "Collect Items"));
        menu(me, "Order", items, slot -> { if (slot == 13 && collectable > 0) collected(me); });
    }

    private void collected(ServerPlayer me) {
        SimpleContainer items = new SimpleContainer(54);
        for (int i = 0; i < Math.min(45, collectable); i++) items.setItem(i, new ItemStack(Items.NETHERITE_INGOT));
        items.setItem(52, named(Items.DROPPER, "Drop"));
        menu(me, "Collect Items", items, slot -> {
            if (slot == 52) {
                pages++;
                collectable -= Math.min(45, collectable);
                collected(me);
            } else if (slot < 45 && !items.getItem(slot).isEmpty()) {
                me.getInventory().add(items.removeItemNoUpdate(slot));
                collectable--;
            }
        });
    }

    private void menu(ServerPlayer me, String title, SimpleContainer items, IntConsumer click) {
        int rows = items.getContainerSize() / 9;
        me.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(rows == 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, id, inventory, items, rows) {
            @Override public void clicked(int slot, int button, ContainerInput input, Player player) {
                if (slot >= 0 && slot < items.getContainerSize()) click.accept(slot);
                sendAllDataToRemote();
            }
        }, Component.literal(title)));
    }

    private void dialog(ServerPlayer me, String title, String field, List<String> lines, String button, String command) {
        List<DialogBody> body = new ArrayList<>();
        for (String line : lines) body.add(new PlainMessage(Component.literal(line), 200));
        List<Input> inputs = field == null ? List.of() : List.of(new Input("text", new TextInput(200, Component.literal(field), true, "", 32, Optional.empty())));
        Action action = field == null ? new StaticAction(new ClickEvent.RunCommand(command)) : new CommandTemplate(ParsedTemplate.CODEC.parse(JavaOps.INSTANCE, command).getOrThrow());
        Dialog dialog = new MultiActionDialog(new CommonDialogData(Component.literal(title), Optional.empty(), true, false, DialogAction.CLOSE, body, inputs),
            List.of(new ActionButton(new CommonButtonData(Component.literal("Cancel"), Optional.empty(), 150), Optional.empty()),
                new ActionButton(new CommonButtonData(Component.literal(button), Optional.empty(), 150), Optional.of(action))), Optional.empty(), 2);
        me.openDialog(Holder.direct(dialog));
    }

    private static void say(ServerPlayer me, String text) { me.sendSystemMessage(Component.literal(text)); }
    private static ItemStack named(Item item, String name) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }
    private static ItemStack lore(ItemStack stack, String... lines) {
        stack.set(DataComponents.LORE, new ItemLore(Arrays.stream(lines).<Component>map(Component::literal).toList()));
        return stack;
    }

    // ---- helpers

    private ItemStack sword(int sharpness) { return server.computeOnServer(s -> enchanted(s, new ItemStack(Items.DIAMOND_SWORD), Enchantments.SHARPNESS, sharpness)); }

    private static ItemStack enchanted(net.minecraft.server.MinecraftServer s, ItemStack stack, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, int level) {
        stack.enchant(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key), level);
        return stack;
    }

    private static ServerPlayer me(net.minecraft.server.MinecraftServer s) { return s.getPlayerList().getPlayers().stream().filter(p -> !(p instanceof Opponent)).findFirst().orElseThrow(); }

    private void reset() {
        client(mc -> { for (Module m : PitufosClient.modules().all()) m.setEnabled(false); mc.player.getInventory().setSelectedSlot(0); return null; });
        context.waitTicks(5);
        log.clear();
        market.clear();
        order.clear();
        collectable = pages = 0;
        server.runOnServer(s -> {
            ServerPlayer me = me(s);
            me.getInventory().clearContent();
            me.setGameMode(GameType.SURVIVAL);
            me.setHealth(20);
        });
        server.runCommand("tp @a[limit=1] 0.5 -60 0.5 0 0");
        context.waitTicks(20);
    }

    private void give(int slot, ItemStack stack) {
        server.runOnServer(s -> me(s).getInventory().setItem(slot, stack));
        context.waitTicks(1);
    }

    private int count(Item item) {
        return server.computeOnServer(s -> me(s).getInventory().countItem(item));
    }

    private int chat(String text) {
        return client(mc -> {
            try {
                var field = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
                field.setAccessible(true);
                return (int) ((List<?>) field.get(mc.gui.hud.getChat())).stream().filter(m -> m.toString().contains(text)).count();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private boolean wait(int ticks, java.util.function.BooleanSupplier until) {
        for (int i = 0; i < ticks; i++) {
            if (until.getAsBoolean()) return true;
            context.waitTick();
        }
        return until.getAsBoolean();
    }

    private void on(String name) { client(mc -> { module(name).setEnabled(true); return null; }); }
    private void off(String name) { client(mc -> { module(name).setEnabled(false); return null; }); context.waitTicks(5); }
    private static Module module(String name) { return PitufosClient.modules().all().stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow(() -> new AssertionError("no module " + name)); }

    private static void set(String module, String setting, Object value) {
        Setting<?> s = module(module).settings.stream().filter(x -> x.name.equals(setting)).findFirst().orElseThrow(() -> new AssertionError(module + " has no " + setting));
        if (s instanceof NumberSetting n) n.set(((Number) value).doubleValue());
        else if (s instanceof BoolSetting b) b.set((Boolean) value);
        else if (s instanceof ModeSetting m) m.set((String) value);
        else if (s instanceof TextSetting t) t.set((String) value);
    }

    private <T> T client(java.util.function.Function<Minecraft, T> action) { return context.computeOnClient(action::apply); }
    private static void result(String line) { System.out.println("RESULT " + line); }

    private void expect(boolean ok, String message) {
        if (ok) return;
        failures.add(message);
        result("FAILED " + message);
    }
}
