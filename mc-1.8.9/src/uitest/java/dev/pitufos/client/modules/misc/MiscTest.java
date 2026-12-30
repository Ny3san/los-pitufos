package dev.pitufos.client.modules.misc;

import static dev.pitufos.client.gui.MenuTest.*;
import static dev.pitufos.client.modules.combat.CombatTest.*;

import com.mojang.authlib.GameProfile;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.gui.PitufosV2Screen;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.client.entity.living.player.RemoteClientPlayerEntity;
import net.minecraft.client.gui.ChatMessage;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import org.lwjgl.input.Keyboard;

/** Plays the misc modules in a real world and reads what is on the screen. PITUFOS_ONLY takes the same names as in CombatTest. */
public final class MiscTest {
    /** The chat as it is drawn, without colours; {@code raw} with them. */
    @SuppressWarnings("unchecked")
    private static String chat(boolean raw) throws Exception {
        // the last of its lists; by position, because the finished jar has other names
        var field = java.util.Arrays.stream(ChatGui.class.getDeclaredFields()).filter(f -> f.getType() == List.class).reduce((x, y) -> y).orElseThrow();
        field.setAccessible(true);
        String all = game(() -> ((List<ChatMessage>) field.get(mc().gui.getChat())).stream().map(m -> m.getText().getFormattedString()).collect(Collectors.joining("\n")));
        return raw ? all : Formatting.strip(all);
    }

    private static String tab(String name) throws Exception {
        return Formatting.strip(game(() -> mc().gui.getPlayerTabOverlay().getDisplayName(mc().getNetworkHandler().getOnlinePlayer(name))));
    }

    private static void has(String text, String part) { expect(text.contains(part), "no \"" + part + "\" in: " + text); }
    private static void hasNot(String text, String part) { expect(!text.contains(part), "\"" + part + "\" in: " + text); }

    private static RemoteClientPlayerEntity stranger(UUID id, String name) {
        var player = new RemoteClientPlayerEntity(mc().world, new GameProfile(id, name));
        player.ticks = 100;
        return player;
    }

    private static int thrown() throws Exception {
        server(() -> { dev.pitufos.client.modules.combat.CombatTest.me.inventory.items[0] = null; });
        give(0, Items.SNOWBALL, 16, 0);
        look(0, -60);
        hold(mc().options.useKey, true);
        ticks(12);
        hold(mc().options.useKey, false);
        ticks(4);
        return 16 - game(() -> p().inventory.getItem(0) == null ? 0 : p().inventory.getItem(0).size);
    }

