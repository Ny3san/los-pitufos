package dev.pitufos.client.modules.DrDonut;

import static dev.pitufos.client.gui.MenuTest.*;
import static dev.pitufos.client.modules.combat.CombatTest.*;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.pitufos.client.gui.PitufosV2Screen;
import dev.pitufos.client.modules.DrDonut.BaseClues.Kind;
import dev.pitufos.client.modules.combat.CombatTest;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.RemoteClientPlayerEntity;
import net.minecraft.client.gui.ChatMessage;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.DisconnectedScreen;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PlayerInfoS2CPacket;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldSettings.GameMode;

/** Plays the DrDonut modules in a real world. PITUFOS_ONLY takes the same names as in CombatTest. */
public final class DonutTest {
    @SuppressWarnings("unchecked")
    private static String chat() throws Exception {
        // the last of its lists; by position, because the finished jar has other names
        var field = java.util.Arrays.stream(ChatGui.class.getDeclaredFields()).filter(f -> f.getType() == List.class).reduce((x, y) -> y).orElseThrow();
        field.setAccessible(true);
        return Formatting.strip(game(() -> ((List<ChatMessage>) field.get(mc().gui.getChat())).stream().map(m -> m.getText().getFormattedString()).collect(Collectors.joining(" | "))));
    }

    private static void clearChat() throws Exception { game(() -> mc().gui.getChat().clear()); }
    private static void has(String text, String part) { expect(text.contains(part), "no \"" + part + "\" in: " + text); }
    private static void hasNot(String text, String part) { expect(!text.contains(part), "\"" + part + "\" in: " + text); }
    private static void says(String part) throws Exception {
        for (int i = 0; i < 100 && !chat().contains(part); i++) ticks(1);
        has(chat(), part);
    }

    private static void teleport(double x, double y, double z) throws Exception { server(() -> me.networkHandler.teleport(x, y, z, 0, 0)); }
    private static float mine() throws Exception { return server(() -> me.getHealth()); }

    /** Falls this far and lands; the damage. */
    private static float fall(int height) throws Exception {
        server(() -> { me.setHealth(20); me.invulnerableTimer = 0; });
        teleport(0.5, Y + height, 0.5);
        ticks(6);
        until(() -> p().onGround && p().y < Y + 0.1, "the ground");
        ticks(6);
        return 20 - mine();
    }

    /** Milliseconds until three stones in a row are gone on the server. */
    private static long mineRow() throws Exception {
        for (int z = 2; z <= 4; z++) block(0, Y + 1, z, Blocks.STONE);
        ticks(4);
        look(0, 0);
        long start = System.nanoTime();
        hold(mc().options.attackKey, true);
        for (int i = 0; i < 160 && !server(() -> { for (int z = 2; z <= 4; z++) if (me.world.getBlockState(new BlockPos(0, Y + 1, z)).getBlock() != Blocks.AIR) return false; return true; }); i++) Thread.sleep(25);
        long took = (System.nanoTime() - start) / 1_000_000;
        hold(mc().options.attackKey, false);
        ticks(10);
        expect(server(() -> me.world.getBlockState(new BlockPos(0, Y + 1, 4)).getBlock() == Blocks.AIR), "the last stone is still there");
        expect(game(() -> mc().world.getBlockState(new BlockPos(0, Y + 1, 4)).getBlock() == Blocks.AIR), "a stone came back");
        return took;
    }

    private static int clue(Kind kind) throws Exception {
        return game(() -> BaseClues.scan(mc().world.getChunkAt(0, 0), true, true).stream().filter(m -> m.kind() == kind).mapToInt(BaseClues.Marker::count).sum());
    }

    /** Far enough for the chunks at the start to unload, and back. */
    private static void trip(CombatTest.Play away) throws Exception {
        teleport(2000.5, Y, 0.5);
        until(() -> mc().world.getChunkAt(0, 0).isEmpty(), "the start to unload");
        ticks(20);
        away.run();
        teleport(0.5, Y, 0.5);
        until(() -> !mc().world.getChunkAt(0, 0).isEmpty(), "the start to load");
        ticks(20);
    }

