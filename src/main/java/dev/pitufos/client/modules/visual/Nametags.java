package dev.pitufos.client.modules.visual;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.FinderPanel;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.joml.Vector3f;

/** A panel over every player: name and ping, then items, armor, health and distance. */
public final class Nametags extends Module {
    private static final int MAX_TAGS = 64, PAD = 4, ROW = 11, ICON = 10, GAP = 5, LABEL = 5;
    /** Closer than this a tag has its full size. */
    private static final double FULL_SIZE = 8;
    private static final int GREEN = 0xFF30D158, YELLOW = 0xFFFFD60A, RED = 0xFFFF453A, GRAY = 0xFFB4B8C4;
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** What the preview shows in the slots you have empty. */
    private static final Map<EquipmentSlot, Item> SAMPLE = Map.of(EquipmentSlot.MAINHAND, Items.DIAMOND_SWORD, EquipmentSlot.OFFHAND, Items.TOTEM_OF_UNDYING,
        EquipmentSlot.HEAD, Items.DIAMOND_HELMET, EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS, EquipmentSlot.FEET, Items.DIAMOND_BOOTS);
    private static Nametags instance;

    private final HeaderSetting hShow = add(new HeaderSetting("Show"));
    private final BoolSetting ping = add(new BoolSetting("Ping", true));
    private final BoolSetting hands = add(new BoolSetting("Held Items", true));
    private final BoolSetting armor = add(new BoolSetting("Armor", true));
    private final BoolSetting durability = add(new BoolSetting("Durability", true).desc("A bar under every worn item."));
    private final BoolSetting enchants = add(new BoolSetting("Enchantments", true).desc("Short names over every item: Pro4 is Protection IV, PP4 Projectile Protection IV."));
    private final BoolSetting health = add(new BoolSetting("Health", true).desc("With absorption. 20 is ten hearts."));
    private final BoolSetting meters = add(new BoolSetting("Distance", true));
    private final BoolSetting popCount = add(new BoolSetting("Totem Pops", true)
        .desc("Behind the name: how many totems the player lost since they last died. Counts while Name Tags is on."));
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
        Player player;
        double distance;
        String name, ping, health, meters;
        boolean sample;
        int nameColor, pingColor, healthColor, width, lower, labelRows;
        final List<ItemStack> items = new ArrayList<>(6);
        /** The enchantments of each of the items. */
        final List<List<String>> labels = new ArrayList<>(6);
    }

    /** Farthest first, so near panels cover far ones. */
    private final List<Tag> tags = new ArrayList<>();
    /** By UUID: the count outlives a player leaving the render distance. */
    private final Object2IntOpenHashMap<UUID> pops = new Object2IntOpenHashMap<>();
    private final Vector3f point = new Vector3f();

    public Nametags() {
        super("Nametags", "Shows name, ping, items, armor, health and distance over every player.", Category.VISUAL, "ESP");
        instance = this;
        filter.rows.forEach(this::add);
        durability.visibleWhen(() -> hands.on() || armor.on());
        enchants.visibleWhen(() -> hands.on() || armor.on());
        Layers.onRelease(Layers.Layer.WORLD, this::release);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR,
            Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "nametags"), (gui, delta) -> draw(gui));
    }

    private void release() {
        tags.clear();
        pops.clear();
    }

    @Override public void onDisable() {
        release();
        UiAtlas.releaseWorld(this);
    }

    /** The server showed {@code p} using up a totem. */
    public static void popped(Player p) { if (instance.isEnabled()) instance.pops.addTo(p.getUUID(), 1); }

    /** Mixin hook: the vanilla name would be drawn over the panel. */
    public static boolean replaces(Entity entity) {
        Nametags m = instance;
        if (m == null || !m.isEnabled() || !m.hideVanilla.on()) return false;
        for (int i = 0; i < m.tags.size(); i++) if (m.tags.get(i).player == entity) return true;
        return false;
    }

    @Override public void onTick() {
        tags.clear();
        if (mc.level == null || mc.player == null) return;
        var camera = EspDraw.cameraPos();
        for (Player p : mc.level.players()) {
            if (p.isDeadOrDying()) pops.removeInt(p.getUUID());
            double distance = Math.sqrt(p.distanceToSqr(camera));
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

    private void fill(Tag tag) {
        Player p = tag.player;
        String name = NameProtect.censor(Friends.rename(p.getDisplayName())).getString();
        if (!UiAtlas.supports(name) || name.isBlank()) name = NameProtect.censor(p.getGameProfile().name());
        if (!UiAtlas.supports(name)) name = "Player";
        int popped = popCount.on() ? pops.getInt(p.getUUID()) : 0;
        tag.name = popped == 0 ? name : name + "  -" + popped;
        tag.nameColor = filter.color(p, p.getTeamColor() | 0xFF000000);
        int upper = UiAtlas.width(tag.name, 1);

        var info = ping.on() && mc.getConnection() != null ? mc.getConnection().getPlayerInfo(p.getUUID()) : null;
        if (info != null) {
            tag.ping = info.getLatency() + "ms";
            tag.pingColor = info.getLatency() < 60 ? GREEN : info.getLatency() < 130 ? YELLOW : RED;
            upper += GAP + UiAtlas.width(tag.ping, 0.85f);
        }
        if (hands.on()) for (var slot : HANDS) item(tag, slot);
        if (armor.on()) for (var slot : ARMOR) item(tag, slot);
        int lower = tag.items.size() * (ICON + 1);
        if (health.on()) {
            float hp = p.getHealth() + p.getAbsorptionAmount(), part = hp / Math.max(1, p.getMaxHealth());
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

    private void item(Tag tag, EquipmentSlot slot) {
        ItemStack stack = tag.player.getItemBySlot(slot);
        boolean sample = tag.sample && stack.isEmpty();
        if (sample) stack = FinderPanel.icon(SAMPLE.get(slot));
        if (stack.isEmpty()) return;
        tag.items.add(stack);
        List<String> labels = new ArrayList<>();
        if (enchants.on()) {
            if (sample && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) labels.add("Pro4");
            for (var entry : stack.getEnchantments().entrySet()) labels.add(label(entry.getKey(), entry.getIntValue()));
        }
        tag.labels.add(labels);
        tag.labelRows = Math.max(tag.labelRows, labels.size());
    }

    /** One word: its first three letters. More: their initials, so Protection and Projectile Protection differ. */
    private static String label(Holder<Enchantment> enchantment, int level) {
        String[] words = enchantment.unwrapKey().map(key -> key.identifier().getPath()).orElse("?").split("_");
        StringBuilder out = new StringBuilder();
        if (words.length == 1) out.append(words[0], 0, Math.min(3, words[0].length()));
        else for (String word : words) if (!word.isEmpty()) out.append(Character.toUpperCase(word.charAt(0)));
        if (!out.isEmpty()) out.setCharAt(0, Character.toUpperCase(out.charAt(0)));
        return enchantment.value().getMaxLevel() == 1 ? out.toString() : out.append(level).toString();
    }

    private static int height(Tag tag) { return PAD * 2 + ROW + tag.labelRows * LABEL + (tag.lower > 0 ? ROW + 2 : 0) - 2; }

    private void draw(GuiGraphicsExtractor c) {
        if (!isEnabled() || mc.level == null || tags.isEmpty()) return;
        UiAtlas.prepareWorld(this);
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (int i = 0; i < tags.size(); i++) {
            Tag tag = tags.get(i);
            Player p = tag.player;
            double x = p.xOld + (p.getX() - p.xOld) * partial, y = p.yOld + (p.getY() - p.yOld) * partial, z = p.zOld + (p.getZ() - p.zOld) * partial;
            if (p.isRemoved() || !EspDraw.project(x, y + p.getBbHeight() + 0.3, z, point)) continue;
            float size = scale.flt() * Math.max(minScale.flt(), (float) Math.min(1, FULL_SIZE / Math.max(0.1, tag.distance)));
            float half = tag.width * size / 2;
            if (point.x < -half || point.x > c.guiWidth() + half || point.y < 0 || point.y > c.guiHeight() + 40 * size) continue;
            var pose = c.pose();
            pose.pushMatrix();
            pose.translate(point.x, point.y);
            pose.scale(size, size);
            panel(c, tag);
            pose.popMatrix();
        }
    }

    /** The bottom middle of the panel is at 0, 0. */
    private void panel(GuiGraphicsExtractor c, Tag tag) {
        int w = tag.width, h = height(tag), left = -w / 2, top = -h;
        float alpha = background.flt() / 100;
        if (alpha > 0) {
            int edge = Colors.mulAlpha(0xFF000000, alpha * 0.5f), fill = Colors.mulAlpha(0xFF16181D, alpha);
            ClickGuiScreen.roundedSurface(c, left - 1, top - 1, w + 2, h + 2, 5, edge, edge, 0);
            ClickGuiScreen.roundedSurface(c, left, top, w, h, 4, fill, fill, 0);
        }
        int nameWidth = UiAtlas.width(tag.name, 1), x = -(nameWidth + (tag.ping == null ? 0 : GAP + UiAtlas.width(tag.ping, 0.85f))) / 2, y = top + PAD;
        UiAtlas.text(c, tag.name, x, y, tag.nameColor, 1);
        if (tag.ping != null) UiAtlas.text(c, tag.ping, x + nameWidth + GAP, y + 1, tag.pingColor, 0.85f);
        x = -tag.lower / 2;
        y += ROW + 1 + tag.labelRows * LABEL;
        for (int i = 0; i < tag.items.size(); i++, x += ICON + 1) {
            icon(c, tag.items.get(i), x, y);
            List<String> labels = tag.labels.get(i);
            for (int l = 0; l < labels.size(); l++) {
                String label = labels.get(l);
                UiAtlas.text(c, label, x, y - 2 - (labels.size() - l) * LABEL, 0xFFFFFFFF, Math.min(0.5f, (float) ICON / UiAtlas.width(label, 1)));
            }
        }
        if (!tag.items.isEmpty()) x += GAP;
        if (tag.health != null) {
            UiAtlas.text(c, tag.health, x, y + 1, tag.healthColor, 0.9f);
            x += UiAtlas.width(tag.health, 0.9f) + GAP;
        }
        if (tag.meters != null) UiAtlas.text(c, tag.meters, x, y + 1, GRAY, 0.9f);
    }

    private void icon(GuiGraphicsExtractor c, ItemStack stack, int x, int y) {
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x, y - 1);
        pose.scale(ICON / 16f, ICON / 16f);
        c.item(stack, 0, 0);
        if (durability.on() && stack.isBarVisible()) {
            c.fill(1, 14, 15, 16, 0xFF000000);
            c.fill(1, 14, 1 + Math.max(1, stack.getBarWidth()), 15, stack.getBarColor() | 0xFF000000);
        }
        if (stack.getCount() > 1) {
            String count = Integer.toString(stack.getCount());
            UiAtlas.text(c, count, 17 - UiAtlas.width(count, 1.1f), 8, 0xFFFFFFFF, 1.1f);
        }
        pose.popMatrix();
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        if (mc.player == null) return;
        Tag tag = new Tag();
        tag.player = mc.player;
        tag.distance = 7;
        tag.sample = true;
        fill(tag);
        Preview.scene(c, x, y, w, () -> {
            int feet = y + Preview.FLOOR + 8;
            Preview.doll(c, x + w / 2, feet, 1);
            float size = Math.min(scale.flt(), Math.min((w - 8f) / tag.width, 48f / height(tag)));
            var pose = c.pose();
            pose.pushMatrix();
            pose.translate(x + w / 2f, feet - 35);
            pose.scale(size, size);
            panel(c, tag);
            pose.popMatrix();
        });
    }
}
