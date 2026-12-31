package dev.pitufos.dll;

import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** {@link Bat} over the game from the injection to the end of the reload. All on the game thread. */
public final class Loading extends Overlay {
    private static final float FADE = 300;
    private static Loading now;

    private final Minecraft mc = Minecraft.getInstance();
    private final long opened = System.currentTimeMillis();
    private long closing;
    /** The reload screen of the game: it still ends the reload, but the bat covers it. */
    private Overlay vanilla;
    private ReloadInstance reload;
    private boolean finished;
    private long drawn;

    static void show() {
        now = new Loading();
        if (now.mc.gui.overlay() == null) now.mc.gui.setOverlay(now);
    }

    static void fail() {
        if (now != null && now.mc.gui.overlay() == now) now.mc.gui.setOverlay(null);
    }

    /** Right after the game opened its own reload screen. */
    static void reload(CompletableFuture<Void> end) {
        Loading screen = now;
        Overlay vanilla = screen.mc.gui.overlay();
        if (vanilla != screen) screen.vanilla = vanilla;
        try {
            // by type, the names are other ones while the game runs
            for (Field field : LoadingOverlay.class.getDeclaredFields()) if (field.getType() == ReloadInstance.class && vanilla instanceof LoadingOverlay) {
                field.setAccessible(true);
                screen.reload = (ReloadInstance) field.get(vanilla);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        end.thenRun(() -> screen.finished = true);
        screen.mc.gui.setOverlay(screen);
    }

    /**
     * The reload compiles shaders and uploads textures for seconds without a frame. The mixins call this in between: the bat moves on
     * by itself, with cleared rectangles only, as shaders and textures are what is being replaced. Leaves the OpenGL state as it was.
     */
    public static void between() {
        Loading screen = now;
        if (screen == null || screen.reload == null || screen.finished || !screen.mc.isSameThread()) return;
        long time = System.currentTimeMillis(), context = GLFW.glfwGetCurrentContext();
        if (time - screen.drawn < 50 || context == 0) return; // 0: not OpenGL
        screen.drawn = time;
        int frame = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] box = new int[4], mask = new int[4];
        float[] color = new float[4];
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, box);
        GL11.glGetIntegerv(GL11.GL_COLOR_WRITEMASK, mask);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, color);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        var window = screen.mc.getWindow();
        int scale = window.getGuiScale(), height = window.getHeight();
        Bat.draw((x0, y0, x1, y1, argb) -> {
            GL11.glScissor(x0 * scale, height - y1 * scale, (x1 - x0) * scale, (y1 - y0) * scale);
            GL11.glClearColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, 1);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        }, window.getGuiScaledWidth(), window.getGuiScaledHeight(), 1);
        GLFW.glfwSwapBuffers(context);
        GL11.glClearColor(color[0], color[1], color[2], color[3]);
        GL11.glColorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0);
        GL11.glScissor(box[0], box[1], box[2], box[3]);
        if (!scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame);
    }

    @Override public void tick() {
        if (vanilla != null && !finished) {
            vanilla.tick();
            stay();
        }
    }

    /** Some mods let the game's reload screen close itself as soon as it is done: the bat still goes to 100%. */
    private void stay() {
        if (mc.gui.overlay() != null) return;
        finished = true;
        mc.gui.setOverlay(this);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor c, int mouseX, int mouseY, float a) {
        long time = System.currentTimeMillis();
        if (finished) Bat.step(1, 1);
        else if (reload != null) Bat.step(0.6f + 0.25f * reload.getActualProgress(), 0.99f);
        if (closing == 0 && finished && Bat.full()) closing = time + 250; // long enough to read 100%
        float alpha = closing == 0 ? Math.min(1, (time - opened) / FADE) : Math.min(1, 1 - (time - closing) / FADE);
        if (alpha <= 0 && closing != 0) {
            mc.gui.setOverlay(null);
            alpha = 0;
        }
        if (vanilla != null && !finished) {
            vanilla.extractRenderState(c, mouseX, mouseY, a);
            stay();
        } else if (alpha < 1 && mc.gui.screen() != null) mc.gui.screen().extractRenderStateWithTooltipAndSubtitles(c, mouseX, mouseY, a);
        if (alpha <= 0) return;
        drawn = time;
        c.nextStratum();
        Bat.draw((x0, y0, x1, y1, color) -> c.fill(x0, y0, x1, y1, color), c.guiWidth(), c.guiHeight(), alpha);
    }
}