    public static void run() throws Exception {
        start();
        String name = mc().getSession().getUsername();
        play("AirStuck", () -> {
            teleport(0.5, Y + 6, 0.5);
            ticks(4);
            var stuck = on("AirStuck");
            double y = game(() -> p().y);
            ticks(25);
            double now = game(() -> p().y), there = server(() -> me.y);
            expect(y > Y + 3 && now == y && Math.abs(there - y) < 1, "fell from " + y + " to " + now + ", on the server " + there);
            game(() -> { mc().options.perspective = 2; });
            picture("donut-airstuck-f5");
            game(() -> { mc().options.perspective = 0; stuck.setEnabled(false); });
            soon(() -> p().onGround, "the fall");
            JsonObject file = new JsonObject();
            file.addProperty("enabled", true);
            game(() -> stuck.load(file));
            expect(!stuck.isEnabled(), "the file switched it on");
        });
        play("NoFall", () -> {
            float hurt = fall(15);
            on("NoFall");
            float safe = fall(15), far = fall(150);
            expect(hurt >= 10 && safe == 0 && far == 0, "damage: " + hurt + " without, " + safe + " with, " + far + " from 150 blocks");
        });
        play("SpeedMine", () -> {
            rival(6, Y, -6);
            give(0, Items.IRON_PICKAXE, 1, 0);
            long slow = mineRow();
            on("SpeedMine");
            long fast = mineRow();
            expect(fast < slow * 0.75, "three stones: " + slow + " ms without, " + fast + " ms with");
            System.out.println("RESULT three stones: " + slow + " ms without, " + fast + " ms with");
            expect(SpeedMine.progress(Blocks.LOG, 0.1f) == 0.1f && SpeedMine.progress(Blocks.DIRT, 0.1f) == 0.1f && SpeedMine.progress(Blocks.GRAVEL, 0.1f) > 0.1f, "wrong blocks");
        });
        play("AntiTrap", () -> {
            server(() -> {
                me.world.addEntity(new ArmorStandEntity(me.world, 2.5, Y, 3.5));
                me.world.addEntity(new ChestMinecartEntity(me.world, -1.5, Y, 3.5));
            });
            soon(() -> mc().world.entities.stream().filter(e -> e instanceof ArmorStandEntity || e instanceof ChestMinecartEntity).count() == 2, "both");
            on("AntiTrap", "Chest Minecarts", false);
            soon(() -> mc().world.entities.stream().noneMatch(e -> e instanceof ArmorStandEntity), "the stand to go");
            expect(game(() -> mc().world.entities.stream().anyMatch(e -> e instanceof ChestMinecartEntity)), "the cart went too");
            on("AntiTrap", "Chest Minecarts", true);
            soon(() -> mc().world.entities.stream().noneMatch(e -> e instanceof ChestMinecartEntity), "the cart to go");
            expect(server(() -> me.world.entities.stream().filter(e -> e instanceof ArmorStandEntity || e instanceof ChestMinecartEntity).count() == 2), "gone on the server");
        });
        play("FakeStats", () -> {
            for (String line : List.of("objectives add info dummy Server", "objectives setdisplay sidebar info", "players set Kills: info 37", "players set Deaths: info 12",
                "players set Other info 5", "teams add t_money", "teams join t_money Money:")) command("scoreboard " + line);
            command("scoreboard players set Money: info 40");
            server(() -> me.world.getScoreboard().getTeam("t_money").setSuffix(" §a$1.5M"));
            ticks(4);
            expect(FakeStats.line("§aMoney: §2$1.5M").equals("§aMoney: §2$1.5M"), "changed while off");
            on("FakeStats", "Money", "9B", "Kills", "999");
            game(() -> {
                expect(FakeStats.line("§aMoney: §2$1.5M").equals("§aMoney: §29B"), FakeStats.line("§aMoney: §2$1.5M"));
                expect(FakeStats.line("§7Kills: ").equals("§7Kills: ") && FakeStats.score(37).equals("999"), "kills " + FakeStats.score(37));
                expect(FakeStats.line("Other").equals("Other") && FakeStats.score(5).equals("5"), "another line");
                expect(FakeStats.line("Deaths: §c1§b2").equals("Deaths: §c§k1§b§k2"), FakeStats.line("Deaths: §c1§b2"));
                expect(FakeStats.line("ꜱʜᴀʀᴅꜱ 7").equals("ꜱʜᴀʀᴅꜱ §k7"), FakeStats.line("ꜱʜᴀʀᴅꜱ 7"));
                expect(FakeStats.tab("§e$5.2k §7online").equals("§e9B§r§e §7online"), FakeStats.tab("§e$5.2k §7online"));
            });
            picture("donut-stats");
            command("scoreboard objectives remove info");
            command("scoreboard teams remove t_money");
        });
        play("StaffAlert", () -> {
            command("scoreboard teams add t_admin");
            command("scoreboard teams join t_admin Rival");
            server(() -> me.world.getScoreboard().getTeam("t_admin").setPrefix("§c[Admin] "));
            clearChat();
            on("StaffAlert", "Ask Server", true);
            says("STAFF NEAR! [Admin] Rival is 2 m from you");
            has(chat(), "Staff online: [Admin] Rival.");
            hasNot(chat(), name);
            picture("donut-staff");
            server(() -> rival.setGameMode(GameMode.SPECTATOR));
            says("Rival is in spectator");
            server(() -> rival.setGameMode(GameMode.SURVIVAL));
            says("Rival is back to normal");
            server(() -> mc().getServer().getPlayerManager().sendPacket(new PlayerInfoS2CPacket(PlayerInfoS2CPacket.Action.REMOVE_PLAYER, rival)));
            says("Rival is in vanish");
            // out of sight too: only the answers of the server still name them
            for (int i = 0; i < 20 && game(() -> mc().world.players.size()) != 1; i++) {
                rival(3000 + 20 * i, Y, 3000); // the server only looks who sees them after a move
                ticks(6);
            }
            until(() -> mc().world.players.size() == 1, "the rival to go");
            ticks(130);
            hasNot(chat(), "Rival left");
            // a body gone for 10 s: in another world, for all we know
            clearChat();
            says("Rival is back to normal");
            on("StaffAlert", "Ask Server", false);
            says("Rival left");
            server(() -> mc().getServer().getPlayerManager().sendPacket(new PlayerInfoS2CPacket(PlayerInfoS2CPacket.Action.ADD_PLAYER, rival)));
            for (int i = 0; i < 20 && game(() -> mc().world.players.size()) != 2; i++) {
                rival(i % 2 == 0 ? 40 : 20, Y, 20);
                ticks(6);
            }
            until(() -> mc().world.players.size() == 2, "the rival to come back");
            command("scoreboard teams remove t_admin");
        });
        play("PlayerAlert", () -> {
            clearChat();
            on("PlayerAlert", "Ignored Names", "Steve, rival");
            ticks(5);
            hasNot(chat(), "Player!");
            on("PlayerAlert", "Ignored Names", "", "Switch Modules", "full bright, nothing");
            says("Player! Rival is 2 m away (0 " + Y + " 3)");
            expect(module("Fullbright").isEnabled(), "did not switch the module");
            ticks(20);
            expect(module("Fullbright").isEnabled() && chat().split("Player!").length == 2, "warned twice: " + chat());
        });
        play("SpawnerFinder", () -> {
            clearChat();
            rival(6, Y, -6);
            block(2, Y, 6, Blocks.MOB_SPAWNER);
            on("SpawnerFinder", "Sky Beam", true, "Tracers", true);
            says("Spawner (Pig) found at 2 " + Y + " 6");
            picture("donut-spawner");
            block(2, Y, 6, Blocks.AIR);
        });
        play("BaseFinder", () -> {
            clearChat();
            for (int x = 1; x <= 4; x++) block(x, Y, 7, x == 4 ? Blocks.ENDER_CHEST : x == 2 ? Blocks.FURNACE : Blocks.CHEST);
            block(3, Y, 6, Blocks.TORCH);
            on("Base Finder", "Alerts", "Chat");
            says("Base Finder: Equipment at 4 " + Y + " 7");
            expect(clue(Kind.STORAGE) == 2 && clue(Kind.EQUIPMENT) == 1 && clue(Kind.MACHINE) == 1 && clue(Kind.LIGHT) == 1, "blocks");
            expect(clue(Kind.HIDDEN) == 0 && clue(Kind.SHAFT) == 0 && clue(Kind.FILLED) == 0, "found what is not there");
            picture("donut-base");
            rival(-3, Y, 5);
            for (int x = -5; x <= -1; x++) for (int z = 3; z <= 7; z++) block(x, Y + 12, z, Blocks.STONE);
            look(15, 10);
            ticks(25);
            picture("donut-base-player");
            // a torch the server hides, but not its light
            game(() -> {
                BlockPos torch = new BlockPos(3, Y, 6);
                mc().world.getChunkAt(0, 0).getSections()[0].setBlockState(3, Y, 6, Blocks.AIR.defaultState());
                expect(mc().world.getBlockState(torch).getBlock() == Blocks.AIR, "the torch is still there");
            });
            expect(clue(Kind.HIDDEN) == 1, "hidden light: " + clue(Kind.HIDDEN));
            // a shaft, and one filled up again inside granite
            server(() -> {
                for (int y = Y; y < Y + 10; y++) for (int x = 9; x <= 11; x++) for (int z = 9; z <= 11; z++)
                    if (x != 10 || z != 10) me.world.setBlockState(new BlockPos(x, y, z), Blocks.STONE.defaultState());
                for (int y = Y; y < Y + 4; y++) for (int x = 4; x <= 6; x++) for (int z = 10; z <= 12; z++)
                    me.world.setBlockState(new BlockPos(x, y, z), y == Y || x == 5 && z == 11 ? Blocks.STONE.defaultState() : Block.deserialize(Block.getId(Blocks.STONE) | 1 << 12));
            });
            ticks(10);
            expect(clue(Kind.SHAFT) == 1, "shaft: " + clue(Kind.SHAFT));
            expect(clue(Kind.FILLED) == 1, "refilled shaft: " + clue(Kind.FILLED));
            server(() -> { for (int y = Y; y < Y + 13; y++) for (int x = -5; x < 13; x++) for (int z = 3; z < 13; z++) me.world.setBlockState(new BlockPos(x, y, z), Blocks.AIR.defaultState()); });
            game(() -> mc().openScreen(new PitufosV2Screen()));
            openCard(module("Base Finder"));
            picture("donut-base-menu");
            game(() -> module("Base Finder").previewClick(5, 30, 200));
            expect(game(() -> module("Base Finder").settings.stream().anyMatch(s -> s.name.equals("Find Players") && s.get().equals(false))), "the switch did not work");
        });
        play("ChunkChanges", () -> {
            on("Chunk Changes", "Tracers", true);
            clearChat();
            trip(() -> block(5, 41, 5, Blocks.LEAVES));
            hasNot(chat(), "blocks changed");
            trip(() -> block(5, 42, 6, Blocks.STONE));
            says("Chunk Changes: blocks changed around Y 40 at"); // the rest is on the next line
            teleport(-20.5, Y, -20.5);
            ticks(10);
            look(-45, -42);
            picture("donut-chunks");
            block(5, 41, 5, Blocks.AIR);
            block(5, 42, 6, Blocks.AIR);
        });
        play("RenderToggle", () -> {
            int normal = game(() -> mc().options.viewDistance);
            on("Render Toggle", "Y Level", 10.0);
            teleport(0.5, 30, 0.5);
            ticks(4);
            teleport(0.5, Y, 0.5);
            soon(() -> mc().options.viewDistance == 2, "the short distance");
            soon(() -> mc().options.viewDistance == normal, "the distance from before");
            ticks(20);
            expect(game(() -> mc().options.viewDistance) == normal, "again without going up");
        });
        // last: the world goes on as a server of its own, and the game joins it over the network
        play("AutoRelog", DonutTest::relog);
        end();
    }

