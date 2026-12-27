package dev.pitufos.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.Box;
import org.lwjgl.opengl.GL11;

/** Shapes in the world, for {@code Module.onRender3d}. */
public final class Render3D {
    /** A filled box, seen through walls. {@code color} is ARGB. */
    public static void box(Box box, int color) {
        var view = Minecraft.getInstance().getEntityRenderDispatcher();
        double[] x = {box.minX - view.cameraX, box.maxX - view.cameraX}, y = {box.minY - view.cameraY, box.maxY - view.cameraY}, z = {box.minZ - view.cameraZ, box.maxZ - view.cameraZ};
        GlStateManager.disableTexture();
        GlStateManager.disableDepthTest();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        Tesselator tesselator = Tesselator.getInstance();
        var out = tesselator.getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int axis = 0; axis < 3; axis++) for (int side = 0; side < 2; side++) for (int corner = 0; corner < 4; corner++) {
            int u = corner == 1 || corner == 2 ? 1 : 0, v = corner >> 1;
            out.vertex(x[axis == 0 ? side : u], y[axis == 1 ? side : axis == 0 ? u : v], z[axis == 2 ? side : v])
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).nextVertex();
        }
        tesselator.end();
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableDepthTest();
        GlStateManager.enableTexture();
    }

    private Render3D() {}
}
