package dev.pitufos.client.render;

import dev.pitufos.client.gui.Canvas;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.entity.Entity;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** The camera of this frame, and what the ESP style modules share. */
public final class EspDraw {
    public static final String[] STYLES = {"Outline", "Fill", "Both"};
    private static final FloatBuffer BUFFER = BufferUtils.createFloatBuffer(16);
    /** Column by column, as OpenGL keeps them. The first one holds the view bobbing too. */
    private static final float[] VIEW = new float[16], PROJECTION = new float[16];
    private static float partial;
    private static final View view = new View();

    /** Called by GameRendererMixin with the matrices of the world still set. */
    public static void capture(float partialTick) {
        partial = partialTick;
        read(GL11.GL_MODELVIEW_MATRIX, VIEW);
        read(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        view.update();
    }

    private static void read(int matrix, float[] into) {
        BUFFER.clear();
        GlStateManager.getFloat(matrix, BUFFER);
        BUFFER.get(into);
    }

    public static float partial() { return partial; }
    /** Where the game draws an entity in this frame. */
    public static double x(Entity e) { return e.prevX + (e.x - e.prevX) * partial; }
    public static double y(Entity e) { return e.prevY + (e.y - e.prevY) * partial; }
    public static double z(Entity e) { return e.prevZ + (e.z - e.prevZ) * partial; }

    /** Where a world point lands on the screen, in gui pixels. False when it is behind the camera. */
    public static boolean project(double x, double y, double z, Canvas c, float[] out) {
        float dx = (float) (x - view.baseX), dy = (float) (y - view.baseY), dz = (float) (z - view.baseZ);
        float ex = VIEW[0] * dx + VIEW[4] * dy + VIEW[8] * dz + VIEW[12], ey = VIEW[1] * dx + VIEW[5] * dy + VIEW[9] * dz + VIEW[13],
            ez = VIEW[2] * dx + VIEW[6] * dy + VIEW[10] * dz + VIEW[14];
        if (ez > -0.05f) return false;
        out[0] = c.width * (0.5f - 0.5f * PROJECTION[0] * ex / ez);
        out[1] = c.height * (0.5f + 0.5f * PROJECTION[5] * ey / ez);
        return true;
    }

    /** A line from the crosshair. The end of a far one is drawn next to the camera on the same pixel, so nothing cuts it. */
    public static void tracer(double x, double y, double z, boolean walls, int argb) {
        double dx = x - view.x, dy = y - view.y, dz = z - view.z, along = dx * view.fx + dy * view.fy + dz * view.fz;
        // behind the camera: pulled in front of it, or the line would come from the wrong side
        double push = Math.max(0, Math.sqrt(Math.max(0, dx * dx + dy * dy + dz * dz - along * along)) * 0.1 - along);
        dx += view.fx * push;
        dy += view.fy * push;
        dz += view.fz * push;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz), near = walls && length > 0.6 ? 0.6 / length : 1;
        Render3D.line(view.x + view.fx * 0.6, view.y + view.fy * 0.6, view.z + view.fz * 0.6, view.x + dx * near, view.y + dy * near, view.z + dz * near, argb);
    }

    public static View view() { return view; }

    /** The eye, its direction and what is certainly not on the screen. One object, updated every frame. */
    public static final class View {
        public double x, y, z, fx, fy, fz;
        /** What the matrices count from: the feet of the player. */
        private double baseX, baseY, baseZ;
        /** Cone around the view direction that holds the whole screen. */
        private double coneCos, coneSin;

        private void update() {
            var from = Minecraft.getInstance().getEntityRenderDispatcher();
            baseX = from.cameraX;
            baseY = from.cameraY;
            baseZ = from.cameraZ;
            // the rows of the rotation are the axes of the camera; the nausea effect stretches them a little
            double length = Math.max(1e-6, Math.sqrt(VIEW[2] * VIEW[2] + VIEW[6] * VIEW[6] + VIEW[10] * VIEW[10]));
            fx = -VIEW[2] / length;
            fy = -VIEW[6] / length;
            fz = -VIEW[10] / length;
            x = baseX - (VIEW[0] * VIEW[12] + VIEW[1] * VIEW[13] + VIEW[2] * VIEW[14]);
            y = baseY - (VIEW[4] * VIEW[12] + VIEW[5] * VIEW[13] + VIEW[6] * VIEW[14]);
            z = baseZ - (VIEW[8] * VIEW[12] + VIEW[9] * VIEW[13] + VIEW[10] * VIEW[14]);
            double angle = Math.min(Math.atan(Math.hypot(1 / PROJECTION[0], 1 / PROJECTION[5])) + Math.toRadians(3), Math.toRadians(89));
            coneCos = Math.cos(angle);
            coneSin = Math.sin(angle);
        }

        /** Squared distance from the camera to a point. */
        public double dist2(double px, double py, double pz) {
            double dx = px - x, dy = py - y, dz = pz - z;
            return dx * dx + dy * dy + dz * dz;
        }

        /** False when a sphere around the point is certainly off screen. */
        public boolean onScreen(double px, double py, double pz, double radius) {
            double along = (px - x) * fx + (py - y) * fy + (pz - z) * fz;
            return Math.sqrt(Math.max(0, dist2(px, py, pz) - along * along)) * coneCos - along * coneSin <= radius;
        }
    }

    private EspDraw() {}
}
