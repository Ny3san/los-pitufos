package dev.pitufos.client.modules.misc;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

public final class AntiBot extends Module {
    private static final Pattern ORDINARY = Pattern.compile("\\w");
    private static final Vec3d MOVED = new Vec3d(0, 0, 0);
    private static AntiBot instance;
    private final BoolSetting auto = add(new BoolSetting("Auto Set", true)
            .desc("Uses Hypixel on hypixel.net, AAC for an AAC server brand, otherwise Packet."));
    private final ModeSetting mode = add(new ModeSetting("Mode", "Packet", "AAC", "Hypixel", "Packet")
            .desc("Packet checks removed profiles. AAC and Hypixel also check hidden players for NPC traits."));
    private final BoolSetting names = add(new BoolSetting("Odd Names", true).desc("A name without a single letter, number or _ is a bot."));
    private final BoolSetting still = add(new BoolSetting("Never Moved", false).desc("Who has not gone a block since you first saw them is a bot. Also hides players who stand still."));
    private final BoolSetting ids = add(new BoolSetting("Fake UUID", false).desc("The kind of id that servers give their NPCs, also when the player is in the tab list."));
    private final BoolSetting asleep = add(new BoolSetting("Sleeping", false).desc("Players in a bed are bots."));
    private final NumberSetting age = add(new NumberSetting("Min Age", 0, 0, 10000, 250).whole().suffix(" ms").desc("Who appeared less than this ago counts as a bot."));

    /** Where a player was first seen, until they have moved. */
    private final Map<PlayerEntity, Vec3d> first = new WeakHashMap<>();

    private String address, brand;
    private String automatic = "Packet";

    public AntiBot() {
        super("AntiBot", "Filters suspected bots across ESP, combat and player alerts.", Category.MISC, "Players");
        mode.visibleWhen(() -> !auto.on());
        instance = this;
    }

    @Override public void onDisable() { first.clear(); }

    @Override public void onTick() {
        if (mc.world != null && still.on()) for (PlayerEntity player : mc.world.players) {
            Vec3d at = first.computeIfAbsent(player, p -> new Vec3d(p.x, p.y, p.z));
            if (at != MOVED && at.squaredDistanceTo(new Vec3d(player.x, player.y, player.z)) >= 1) first.put(player, MOVED);
        }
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
        if (filter == null || !filter.isEnabled() || player == mc.player) return false;
        if (player.ticks < filter.age.intValue() / 50 || filter.asleep.on() && player.isSleeping() || filter.ids.on() && player.getUuid().version() == 2
            || filter.names.on() && !ORDINARY.matcher(player.getGameProfile().getName()).find()
            || filter.still.on() && filter.first.get(player) != MOVED) return true;
        if (player.ticks < 60) return false;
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
