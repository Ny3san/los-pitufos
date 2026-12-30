package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.TargetRenderer;
import dev.pitufos.client.render.TargetSet;
import dev.pitufos.client.setting.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** A finder that marks whole chunks from what the server sends. Marks last until the world changes, or the finder takes them back. */
abstract class ChunkMarker extends Module {
    private static final int MOST = 512, MESSAGE_GAP = 40;
    private record Mark(AABB box, int type) {}

    private final Long2ObjectLinkedOpenHashMap<Mark> marks = new Long2ObjectLinkedOpenHashMap<>();
    private final TargetSet targets = new TargetSet();
    private final TargetRenderer.Style style = new TargetRenderer.Style();
    private ColorSetting[] colors;
    private int[] palette;
    private BoolSetting chat, sound, tracers, walls;
    private NumberSetting opacity, range;
    private ClientLevel level;
    private boolean dirty;
    private int quiet;
    /** Ticks since the world loaded. */
    protected int tick;

    ChunkMarker(String name, String description, String group) {
        super(name, description, Category.DRDONUT, group);
        style.outline = true;
        style.lineWidth = 2;
        Layers.onRelease(Layers.Layer.WORLD, this::release);
    }

    /** The rows every finder of this kind ends with; one colour for each type of mark. */
    final void addDisplay(ColorSetting... types) {
        add(new HeaderSetting("Alerts"));
        chat = add(new BoolSetting("Chat Notify", true).desc("Writes the coordinates of a new find in your chat."));
        sound = add(new BoolSetting("Sound", false));
        add(new HeaderSetting("Display"));
        opacity = add(new NumberSetting("Fill Opacity", 0.12, 0, 1, 0.01));
        range = add(new NumberSetting("Range", 512, 32, 1024, 16).suffix("m"));
        walls = add(new BoolSetting("Through Walls", true));
        add(new HeaderSetting("Lines"));
        tracers = add(new BoolSetting("Tracers", false));
        add(new HeaderSetting("Colors"));
        for (ColorSetting color : types) add(color);
        colors = types;
        palette = new int[types.length * 4];
    }

    static long key(int cx, int cz) { return (long) cx << 32 | cz & 0xFFFFFFFFL; }
    static int x(long key) { return (int) (key >> 32); }
    static int z(long key) { return (int) key; }

    final boolean marked(int cx, int cz) { return marks.containsKey(key(cx, cz)); }

    /** Marks a chunk between two heights. The first time it tells the player, with {@code why}. */
    final void mark(int cx, int cz, int minY, int maxY, int type, String why) {
        Mark mark = new Mark(BaseClues.chunkBox(cx, cz, minY, maxY), type), old = marks.putAndMoveToLast(key(cx, cz), mark);
        if (mark.equals(old)) return;
        dirty = true;
        if (marks.size() > MOST) marks.removeFirst();
        if (old != null || tick < quiet) return; // many at once: one message
        quiet = tick + MESSAGE_GAP;
        if (chat.on()) Donut.say("§d" + displayName + "§f: " + why + " at §a" + ((cx << 4) + 8) + " " + ((cz << 4) + 8));
        if (sound.on()) Donut.sound(SoundEvents.EXPERIENCE_ORB_PICKUP);
    }

    final void unmark(int cx, int cz) { dirty |= marks.remove(key(cx, cz)) != null; }

    /** Chunks between {@code who} and (cx, cz), the longer way of the two. */
    static int away(Entity who, int cx, int cz) {
        return Math.max(Math.abs(cx - (who.getBlockX() >> 4)), Math.abs(cz - (who.getBlockZ() >> 4)));
    }

    /** The world is new: forget everything about the last one. */
    protected void reset() {}

    private void release() {
        marks.clear();
        targets.release();
        level = null;
        tick = quiet = 0;
        reset();
    }

    @Override public void onEnable() { release(); }
    @Override public void onDisable() { release(); }

    @Override public void onTick() {
        if (mc.level == null || mc.player == null) return;
        if (mc.level != level) {
            if (level != null) release();
            level = mc.level;
        }
        tick++;
        if (!dirty) return;
        dirty = false;
        targets.clear();
        for (Mark mark : marks.values()) targets.add(mark.box, mark.type, 0);
    }

    @Override public void onRender3d(LevelRenderContext ctx) {
        if (targets.size() == 0 || mc.player == null) return;
        for (int i = 0; i < colors.length; i++) {
            int color = colors[i].argb();
            palette[i * 4] = palette[i * 4 + 2] = color;
            palette[i * 4 + 1] = Colors.mulAlpha(color, opacity.flt());
            palette[i * 4 + 3] = TargetRenderer.ENABLED;
        }
        style.fill = opacity.dbl() > 0;
        style.walls = walls.on();
        style.tracer = tracers.on();
        style.range = range.dbl();
        TargetRenderer.draw(ctx, targets, palette, style);
    }

    /** Which chunks of the map in the preview are marked: column, row. */
    private static final int[] SAMPLE = {1, 0, 2, 3, 5, 1, 8, 2, 7, 3};

    /** A map of the chunks around you. */
    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, "map", x, y, w, () -> {
            int cell = 18, columns = w / cell + 1, left = x + (w - columns * cell) / 2, top = y + 10;
            for (int i = 0; i < columns * 4; i++) {
                int cx = left + i % columns * cell, cy = top + i / columns * cell;
                c.fill(cx, cy, cx + cell - 1, cy + cell - 1, 0x30FFFFFF);
            }
            int middle = x + w / 2, here = top + 2 * cell;
            for (int i = 0; i < SAMPLE.length; i += 2) {
                int color = colors[i / 2 % colors.length].argb(), cx = left + SAMPLE[i] * cell, cy = top + SAMPLE[i + 1] * cell, end = cell - 1;
                c.fill(cx, cy, cx + end, cy + end, Colors.mulAlpha(color, opacity.flt()));
                Preview.line(c, cx, cy, cx + end, cy, color, style.lineWidth);
                Preview.line(c, cx, cy + end, cx + end, cy + end, color, style.lineWidth);
                Preview.line(c, cx, cy, cx, cy + end, color, style.lineWidth);
                Preview.line(c, cx + end, cy, cx + end, cy + end, color, style.lineWidth);
                if (tracers.on()) Preview.line(c, middle, here, cx + end / 2f, cy + end / 2f, color, 1.5f);
            }
            Preview.crosshair(c, middle, here);
        });
    }
}
