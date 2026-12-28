package dev.pitufos.client.modules.DrDonut;

import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.misc.AntiBot;
import dev.pitufos.client.setting.TextSetting;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.client.sound.instance.SimpleSoundInstance;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.resource.Identifier;
import net.minecraft.text.LiteralText;

/** Small things the modules of this category share. */
final class Donut {
    static final String WEBHOOK = "https://discord.com/api/webhooks/";
    /** The small capitals many servers write with. */
    static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘʀꜱѕᴛᴜᴠᴡʏᴢ", PLAIN = "abcdefghijklmnoprsstuvwyz";
    private static final Minecraft mc = Minecraft.getInstance();

    private Donut() {}

    static void say(String text) { if (mc.player != null) mc.player.sendMessage(new LiteralText("§b[Los Pitufos] §f" + text)); }

    static void sound(String sound) { mc.getSoundManager().play(SimpleSoundInstance.of(new Identifier(sound), 1f)); }

    /** Lower case with normal letters. Every character keeps its place. */
    static String letters(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            int at = SMALL.indexOf(text.charAt(i));
            out.append(at < 0 ? Character.toLowerCase(text.charAt(i)) : PLAIN.charAt(at));
        }
        return out.toString();
    }

    /** Only letters and digits, to compare names. */
    static String key(String raw) { return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    /** The names typed into a setting, in lower case. */
    static Set<String> names(TextSetting setting) {
        Set<String> out = new LinkedHashSet<>();
        for (String name : setting.get().toLowerCase(Locale.ROOT).split("[,;\\s]+")) if (!name.isEmpty()) out.add(name);
        return out;
    }

    static boolean stranger(PlayerEntity other) { return other != mc.player && !AntiBot.isBot(other) && !Friends.has(other); }

    static boolean online() { return mc.getNetworkHandler() != null && mc.getCurrentServerEntry() != null && !mc.isIntegratedServerRunning(); }

    static ServerListEntry leave(String reason) {
        ServerListEntry server = mc.getCurrentServerEntry();
        if (mc.getNetworkHandler() != null) mc.getNetworkHandler().getConnection().disconnect(new LiteralText(reason));
        return server;
    }

    static TextSetting webhookSetting() { return new TextSetting("Discord Webhook", 200).desc("Optional: also sends the alert to your Discord channel"); }

    static void webhook(TextSetting url, String text) {
        String to = url.get().strip();
        if (!to.startsWith(WEBHOOK)) return;
        JsonObject body = new JsonObject();
        body.addProperty("content", text);
        try {
            HttpClient.newHttpClient().sendAsync(HttpRequest.newBuilder(URI.create(to)).timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                HttpResponse.BodyHandlers.discarding())
                // the address is a secret: keep it out of the log
                .exceptionally(e -> { PitufosClient.LOGGER.warn("Discord webhook failed: {}", e.getClass().getSimpleName()); return null; });
        } catch (IllegalArgumentException e) {
            say("The Discord webhook address is not valid.");
        }
    }
}
