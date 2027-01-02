package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** A small map of DonutSMP's 9x9 regions with the player on it. */
public final class RegionMap extends Module {
    static final int SIDE = 9, SIZE = 50_000, EDGE = 225_000;
    private static final String[] AREAS = {"EU Central", "EU West", "NA East", "NA West", "Asia", "Oceania"};
    private static final int[] COLORS = {0xFF4E9BE6, 0xFF6F7BF7, 0xFF4CC38A, 0xFFE3B341, 0xFFE5696B, 0xFFB37FEB};
    /** Region number and area of each cell, from north-west to south-east. */
    private static final int[] CELLS = {
        82,5, 100,3, 101,3, 102,3, 103,2, 104,2, 105,2, 106,2, 91,2,
        83,5, 44,3, 75,3, 42,3, 41,2, 40,2, 39,2, 38,2, 92,2,
        84,5, 45,3, 14,3, 13,3, 12,2, 11,2, 10,2, 37,2, 93,2,
        85,5, 46,5, 74,5, 3,3, 2,2, 1,2, 25,2, 36,2, 94,2,
        86,4, 47,4, 72,4, 71,4, 5,2, 4,2, 24,2, 35,2, 95,2,
        87,4, 51,1, 17,1, 9,0, 8,0, 7,0, 23,0, 34,0, 96,2,
        88,4, 54,1, 18,1, 61,0, 62,0, 21,0, 22,0, 33,0, 97,0,
        89,0, 26,1, 27,0, 28,0, 29,0, 30,0, 59,0, 32,0, 98,0,
        90,0, 107,1, 108,1, 109,1, 110,1, 111,1, 112,1, 113,1, 99,0};

    private final NumberSetting cell = add(new NumberSetting("Cell Size", 13, 6, 30, 1).whole().suffix(" px"));
    private final NumberSetting opacity = add(new NumberSetting("Opacity", 75, 10, 100, 5).whole().suffix("%"));
    private final BoolSetting numbers = add(new BoolSetting("Region Numbers", true));
    private final BoolSetting legend = add(new BoolSetting("Region Name", true).desc("Writes the region you are in below the map."));
    private final BoolSetting coordinates = add(new BoolSetting("Coordinates", false));
    private final NumberSetting left = add(new NumberSetting("Position X", 99, 0, 100, 1).suffix("%"));
    private final NumberSetting top = add(new NumberSetting("Position Y", 1, 0, 100, 1).suffix("%"));

    public RegionMap() {
        super("RegionMap", "Map of the DonutSMP regions with your place on it.", Category.DRDONUT, "Map");
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
            Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "region_map"), (gui, delta) -> draw(gui));
    }

    @Override public void onDisable() { UiAtlas.releaseWorld(this); }

    /** The cell of a place in the world; -1 outside of the map. */
    public static int cell(double x, double z) {
        int column = (int) Math.floor((x + EDGE) / SIZE), row = (int) Math.floor((z + EDGE) / SIZE);
        return column < 0 || row < 0 || column >= SIDE || row >= SIDE ? -1 : row * SIDE + column;
    }

    public static String name(int cell) { return cell < 0 ? "Outside" : CELLS[cell * 2] + " · " + AREAS[CELLS[cell * 2 + 1]]; }

    private void draw(GuiGraphicsExtractor g) {
        if (!isEnabled() || mc.player == null || mc.gui.screen() != null) return;
        UiAtlas.prepareWorld(this);
        paint(g, Math.round((g.guiWidth() - SIDE * cell.intValue() - 8) * left.flt() / 100) + 4, Math.round((g.guiHeight() - height()) * top.flt() / 100) + 4);
    }

    private int height() { return SIDE * cell.intValue() + 8 + (legend.on() ? 10 : 0) + (coordinates.on() ? 10 : 0); }

    private void paint(GuiGraphicsExtractor g, int x, int y) {
        int size = cell.intValue(), map = SIDE * size, here = cell(mc.player.getX(), mc.player.getZ()), w = map + 8, h = height();
        int alpha = opacity.intValue() * 255 / 100;
        ClickGuiScreen.roundedSurface(g, x - 4, y - 4, w, h, 5, Colors.alpha(0x101420, alpha * 3 / 4), Colors.alpha(0x101420, alpha * 3 / 4), 0);
        float scale = Math.min(1, size / 16f);
        for (int i = 0; i < SIDE * SIDE; i++) {
            int cx = x + i % SIDE * size, cy = y + i / SIDE * size;
            g.fill(cx, cy, cx + size - 1, cy + size - 1, Colors.alpha(COLORS[CELLS[i * 2 + 1]], i == here ? 255 : alpha * 2 / 3));
            if (!numbers.on() || size < 10) continue;
            String number = Integer.toString(CELLS[i * 2]);
            UiAtlas.text(g, number, cx + (size - UiAtlas.width(number, scale)) / 2, cy + Math.round((size - 8 * scale) / 2), 0xE0FFFFFF, scale);
        }
        double px = Math.clamp((mc.player.getX() + EDGE) / SIZE, 0, SIDE) * size, py = Math.clamp((mc.player.getZ() + EDGE) / SIZE, 0, SIDE) * size;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x + (float) px, y + (float) py);
        pose.rotate((float) Math.toRadians(mc.player.getYRot() + 180));
        // an arrow of rows that get wider
        for (int i = 0; i < 6; i++) g.fill(-i / 2 - 1, i - 4, i / 2 + 1, i - 3, i == 5 ? 0xFF101420 : 0xFFFFFFFF);
        pose.popMatrix();
        int row = y + map + 2;
        if (legend.on()) {
            UiAtlas.text(g, "Region " + name(here), x, row, 0xFFF2F5FF, 1);
            row += 10;
        }
        if (coordinates.on()) UiAtlas.text(g, "X " + mc.player.getBlockX() + "  Z " + mc.player.getBlockZ(), x, row, 0xFFBBC4DA, 1);
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        if (mc.player != null) Preview.scene(c, x, y, w, () -> {
            int wide = SIDE * cell.intValue() + 8, high = height();
            float size = Math.min(1, Math.min((w - 6f) / wide, (2f * Preview.MIDDLE - 6) / high));
            var pose = c.pose();
            pose.pushMatrix();
            pose.translate(x + (w - wide * size) * left.flt() / 100, y + (2 * Preview.MIDDLE - high * size) * top.flt() / 100);
            pose.scale(size, size);
            paint(c, 4, 4);
            pose.popMatrix();
        });
    }
}