    public static void run() throws Exception {
        start();
        String me = mc().getSession().getUsername();
        play("AntiBot", () -> {
            UUID npc = new UUID(0x2000L, 1), real = UUID.randomUUID();
            var hypixel = game(() -> stranger(npc, "Shopkeeper"));
            var hidden = game(() -> stranger(real, "Vanished"));
            var named = game(() -> stranger(real, "\u00A7cNPC"));
            expect(!AntiBot.isBot(named), "filtered while off");
            var bot = on("AntiBot", "Auto Set", false, "Mode", "Hypixel");
            expect(AntiBot.isBot(hypixel) && AntiBot.isBot(named) && !AntiBot.isBot(hidden), "Hypixel");
            on("AntiBot", "Mode", "Packet");
            expect(!AntiBot.isBot(hypixel) && AntiBot.isBot(named) && !AntiBot.isBot(hidden), "Packet");
            on("AntiBot", "Mode", "AAC");
            game(() -> {
                hidden.setPosition(0.5, Y + 3, 5);
                hidden.lastY = hidden.y;
                hidden.setInvisible(true);
            });
            expect(game(() -> AntiBot.isBot(hidden)), "AAC: floating and invisible");
            game(() -> { hidden.setPosition(0.5, Y, 5); hidden.lastY = hidden.y; });
            expect(!game(() -> AntiBot.isBot(hidden)), "AAC: on the ground");
            expect(!AntiBot.isBot(mc().world.getPlayer("Rival")), "a listed player is no bot");
            expect(bot.isEnabled(), "switched off");
        });
        play("FastUse", () -> {
            int slow = thrown();
            on("Fast Use");
            int fast = thrown();
            on("Fast Use", "Items", false);
            int blocks = thrown();
            on("Fast Use", "Items", true, "Variance", 150.0);
            var pauses = java.util.stream.IntStream.range(0, 200).map(n -> FastUse.delay(4)).summaryStatistics();
            expect(pauses.getMin() == 1 && pauses.getMax() == 4, "with Variance " + pauses);
            expect(slow >= 2 && slow <= 5 && fast >= slow * 2 && blocks <= 5, "thrown: " + slow + " without, " + fast + " with, " + blocks + " only for blocks");
        });
        play("CommandMacro", () -> {
            on("Command Macro", "Command 1", "macro\u00A7 works", "Key 1", Keyboard.KEY_K);
            game(() -> PitufosClient.pressed(Keyboard.KEY_K));
            ticks(6);
            has(chat(false), "<" + me + "> macro works");
            game(() -> module("Command Macro").setEnabled(false));
            game(() -> { mc().gui.getChat().clear(); PitufosClient.pressed(Keyboard.KEY_K); });
            ticks(6);
            hasNot(chat(false), "macro works");
        });
        play("NameProtect", () -> {
            game(() -> mc().gui.getChat().clear());
            command("tellraw @a [{\"text\":\"Rival hits \"},{\"text\":\"" + me + "\",\"insertion\":\"" + me + "\"},{\"text\":\" and " + me + "x\"}]");
            ticks(4);
            has(chat(false), "Rival hits " + me);
            on("Name Protect");
            has(chat(false), "Rival hits You and " + me + "x");
            has(tab(me), "You");
            has(tab("Rival"), "Rival");
            on("Name Protect", "Others", "Numbered");
            ticks(3);
            has(chat(false), "Player 1 hits You");
            has(tab("Rival"), "Player 1");
            on("Name Protect", "Exclude Friends", true);
            game(() -> dev.pitufos.client.config.Friends.addAndSave("Rival"));
            ticks(3);
            has(tab("Rival"), "Rival");
            game(() -> dev.pitufos.client.config.Friends.removeAndSave("Rival"));
            ticks(3);
            has(tab("Rival"), "Player 1");
            String split = me.charAt(0) + "\u00A7a" + me.substring(1);
            expect(NameProtect.censor("\u00A7c" + split + "\u00A7r 5").equals("\u00A7cYou\u00A7r 5"), "split by a colour: " + NameProtect.censor("\u00A7c" + split + "\u00A7r 5"));
            on("Nametags");
            picture("misc-name-protect");
            game(() -> module("Name Protect").setEnabled(false));
            has(chat(false), "Rival hits " + me);
        });
        play("FakeRole", () -> {
            game(() -> mc().gui.getChat().clear());
            for (String line : List.of("teams add t_vip", "teams add t_admin", "objectives add info dummy Server", "objectives setdisplay sidebar info",
                "players set Coins info 8", "players set " + me + " info 7", "teams add t_rank", "teams join t_rank Rank:", "players set Rank: info 9",
                "teams join t_vip " + me, "teams join t_admin Rival")) command("scoreboard " + line);
            server(() -> {
                var board = dev.pitufos.client.modules.combat.CombatTest.me.world.getScoreboard();
                board.getTeam("t_vip").setPrefix("\u00A7a[VIP] ");
                board.getTeam("t_admin").setPrefix("\u00A7c[Admin] ");
                board.getTeam("t_rank").setSuffix(" \u00A7aVIP");
            });
            command("tellraw @a [{\"text\":\"[Helper] \",\"color\":\"aqua\"},{\"text\":\"Rival: hello " + me + "\"}]");
            command("tellraw @a [{\"text\":\"[VIP] \",\"color\":\"green\"},{\"text\":\"" + me + "\",\"insertion\":\"" + me + "\"},{\"text\":\": good evening\"}]");
            ticks(6);
            has(tab(me), "[VIP] " + me);
            var role = on("FakeRole");
            ticks(25);
            has(tab(me), "[Admin] " + me);
            hasNot(tab(me), "VIP");
            has(tab("Rival"), "[Admin] Rival");
            has(chat(false), "[Admin] " + me + ": good evening");
            has(chat(true), "\u00A7c");
            String rank = Formatting.strip(FakeRole.show(FakeRole.Place.SCOREBOARD, "Rank:\u00A7r \u00A7aVIP"));
            expect(rank.equals("Rank: [Admin]") || rank.equals("Rank: Admin"), "sidebar: " + rank);
            expect(FakeRole.show(FakeRole.Place.SCOREBOARD, "Coins").equals("Coins"), "another line changed");
            String floating = game(() -> FakeRole.tag(new ArmorStandEntity(mc().world, 0, Y, 0), "Top 1: " + me));
            has(Formatting.strip(floating), "Top 1: [Admin] " + me);
            game(() -> { mc().options.perspective = 2; });
            game(() -> net.minecraft.client.options.KeyBinding.set(mc().options.playerListKey.getKeyCode(), true));
            picture("misc-role-f5");
            expect(game(FakeRole::ownTag), "no tag in F5");
            game(() -> net.minecraft.client.options.KeyBinding.set(mc().options.playerListKey.getKeyCode(), false));
            game(() -> { mc().options.perspective = 0; });
            expect(!game(FakeRole::ownTag), "a tag in first person");

            // the list in the menu
            game(() -> mc().openScreen(new PitufosV2Screen()));
            openCard(role);
            picture("misc-role-menu");
            game(() -> { ((FakeRole) role).filterRoles("help"); role.previewClick(5, 30, 200); });
            has(tab(me), "[Helper] " + me);
            game(() -> { ((FakeRole) role).filterRoles(""); mc().openScreen(null); });
            on("FakeRole", "CustomRole", "Boss");
            ticks(3);
            has(tab(me), "Boss");
            on("Name Protect");
            has(tab(me), "Boss You");
            game(() -> role.setEnabled(false));
            game(() -> module("Name Protect").setEnabled(false));
            has(tab(me), "[VIP] " + me);
            has(chat(false), "[VIP] " + me + ": good evening");
            command("scoreboard objectives remove info");
            for (String team : List.of("t_vip", "t_admin", "t_rank")) command("scoreboard teams remove " + team);
        });
        end();
    }

    private MiscTest() {}
}
