package dev.pitufos.client.gui;

import dev.pitufos.client.render.Colors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.opengl.GL11;

/**
 * Everything the menu draws from {@link UiAtlas} (glyphs, icons, rounded surfaces, fills) goes to the game in one piece.
 * Whatever draws something else calls {@link #flush} first, which keeps the order.
 */
final class MenuBatch {
    static final int PETAL = 0, HEXAGON = 1, RECTANGLE = 2;
    // the middle of the disc is solid white
    private static final float DISC_U = Icons.DISC.ordinal() * UiAtlas.CELL, WHITE_U = (DISC_U + UiAtlas.CELL / 2f) / UiAtlas.SIZE,
        WHITE_V = UiAtlas.CELL / 2f / UiAtlas.HEIGHT;
    private static final MenuGeometry geometry = new MenuGeometry(WHITE_U, WHITE_V);

    private static Canvas target;
    private static boolean open;
    /** Fades everything that follows. */
    static float alpha = 1;

    static void begin(Canvas c) {
        target = c;
        alpha = 1;
    }

    static void end() {
        flush();
        target = null;
    }

    static void flush() {
        if (!open) return;
        open = false;
        Canvas.begin();
        Minecraft.getInstance().getTextureManager().bind(UiAtlas.ID);
        Tesselator.getInstance().end();
        Canvas.end();
    }

    static void clip(Canvas c, int x1, int y1, int x2, int y2) { c.enableScissor(x1, y1, x2, y2); }
    static void unclip(Canvas c) { c.disableScissor(); }

    /** The geometry, set to the pose and clip of the canvas. */
    private static MenuGeometry shapes() {
        if (!open) {
            open = true;
            geometry.out = Tesselator.getInstance().getBuffer();
            geometry.out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        var p = target.pose();
        float[] m = geometry.m, to = geometry.clip, clip = target.clip;
        m[0] = p.m00; m[1] = p.m01; m[2] = p.m10; m[3] = p.m11; m[4] = p.m20; m[5] = p.m21;
        for (int i = 0; i < 4; i++) to[i] = clip != null ? clip[i] : i < 2 ? -1e9f : 1e9f;
        return geometry;
    }

    private static int fade(int color) { return alpha < 1 ? Colors.mulAlpha(color, alpha) : color; }

    /** A rectangle of the atlas; u and v in pixels. */
    static void sprite(float x, float y, float w, float h, float u, float v, float size, int color) {
        color = fade(color);
        shapes().rect(x, y, x + w, y + h, u / UiAtlas.SIZE, v / UiAtlas.HEIGHT, (u + size) / UiAtlas.SIZE, (v + size) / UiAtlas.HEIGHT, color, color);
    }

    static void fill(float x1, float y1, float x2, float y2, int top, int bottom) {
        shapes().rect(x1, y1, x2, y2, WHITE_U, WHITE_V, WHITE_U, WHITE_V, fade(top), fade(bottom));
    }

    static void round(int x, int y, int w, int h, int r, int top, int bottom) {
        shapes().round(x, y, x + w, y + h, DISC_U / UiAtlas.SIZE, 0, (DISC_U + UiAtlas.CELL) / UiAtlas.SIZE, (float) UiAtlas.CELL / UiAtlas.HEIGHT,
            fade(top), fade(bottom), r);
    }

    /** An icon turned around its middle, clockwise. */
    static void turned(Icons icon, float x, float y, float halfW, float halfH, float angle, int color) {
        float u = (float) (icon.ordinal() % 16 * UiAtlas.CELL) / UiAtlas.SIZE, v = (float) (icon.ordinal() / 16 * UiAtlas.CELL) / UiAtlas.HEIGHT;
        shapes().turned(x, y, halfW, halfH, u, v, u + (float) UiAtlas.CELL / UiAtlas.SIZE, v + (float) UiAtlas.CELL / UiAtlas.HEIGHT, fade(color), angle);
    }

    /** A shape with a glowing edge. It ignores the clip. */
    static void shape(int kind, float x, float y, float halfW, float halfH, float angle, float edge, float glow, float radius, int fill, int line) {
        shapes().shape(kind, x, y, halfW, halfH, angle, edge, glow, radius, fade(fill), fade(line));
    }

    private MenuBatch() {}
}
