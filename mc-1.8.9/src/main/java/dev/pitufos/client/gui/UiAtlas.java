package dev.pitufos.client.gui;

import dev.pitufos.client.PitufosClient;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.DynamicTexture;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

/** Rasterize the small sans-serif labels and icons once, without changing the game's font. */
public final class UiAtlas {
    static final Identifier ID = new Identifier(PitufosClient.MOD_ID, "dynamic/menu");
    static final int CELL = 24, SIZE = CELL * 16, LARGE = 64, HEIGHT = SIZE + SIZE / 2 + LARGE;
    /** Drawn a second time at {@link #LARGE} pixels, for the petals of the second menu. */
    static final Icons[] LARGE_ICONS = {Icons.MOVEMENT, Icons.WIDGETS, Icons.SWORDS, Icons.DRDONUT, Icons.BLOSSOM};
    static final float[] advances = new float[256];
    private static boolean ready;

    static void release() {
        if (ready) Minecraft.getInstance().getTextureManager().close(ID);
        ready = false;
    }

    /** Before the first text or shape of a frame, and before {@link #width}. */
    public static void prepare() {
        if (ready) return;
        BufferedImage sheet = new BufferedImage(SIZE, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(Color.WHITE);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 17);
        g.setFont(font);
        for (int i = 0; i < Icons.values().length + LARGE_ICONS.length; i++) {
            int large = i - Icons.values().length;
            Icons icon = large < 0 ? Icons.values()[i] : LARGE_ICONS[large];
            Graphics2D tile = (Graphics2D) (large < 0 ? g.create(i % 16 * CELL, i / 16 * CELL, CELL, CELL) : g.create(large * LARGE, HEIGHT - LARGE, LARGE, LARGE));
            if (large >= 0) tile.scale((double) LARGE / CELL, (double) LARGE / CELL);
            icon.paint(tile);
            tile.dispose();
        }
        for (int i = 32; i < advances.length; i++) {
            String s = Character.toString(i);
            advances[i] = (float) font.getStringBounds(s, g.getFontRenderContext()).getWidth() + 0.25f;
            g.drawString(s, i % 16 * CELL + 3, i / 16 * CELL + 17);
        }
        // Prefilter a half-size copy. Sampling the full sheet directly loses thin strokes at 1x.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(sheet, 0, SIZE, SIZE / 2, SIZE + SIZE / 2, 0, 0, SIZE, SIZE, null);
        g.dispose();
        var textures = Minecraft.getInstance().getTextureManager();
        textures.register(ID, new DynamicTexture(sheet));
        textures.bind(ID);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        ready = true;
    }

    public static boolean supports(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch < 32 || ch >= advances.length) return false;
        }
        return true;
    }

    private static int glyph(char ch) {
        return ch >= 32 && ch < advances.length ? ch : '?';
    }

    public static String fit(String text, int maxWidth, float scale) {
        if (width(text, scale) <= maxWidth) return text;
        float pen = advances['.'] * 3;
        if (Math.round(pen * scale / 2) > maxWidth) return "";
        int end = 0;
        while (end < text.length()) {
            pen += advances[glyph(text.charAt(end))];
            if (Math.round(pen * scale / 2) > maxWidth) break;
            end++;
        }
        return text.substring(0, end) + "...";
    }

    public static int width(String s, float scale) {
        float width = 0;
        for (int i = 0; i < s.length(); i++) width += advances[glyph(s.charAt(i))];
        return Math.round(width * scale / 2);
    }

    public static void text(Canvas c, String s, int x, int y, int color, float scale) {
        float half = scale / 2, size = CELL * half, pen = 0;
        int cell = cell(c, size);
        for (int i = 0; i < s.length(); i++) {
            int ch = glyph(s.charAt(i));
            if (ch != ' ') MenuBatch.sprite(x + (Math.round(pen) - 3) * half, y - 4 * half, size, size, ch % 16 * cell, row(ch, cell), cell, color);
            pen += advances[ch];
        }
    }

    public static void sprite(Canvas c, int index, int x, int y, int size, int color) {
        int cell = cell(c, size), u = index % 16 * cell, v = row(index, cell);
        MenuBatch.sprite(x, y, size, size, u, v, cell, color);
    }

    /** Which of the two sizes of the sheet suits this many gui pixels. */
    private static int cell(Canvas c, float size) {
        return size * c.pose().m00 * c.scale < 16 ? CELL / 2 : CELL;
    }

    private static int row(int index, int cell) { return index / 16 * cell + (cell == CELL ? 0 : SIZE); }

    public static void fill(Canvas c, int x1, int y1, int x2, int y2, int color) { gradient(c, x1, y1, x2, y2, color, color); }

    static void gradient(Canvas c, int x1, int y1, int x2, int y2, int top, int bottom) {
        MenuBatch.fill(x1, y1, x2, y2, top, bottom);
    }

    private UiAtlas() {}
}
