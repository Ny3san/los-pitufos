package dev.pitufos.client.gui;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.render.Colors;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;

/** The small scene above the settings of a module that shows what it draws, with the values set right now. */
public final class Preview {
    private static final int SCENE = 92;
    /** Height for {@code Module.previewHeight}: the scene and the space below it. */
    public static final int HEIGHT = SCENE + 5;
    /** Where the feet of a {@link #doll} go. */
    public static final int FLOOR = SCENE - 14, MIDDLE = SCENE / 2;

    /** Pictures from cosmeticos/preview/scenes.py. */
    private static final int PICTURE_W = 960, PICTURE_H = 276;
    private static final Map<String, Identifier> PICTURES = new HashMap<>();
    static {
        Layers.onRelease(Layers.Layer.GUI, () -> {
            PICTURES.values().forEach(Minecraft.getInstance().getTextureManager()::release);
            PICTURES.clear();
        });
    }

    /** A field at night; whatever {@code draw} paints outside of it is cut off. */
    public static void scene(GuiGraphicsExtractor c, int x, int y, int w, Runnable draw) { scene(c, "night", x, y, w, draw); }

    /** @param place "night", "cave", "nether" or, from above, "map" */
    public static void scene(GuiGraphicsExtractor c, String place, int x, int y, int w, Runnable draw) {
        picture(c, place, x, y, w, SCENE);
        c.enableScissor(x, y, x + w, y + SCENE);
        draw.run();
        c.disableScissor();
    }

