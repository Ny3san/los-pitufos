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
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;

/** Small things the DonutSMP modules share. */
final class Donut {
    static final String WEBHOOK = "https://discord.com/api/webhooks/";
    private static final Minecraft mc = Minecraft.getInstance();

    private Donut() {}

    static void say(String text) {
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§b[Los Pitufos] §f" + text));
    }

    static void sound(SoundEvent sound) { mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1f)); }

    /** What the server wrote, as {@link DonutText#plain}; null for other packets. */
    static String line(Packet<?> packet) {
        Component text = switch (packet) {
            case ClientboundSystemChatPacket p -> p.content();
            case ClientboundDisguisedChatPacket p -> p.message();
            case ClientboundPlayerChatPacket p -> Component.literal(p.body().content());
            default -> null;
        };
        return text == null ? null : DonutText.plain(text);
    }

    /** The names typed into a setting, in lower case. */
    static Set<String> names(TextSetting setting) {
        Set<String> out = new LinkedHashSet<>();
        for (String name : setting.get().toLowerCase(Locale.ROOT).split("[,;\\s]+")) if (!name.isEmpty()) out.add(name);
        return out;
    }

    static boolean stranger(Player other) {
        return other != mc.player && !AntiBot.isBot(other) && !Friends.has(other);
    }

    static boolean online() { return mc.getConnection() != null && mc.getCurrentServer() != null && !mc.isLocalServer(); }

    static ServerData leave(String reason) {
        ServerData server = mc.getCurrentServer();
        if (mc.getConnection() != null) mc.getConnection().getConnection().disconnect(Component.literal(reason));
        return server;
    }

    static TextSetting webhookSetting() {
        return new TextSetting("Discord Webhook", 200).desc("Optional: also sends the alert to your Discord channel");
    }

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
