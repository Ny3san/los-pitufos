package dev.pitufos.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.BufferUploader;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.util.math.Box;
import org.lwjgl.opengl.GL11;

/** Shapes in the world, for {@code Module.onRender3d}: {@link #begin}, the shapes in world coordinates, {@link #end}. */
public final class Render3D {
    private static final BufferBuilder QUADS = new BufferBuilder(1 << 14), LINES = new BufferBuilder(1 << 14);
    private static final BufferUploader UPLOADER = new BufferUploader();
    private static boolean open, walls;
    private static float width;
    private static double camX, camY, camZ;

    public static void begin(boolean throughWalls, float lineWidth) {
        if (open) { // a module threw between its shapes
            QUADS.end();
            LINES.end();
        }
        open = true;
        walls = throughWalls;
        width = lineWidth;
        var view = Minecraft.getInstance().getEntityRenderDispatcher();
        camX = view.cameraX;
        camY = view.cameraY;
        camZ = view.cameraZ;
        QUADS.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
        LINES.begin(GL11.GL_LINES, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void vertex(BufferBuilder out, double x, double y, double z, int argb) {
        out.vertex(x - camX, y - camY, z - camZ).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).nextVertex();
    }

    public static void line(double x1, double y1, double z1, double x2, double y2, double z2, int argb) {
        vertex(LINES, x1, y1, z1, argb);
        vertex(LINES, x2, y2, z2, argb);
    }

    public static void outline(double x1, double y1, double z1, double x2, double y2, double z2, int argb) {
        for (int i = 0; i < 4; i++) {
            boolean a = (i & 1) == 0, b = i < 2;
            line(x1, a ? y1 : y2, b ? z1 : z2, x2, a ? y1 : y2, b ? z1 : z2, argb);
            line(a ? x1 : x2, y1, b ? z1 : z2, a ? x1 : x2, y2, b ? z1 : z2, argb);
            line(a ? x1 : x2, b ? y1 : y2, z1, a ? x1 : x2, b ? y1 : y2, z2, argb);
        }
    }

    public static void fill(double x1, double y1, double z1, double x2, double y2, double z2, int argb) {
        for (int face = 0; face < 6; face++) for (int corner = 0; corner < 4; corner++) {
            boolean s = face < 3, u = corner == 1 || corner == 2, v = corner > 1;
            switch (face % 3) {
                case 0 -> vertex(QUADS, s ? x1 : x2, u ? y2 : y1, v ? z2 : z1, argb);
                case 1 -> vertex(QUADS, u ? x2 : x1, s ? y1 : y2, v ? z2 : z1, argb);
                default -> vertex(QUADS, u ? x2 : x1, v ? y2 : y1, s ? z1 : z2, argb);
            }
        }
    }

    /** An upright rectangle from one ground point to another, for flat shapes that face the camera. */
    public static void face(double x1, double z1, double x2, double z2, double y1, double y2, int argb) {
        vertex(QUADS, x1, y1, z1, argb);
        vertex(QUADS, x2, y1, z2, argb);
        vertex(QUADS, x2, y2, z2, argb);
        vertex(QUADS, x1, y2, z1, argb);
    }

    public static void end() {
        open = false;
        GlStateManager.disableTexture();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.disableAlphaTest(); // it would drop faint fills
        if (walls) GlStateManager.disableDepthTest();
        GlStateManager.depthMask(false);
        GL11.glLineWidth(width);
        QUADS.end();
        UPLOADER.end(QUADS);
        LINES.end();
        UPLOADER.end(LINES);
        GL11.glLineWidth(1);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepthTest();
        GlStateManager.enableAlphaTest();
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableTexture();
        GlStateManager.color4f(1, 1, 1, 1);
    }

    /** One filled box, seen through walls. */
    public static void box(Box box, int argb) {
        begin(true, 1);
        fill(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, argb);
        end();
    }

    private Render3D() {}
}