    /** The middle of a picture with round corners, in the tint of the theme. */
    public static void picture(GuiGraphicsExtractor c, String place, int x, int y, int w, int h) {
        Identifier texture = PICTURES.computeIfAbsent(place, name -> Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "textures/gui/preview/" + name + ".png"));
        int radius = 7;
        for (int row = 0; row < radius; row++) {
            int in = Math.round(radius - (float) Math.sqrt(radius * radius - (radius - row - 0.5f) * (radius - row - 0.5f)));
            strip(c, texture, x, y, w, h, row, 1, in);
            strip(c, texture, x, y, w, h, h - 1 - row, 1, in);
        }
        strip(c, texture, x, y, w, h, radius, h - 2 * radius, 0);
        ClickGuiScreen.roundedSurface(c, x, y, w, h, radius, Colors.alpha(GuiSettings.accent(GuiSettings.THEME.index()), 14), Colors.alpha(GuiSettings.panel(), 70), 0);
    }

    private static void strip(GuiGraphicsExtractor c, Identifier texture, int x, int y, int w, int h, int row, int rows, int in) {
        float scale = Math.min((float) PICTURE_H / h, (float) PICTURE_W / w);
        ClickGuiScreen.blit(c, texture, x + in, y + row, Math.round((PICTURE_W - w * scale) / 2 + in * scale), Math.round(row * scale), w - 2 * in, rows,
            Math.round((w - 2 * in) * scale), Math.max(1, Math.round(rows * scale)), PICTURE_W, PICTURE_H);
    }

    /** Your own skin from the front, 16 by 32 pixels times {@code size}. */
    public static void doll(GuiGraphicsExtractor c, int middle, int feet, int size) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var skin = player.getSkin();
        var texture = skin.body().texturePath();
        int arm = skin.model() == PlayerModelType.SLIM ? 3 : 4, top = feet - 32 * size;
        for (int i = -2; i <= 2; i++) { // its shadow on the ground
            int half = Math.round(9 * size * (float) Math.sqrt(1 - i * i / 9f));
            c.fill(middle - half, feet - 1 + i, middle + half, feet + i, 0x50000000);
        }
        // x, y, u, v of the skin and of its second layer, width, height
        int[][] parts = {{-4, 0, 8, 8, 40, 8, 8, 8}, {-4, 8, 20, 20, 20, 36, 8, 12}, {-4 - arm, 8, 44, 20, 44, 36, arm, 12},
            {4, 8, 36, 52, 52, 52, arm, 12}, {-4, 20, 4, 20, 4, 36, 4, 12}, {0, 20, 20, 52, 4, 52, 4, 12}};
        for (int layer = 2; layer <= 4; layer += 2) for (int[] p : parts)
            ClickGuiScreen.blit(c, texture, middle + p[0] * size, top + p[1] * size, p[layer], p[layer + 1], p[6] * size, p[7] * size, p[6], p[7], 64, 64);
    }

    /** {@code width} in pixels of the screen, like the lines in the world. */
    public static void line(GuiGraphicsExtractor c, float x1, float y1, float x2, float y2, int argb, float width) {
        var pose = c.pose();
        float thick = Math.max(1, width) / (Minecraft.getInstance().getWindow().getGuiScale() * (float) Math.hypot(pose.m00(), pose.m01()));
        pose.pushMatrix();
        pose.translate(x1, y1);
        pose.rotate((float) Math.atan2(y2 - y1, x2 - x1));
        pose.scale((float) Math.hypot(x2 - x1, y2 - y1), thick);
        pose.translate(0, -0.5f);
        c.fill(0, 0, 1, 1, argb);
        pose.popMatrix();
    }

    /** A thrown thing: from one point to the other, {@code rise} pixels above the straight line in the middle. */
    public static void arc(GuiGraphicsExtractor c, float x1, float y1, float x2, float y2, float rise, int argb, float width) {
        float lastX = x1, lastY = y1;
        for (int i = 1; i <= 16; i++) {
            float t = i / 16f, x = x1 + (x2 - x1) * t, y = y1 + (y2 - y1) * t - rise * 4 * t * (1 - t);
            line(c, lastX, lastY, x, y, argb, width);
            lastX = x;
            lastY = y;
        }
    }

    /** A circle on the ground. */
    public static void ring(GuiGraphicsExtractor c, float x, float y, float radius, int argb, float width) {
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * i / 12, b = Math.PI * (i + 1) / 12;
            line(c, x + (float) Math.cos(a) * radius, y + (float) Math.sin(a) * radius * 0.35f, x + (float) Math.cos(b) * radius, y + (float) Math.sin(b) * radius * 0.35f, argb, width);
        }
    }

    // half the width of a block in the inventory, the height of its top's half and of its sides, for an item of 16 pixels
    private static final float WIDE = 7.07f, SLOPE = 3.54f, TALL = 8.66f;
    private static final float[][] CORNERS = {{0, -SLOPE}, {WIDE, 0}, {0, SLOPE}, {-WIDE, 0}};

    /** A block with its ESP box, {@code size} times as large as in the inventory. No item: only the box. Colour 0 leaves a part out. */
    public static void cube(GuiGraphicsExtractor c, ItemStack item, float x, float y, float size, int outline, int fill, float width) {
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (item != null) {
            pose.pushMatrix();
            pose.scale(size, size);
            c.fakeItem(item, -8, -8);
            pose.popMatrix();
        }
        float up = -TALL / 2 * size, down = -up;
        if (fill >>> 24 != 0) {
            float left = -WIDE * size, slope = SLOPE * size;
            // all six sides, far ones first: the box in the world shows them too
            face(c, left, down, WIDE, -SLOPE, WIDE, SLOPE, size, fill);
            face(c, left, up, WIDE, -SLOPE, 0, TALL, size, fill);
            face(c, 0, up - slope, WIDE, SLOPE, 0, TALL, size, fill);
            face(c, left, up, WIDE, -SLOPE, WIDE, SLOPE, size, fill);
            face(c, left, up, WIDE, SLOPE, 0, TALL, size, fill);
            face(c, 0, up + slope, WIDE, -SLOPE, 0, TALL, size, fill);
        }
        if (outline >>> 24 != 0) for (int i = 0; i < 4; i++) {
            float ax = CORNERS[i][0] * size, ay = CORNERS[i][1] * size, bx = CORNERS[(i + 1) % 4][0] * size, by = CORNERS[(i + 1) % 4][1] * size;
            line(c, ax, up + ay, bx, up + by, outline, width);
            line(c, ax, down + ay, bx, down + by, outline, width);
            line(c, ax, up + ay, ax, down + ay, outline, width);
        }
        pose.popMatrix();
    }

    private static void face(GuiGraphicsExtractor c, float x, float y, float ux, float uy, float vx, float vy, float size, int argb) {
        var pose = c.pose();
        pose.pushMatrix();
        pose.mul(new Matrix3x2f(ux * size, uy * size, vx * size, vy * size, x, y));
        c.fill(0, 0, 1, 1, argb);
        pose.popMatrix();
    }

    /** Blocks next to each other: outline and fill colours in pairs. */
    public static void cubes(GuiGraphicsExtractor c, int x, int w, int y, ItemStack[] items, int[] colors, float width) {
        float step = w / (float) items.length, size = Math.min(2, step * 0.8f / 16);
        for (int i = 0; i < items.length; i++) cube(c, items[i], x + step * (i + 0.5f), y, size, colors[i * 2], colors[i * 2 + 1], width);
    }

    /** Lines from the crosshair to {@link #cubes}. */
    public static void tracers(GuiGraphicsExtractor c, int x, int w, int from, int to, int[] colors, float width) {
        float step = w * 2f / colors.length;
        for (int i = 0; i < colors.length; i++) if (colors[i] >>> 24 != 0) line(c, x + w / 2f, from, x + step * (i + 0.5f), to, colors[i], width);
    }

    public static void crosshair(GuiGraphicsExtractor c, int x, int y) {
        c.fill(x - 3, y, x + 4, y + 1, 0xFFFFFFFF);
        c.fill(x, y - 3, x + 1, y + 4, 0xFFFFFFFF);
    }

    /** Small text around {@code middle}. */
    public static void label(GuiGraphicsExtractor c, String text, int middle, int y, int argb) {
        UiAtlas.text(c, text, middle - UiAtlas.width(text, 0.8f) / 2, y, argb, 0.8f);
    }

    /** {@code argb} as the outline and as the fill of a box in one of the {@code EspDraw.STYLES}. */
    public static void style(int[] colors, int i, String style, int outline, int fill, float opacity) {
        colors[i * 2] = style.equals("Fill") ? 0 : outline;
        colors[i * 2 + 1] = style.equals("Outline") ? 0 : Colors.mulAlpha(fill, opacity);
    }

    private Preview() {}
}
