package dev.pitufos.client.modules.visual;

import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.team.Team;
import net.minecraft.text.Formatting;

/** A panel over every player: name and ping, then items, armor, health and distance. */
public final class Nametags extends Module {
    private static final int MAX_TAGS = 64, PAD = 4, ROW = 11, ICON = 10, GAP = 5;
    /** Closer than this a tag has its full size. */
    private static final double FULL_SIZE = 8;
    private static final int GREEN = 0xFF30D158, YELLOW = 0xFFFFD60A, RED = 0xFFFF453A, GRAY = 0xFFB4B8C4;
    private static Nametags instance;
    private final HeaderSetting hShow = add(new HeaderSetting("Show"));
    private final BoolSetting ping = add(new BoolSetting("Ping", true));
    private final BoolSetting hands = add(new BoolSetting("Held Items", true));
    private final BoolSetting armor = add(new BoolSetting("Armor", true));
    private final BoolSetting durability = add(new BoolSetting("Durability", true).desc("A bar under every worn item."));
    private final BoolSetting health = add(new BoolSetting("Health", true).desc("With absorption. 20 is ten hearts."));
    private final BoolSetting meters = add(new BoolSetting("Distance", true));
    private final BoolSetting hideVanilla = add(new BoolSetting("Hide Vanilla", true).desc("Hides the normal name of the players that have a panel."));
    private final HeaderSetting hLook = add(new HeaderSetting("Look"));
    private final NumberSetting range = add(new NumberSetting("Range", 128, 8, 512, 8).suffix("m"));
    private final NumberSetting scale = add(new NumberSetting("Scale", 1, 0.5, 2, 0.05).suffix("x"));
    private final NumberSetting minScale = add(new NumberSetting("Min Scale", 0.55, 0.2, 1, 0.05).suffix("x").desc("Smallest size of the panel of a far player."));
    private final NumberSetting background = add(new NumberSetting("Background", 45, 0, 100, 5).suffix("%"));
    private final HeaderSetting hPlayers = add(new HeaderSetting("Players"));
    private final PlayerFilter filter = new PlayerFilter();

    /** What one panel says, put together once per tick. */
    private static final class Tag {
        PlayerEntity player;
        double distance;
        String name, ping, health, meters;
        int nameColor, pingColor, healthColor, width, lower;
        final List<ItemStack> items = new ArrayList<>(5);
    }

    /** Farthest first, so near panels cover far ones. */
    private final List<Tag> tags = new ArrayList<>();
    private final float[] point = new float[2];

    public Nametags() {
        super("Nametags", "Shows name, ping, items, armor, health and distance over every player.", Category.VISUAL, "ESP");
        instance = this;
        filter.rows.forEach(this::add);
        durability.visibleWhen(() -> hands.on() || armor.on());
    }

    @Override public void onDisable() { tags.clear(); }

    /** Mixin hook: the vanilla name would be drawn over the panel. */
    public static boolean replaces(Entity entity) {
        Nametags m = instance;
        if (m == null || !m.isEnabled() || !m.hideVanilla.on()) return false;
        for (int i = 0; i < m.tags.size(); i++) if (m.tags.get(i).player == entity) return true;
        return false;
    }

    @Override public void onTick() {
        tags.clear();
        if (mc.world == null || mc.player == null) return;
        UiAtlas.prepare(); // the panels are measured here
        for (PlayerEntity p : mc.world.players) {
            double distance = Math.sqrt(EspDraw.view().dist2(p.x, p.y, p.z));
            if (distance > range.dbl() || !filter.shows(p)) continue;
            Tag tag = new Tag();
            tag.player = p;
            tag.distance = distance;
            tags.add(tag);
        }
        tags.sort(Comparator.comparingDouble((Tag tag) -> tag.distance).reversed());
        if (tags.size() > MAX_TAGS) tags.subList(0, tags.size() - MAX_TAGS).clear();
        tags.forEach(this::fill);
    }

    /** The colour of the team, which this version only keeps as a code in front of the name. */
    private static int teamColor(PlayerEntity p) {
        String codes = p.getScoreboardTeam() instanceof Team team ? TextRenderer.isolateFormatting(team.getPrefix()) : "";
        return (codes.length() < 2 ? 0xFFFFFF : mc.textRenderer.getColor(codes.charAt(1))) | 0xFF000000;
    }

