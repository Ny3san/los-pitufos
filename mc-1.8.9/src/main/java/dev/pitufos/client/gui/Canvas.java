package dev.pitufos.client.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.item.ItemStack;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

/** One frame of the menu or the HUD, in the shape the newer versions draw it: a 2D pose, and what does not come from {@link UiAtlas}. */
public final class Canvas {
    /** Real pixels per gui pixel. */
    final int scale;
    /** Of the screen, in gui pixels. */
    public final int width, height;
    private final Minecraft minecraft;
    private final Pose pose = new Pose();
    /** Gui pixels: left, top, right, bottom. Null without a clip. */
    float[] clip;
    private final Deque<float[]> clips = new ArrayDeque<>();
    private static final float[] NONE = new float[0];

    Canvas(Minecraft minecraft) {
        this.minecraft = minecraft;
        Window window = new Window(minecraft);
        scale = window.getScale();
        width = window.getWidth();
        height = window.getHeight();
    }

    /** What the modules draw over the game. They call {@link UiAtlas#prepare} themselves, so that nothing is built for nobody. */
    public static void hud(Consumer<Canvas> modules) {
        Canvas c = new Canvas(Minecraft.getInstance());
        MenuBatch.begin(c);
        modules.accept(c);
        MenuBatch.end();
    }

    public Pose pose() { return pose; }

    void enableScissor(int x1, int y1, int x2, int y2) {
        clips.push(clip == null ? NONE : clip);
        float[] next = {(float) Math.floor(pose.m00 * x1 + pose.m20), (float) Math.floor(pose.m11 * y1 + pose.m21),
            (float) Math.ceil(pose.m00 * x2 + pose.m20), (float) Math.ceil(pose.m11 * y2 + pose.m21)};
        if (clip != null) next = new float[] {Math.max(next[0], clip[0]), Math.max(next[1], clip[1]), Math.min(next[2], clip[2]), Math.min(next[3], clip[3])};
        clip = next;
    }

    void disableScissor() {
        float[] before = clips.pop();
        clip = before == NONE ? null : before;
    }

    static void begin() {
        GlStateManager.enableBlend();
        GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.enableTexture();
        GlStateManager.disableAlphaTest(); // it would drop the faint edges
        GlStateManager.disableCull();
        GlStateManager.disableDepthTest();
        GlStateManager.disableLighting();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.color4f(1, 1, 1, 1);
    }

    static void end() {
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableDepthTest();
        GlStateManager.enableCull();
        GlStateManager.enableAlphaTest();
    }

    /** A square part of a square texture. */
    void blit(Identifier texture, int x, int y, int u, int v, int size, float sheet, int color) {
        blit(texture, x, y, size, size, u / sheet, v / sheet, (u + size) / sheet, (v + size) / sheet, color);
    }

    /** A w by h part of a 64 by 64 skin, at (u, v), drawn twice as big. */
    public void part(Identifier texture, int x, int y, int u, int v, int w, int h, int color) {
        blit(texture, x, y, w * 2, h * 2, u / 64f, v / 64f, (u + w) / 64f, (v + h) / 64f, color);
    }

    /** A whole texture. */
    void blit(Identifier texture, int x, int y, int w, int h, int color) { blit(texture, x, y, w, h, 0, 0, 1, 1, color); }