    private static boolean joined() { return p() != null && mc().screen == null && Donut.online(); }

    private static void relog() throws Exception {
        String name = mc().getSession().getUsername();
        IntegratedServer server = mc().getServer();
        int port = 25931;
        server.setOnlineMode(false);
        server.setUsername("nobody"); // it stops when its owner leaves
        server.getConnection().bind(InetAddress.getLoopbackAddress(), port);
        for (int y = 19; y < 20; y++) block(0, y, 0, Blocks.STONE);
        game(() -> {
            for (Field f : Minecraft.class.getDeclaredFields()) {
                f.setAccessible(true);
                if (f.getType() == IntegratedServer.class) f.set(mc(), null);
                else if (f.getType() == boolean.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getBoolean(mc()) && mc().isIntegratedServerRunning()) {
                    f.setBoolean(mc(), false);
                    if (mc().isIntegratedServerRunning()) f.setBoolean(mc(), true);
                }
            }
            mc().world.disconnect();
            mc().setWorld(null);
            mc().openScreen(new ConnectScreen(new TitleScreen(), mc(), new ServerListEntry("test", "127.0.0.1:" + port, false)));
            return null; // a Callable, for the exceptions of the fields
        });
        until(DonutTest::joined, "the server");
        java.util.concurrent.Callable<net.minecraft.server.entity.living.player.ServerPlayerEntity> self = () -> server.getPlayerManager().get(name);
        on("AutoRelog", "Y Level", 10.0, "Rejoin Delay", 1.0);
        ticks(20);
        expect(joined(), "left without having been above the height");
        server.executeTask(() -> { self.call().networkHandler.teleport(0.5, 20, 0.5, 0, 0); return null; }).get();
        ticks(60);
        expect(joined(), "left on top");
        server.executeTask(() -> { self.call().networkHandler.teleport(3.5, Y, 0.5, 0, 0); return null; }).get();
        soon(() -> mc().screen instanceof DisconnectedScreen, "to leave");
        until(DonutTest::joined, "to come back");
        ticks(60);
        expect(joined(), "left again");
        game(() -> module("AutoRelog").setEnabled(false));
        on("PlayerAlert", "Disconnect", true);
        // the server only shows the rival, who has no real connection, to who was there before them
        game(() -> {
            var stranger = new RemoteClientPlayerEntity(mc().world, new GameProfile(UUID.randomUUID(), "Stranger"));
            stranger.setPosition(3.5, Y, 4);
            mc().world.addEntity(stranger);
        });
        soon(() -> mc().screen instanceof DisconnectedScreen, "to leave because of the player");
        expect(!module("PlayerAlert").isEnabled(), "PlayerAlert is still on");
    }

    private DonutTest() {}
}
