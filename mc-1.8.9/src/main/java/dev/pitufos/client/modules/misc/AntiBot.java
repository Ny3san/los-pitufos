package dev.pitufos.client.modules.misc;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;

import java.util.Locale;
import java.util.Objects;
import net.minecraft.entity.living.player.PlayerEntity;

public final class AntiBot extends Module {
    private static AntiBot instance;
    private final BoolSetting auto = add(new BoolSetting("Auto Set", true)
            .desc("Uses Hypixel on hypixel.net, AAC for an AAC server brand, otherwise Packet."));
    private final ModeSetting mode = add(new ModeSetting("Mode", "Packet", "AAC", "Hypixel", "Packet")
            .desc("Packet checks removed profiles. AAC and Hypixel also check hidden players for NPC traits."));
    private String address, brand;
    private String automatic = "Packet";

    public AntiBot() {
        super("AntiBot", "Filters suspected bots across ESP, combat and player alerts.", Category.MISC, "Players");
        mode.visibleWhen(() -> !auto.on());
        instance = this;
    }

    @Override public void onTick() {
        var server = mc.getCurrentServerEntry();
        String ip = server == null ? null : server.ip;
        String currentBrand = mc.player == null ? null : mc.player.getServerBrand();
        if (Objects.equals(ip, address) && Objects.equals(currentBrand, brand)) return;
        address = ip;
        brand = currentBrand;
        String host = ip == null ? "" : ip.replaceFirst(":\\d+$", "");
        automatic = detect(host, brand);
    }

    private static String detect(String host, String brand) {
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.equals("hypixel.net") || host.endsWith(".hypixel.net")) return "Hypixel";
        if (brand != null && brand.matches("(?i).*\\bAAC\\b.*")) return "AAC";
        return "Packet";
    }

    public static boolean isBot(PlayerEntity player) {
        AntiBot filter = instance;
        if (filter == null || !filter.isEnabled() || player == mc.player || player.ticks < 60) return false;
        var connection = mc.getNetworkHandler();
        if (connection == null || connection.getOnlinePlayer(player.getUuid()) != null) return false;
        // Servers can hide real players from Tab or remove their profile after spawn.
        String name = player.getGameProfile().getName();
        if (name.isBlank() || name.indexOf('\u00a7') >= 0) return true;
        return switch (filter.auto.on() ? filter.automatic : filter.mode.get()) {
            case "Hypixel" -> player.getUuid().version() == 2;
            case "AAC" -> player.isInvisible() && floats(player);
            default -> false;
        };
    }

    /** Stands still in the air. This version has no flag for a player without gravity. */
    private static boolean floats(PlayerEntity player) {
        return player.vehicle == null && player.y == player.lastY && mc.world.getCollisions(player, player.getShape().moved(0, -0.5, 0)).isEmpty();
    }
}