    void blit(Identifier texture, int x, int y, int w, int h, float u1, float v1, float u2, float v2, int color) {
        MenuBatch.flush();
        begin();
        scissor();
        minecraft.getTextureManager().bind(texture);
        BufferBuilder out = Tesselator.getInstance().getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 4; i++) {
            boolean right = i >= 2, low = i == 1 || i == 2;
            float px = right ? x + w : x, py = low ? y + h : y;
            out.vertex(pose.m00 * px + pose.m10 * py + pose.m20, pose.m01 * px + pose.m11 * py + pose.m21, 0)
                .texture(right ? u2 : u1, low ? v2 : v1).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).nextVertex();
        }
        Tesselator.getInstance().end();
        if (clip != null) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        end();
    }

    /** The clip, for what the game draws itself. */
    private void scissor() {
        if (clip == null) return;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.round(clip[0] * scale), Math.round(minecraft.height - clip[3] * scale),
            Math.max(0, Math.round((clip[2] - clip[0]) * scale)), Math.max(0, Math.round((clip[3] - clip[1]) * scale)));
    }

    /** The font of the game, for characters the atlas does not have. */
    public void text(TextRenderer font, String text, int x, int y, int color) {
        int alpha = Math.round((color >>> 24) * MenuBatch.alpha);
        if (alpha < 4) return; // the game draws such text without any transparency
        MenuBatch.flush();
        scissor();
        GlStateManager.pushMatrix();
        GlStateManager.translatef(pose.m20, pose.m21, 0);
        GlStateManager.scalef(pose.m00, pose.m11, 1);
        GlStateManager.enableBlend();
        font.draw(text, x, y, alpha << 24 | color & 0xFFFFFF);
        GlStateManager.popMatrix();
        if (clip != null) GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /** The pose may move and scale it, not turn it. */
    public void item(ItemStack stack, int x, int y) {
        MenuBatch.flush();
        scissor();
        GlStateManager.pushMatrix();
        GlStateManager.translatef(pose.m20, pose.m21, 0);
        GlStateManager.scalef(pose.m00, pose.m11, 1);
        Lighting.turnOnGui();
        minecraft.getItemRenderer().renderGuiItem(stack, x, y);
        Lighting.turnOff();
        GlStateManager.popMatrix();
        if (clip != null) GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /** Your player as the game shows you, {@code size} pixels a block; {@code turn} 0 looks out of the screen, in degrees. The pose may move and scale it. */
    public void player(int middle, int feet, float size, float turn) {
        var player = minecraft.player;
        if (player == null) return;
        MenuBatch.flush();
        scissor();
        float body = player.bodyYaw, yaw = player.yaw, pitch = player.pitch, before = player.lastHeadYaw, head = player.headYaw;
        player.bodyYaw = player.yaw = player.headYaw = player.lastHeadYaw = turn;
        player.pitch = 0;
        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translatef(pose.m00 * middle + pose.m20, pose.m11 * feet + pose.m21, 50);
        size *= pose.m11;
        GlStateManager.scalef(-size, size, size);
        GlStateManager.rotatef(180, 0, 0, 1);
        GlStateManager.rotatef(135, 0, 1, 0);
        Lighting.turnOn();
        GlStateManager.rotatef(-135, 0, 1, 0);
        var renderer = minecraft.getEntityRenderDispatcher();
        renderer.setCameraYaw(180);
        renderer.setRenderShadow(false);
        try {
            renderer.render(player, 0, 0, 0, 0, 1);
        } finally {
            renderer.setRenderShadow(true);
            player.bodyYaw = body;
            player.yaw = yaw;
            player.pitch = pitch;
            player.lastHeadYaw = before;
            player.headYaw = head;
            GlStateManager.popMatrix();
            Lighting.turnOff();
            GlStateManager.disableRescaleNormal();
            GlStateManager.activeTexture(GLX.GL_TEXTURE1); // the light map
            GlStateManager.disableTexture();
            GlStateManager.activeTexture(GLX.GL_TEXTURE0);
            if (clip != null) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    /** x' = m00 x + m10 y + m20, y' = m01 x + m11 y + m21. */
    public static final class Pose {
        float m00 = 1, m01, m10, m11 = 1, m20, m21;
        private final Deque<float[]> stack = new ArrayDeque<>();

        public void pushMatrix() { stack.push(new float[] {m00, m01, m10, m11, m20, m21}); }

        public void popMatrix() {
            float[] m = stack.pop();
            m00 = m[0]; m01 = m[1]; m10 = m[2]; m11 = m[3]; m20 = m[4]; m21 = m[5];
        }

        public void translate(float x, float y) { mul(1, 0, 0, 1, x, y); }
        public void scale(float x, float y) { mul(x, 0, 0, y, 0, 0); }

        /** Clockwise, in radians. */
        public void rotate(float angle) {
            float sin = (float) Math.sin(angle), cos = (float) Math.cos(angle);
            mul(cos, sin, -sin, cos, 0, 0);
        }

        void mul(float r00, float r01, float r10, float r11, float r20, float r21) {
            float a = m00, b = m01, c = m10, d = m11;
            m20 += a * r20 + c * r21;
            m21 += b * r20 + d * r21;
            m00 = a * r00 + c * r01;
            m01 = b * r00 + d * r01;
            m10 = a * r10 + c * r11;
            m11 = b * r10 + d * r11;
        }
    }
}