    private void fill(Tag tag) {
        PlayerEntity p = tag.player;
        String real = p.getGameProfile().getName(), name = Formatting.strip(p.getDisplayName().getString());
        Friends.Friend friend = Friends.has(p) ? Friends.find(real) : null;
        if (friend != null && !friend.alias.isEmpty()) name = name.replace(real, friend.alias);
        name = NameProtect.censor(name);
        if (!UiAtlas.supports(name) || name.isBlank()) name = NameProtect.censor(real);
        tag.name = UiAtlas.supports(name) ? name : "Player";
        tag.nameColor = filter.color(p, teamColor(p));
        int upper = UiAtlas.width(tag.name, 1);
        var info = ping.on() && mc.getNetworkHandler() != null ? mc.getNetworkHandler().getOnlinePlayer(p.getUuid()) : null;
        if (info != null) {
            tag.ping = info.getPing() + "ms";
            tag.pingColor = info.getPing() < 60 ? GREEN : info.getPing() < 130 ? YELLOW : RED;
            upper += GAP + UiAtlas.width(tag.ping, 0.85f);
        }
        if (hands.on() && p.inventory.getSelectedItem() != null) tag.items.add(p.inventory.getSelectedItem());
        if (armor.on()) for (int i = 3; i >= 0; i--) if (p.inventory.getArmor(i) != null) tag.items.add(p.inventory.getArmor(i));
        int lower = tag.items.size() * (ICON + 1);
        if (health.on()) {
            float hp = p.getHealth() + p.getAbsorption(), part = hp / Math.max(1, p.getMaxHealth());
            tag.health = (int) Math.ceil(hp) + "hp";
            tag.healthColor = part > 0.6f ? GREEN : part > 0.3f ? YELLOW : RED;
            lower += (lower > 0 ? GAP : 0) + UiAtlas.width(tag.health, 0.9f);
        }
        if (meters.on()) {
            tag.meters = Math.round(tag.distance) + "m";
            lower += (lower > 0 ? GAP : 0) + UiAtlas.width(tag.meters, 0.9f);
        }
        tag.lower = lower;
        tag.width = Math.max(upper, lower) + PAD * 2;
    }

    @Override public void onRenderHud(Canvas c) {
        if (tags.isEmpty()) return;
        UiAtlas.prepare();
        for (int i = 0; i < tags.size(); i++) {
            Tag tag = tags.get(i);
            PlayerEntity p = tag.player;
            if (p.removed || !EspDraw.project(EspDraw.x(p), EspDraw.y(p) + p.height + 0.3, EspDraw.z(p), c, point)) continue;
            float size = scale.flt() * Math.max(minScale.flt(), (float) Math.min(1, FULL_SIZE / Math.max(0.1, tag.distance))), half = tag.width * size / 2;
            if (point[0] < -half || point[0] > c.width + half || point[1] < 0 || point[1] > c.height + 40 * size) continue;
            var pose = c.pose();
            pose.pushMatrix();
            pose.translate(point[0], point[1]);
            pose.scale(size, size);
            panel(c, tag);
            pose.popMatrix();
        }
    }

    /** The bottom middle of the panel is at 0, 0. */
    private void panel(Canvas c, Tag tag) {
        int w = tag.width, h = PAD * 2 + ROW + (tag.lower > 0 ? ROW + 2 : 0) - 2, left = -w / 2, top = -h;
        float alpha = background.flt() / 100;
        if (alpha > 0) {
            int edge = Colors.mulAlpha(0xFF000000, alpha * 0.5f), fill = Colors.mulAlpha(0xFF16181D, alpha);
            ClickGuiScreen.roundedSurface(c, left - 1, top - 1, w + 2, h + 2, 5, edge, edge);
            ClickGuiScreen.roundedSurface(c, left, top, w, h, 4, fill, fill);
        }
        int nameWidth = UiAtlas.width(tag.name, 1), x = -(nameWidth + (tag.ping == null ? 0 : GAP + UiAtlas.width(tag.ping, 0.85f))) / 2, y = top + PAD;
        UiAtlas.text(c, tag.name, x, y, tag.nameColor, 1);
        if (tag.ping != null) UiAtlas.text(c, tag.ping, x + nameWidth + GAP, y + 1, tag.pingColor, 0.85f);
        x = -tag.lower / 2;
        y += ROW + 1;
        for (int i = 0; i < tag.items.size(); i++, x += ICON + 1) icon(c, tag.items.get(i), x, y);
        if (!tag.items.isEmpty()) x += GAP;
        if (tag.health != null) {
            UiAtlas.text(c, tag.health, x, y + 1, tag.healthColor, 0.9f);
            x += UiAtlas.width(tag.health, 0.9f) + GAP;
        }
        if (tag.meters != null) UiAtlas.text(c, tag.meters, x, y + 1, GRAY, 0.9f);
    }

    private void icon(Canvas c, ItemStack stack, int x, int y) {
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x, y - 1);
        pose.scale(ICON / 16f, ICON / 16f);
        c.item(stack, 0, 0);
        if (durability.on() && stack.isDamaged()) {
            float left = 1 - (float) stack.getDamage() / stack.getMaxDamage();
            UiAtlas.fill(c, 1, 14, 15, 16, 0xFF000000);
            UiAtlas.fill(c, 1, 14, 1 + Math.max(1, Math.round(13 * left)), 15, Color.HSBtoRGB(Math.max(0, left) / 3, 1, 1));
        }
        if (stack.size > 1) {
            String count = Integer.toString(stack.size);
            UiAtlas.text(c, count, 17 - UiAtlas.width(count, 1.1f), 8, 0xFFFFFFFF, 1.1f);
        }
        pose.popMatrix();
    }
}
