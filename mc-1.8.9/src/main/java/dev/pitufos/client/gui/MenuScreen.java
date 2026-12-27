package dev.pitufos.client.gui;

import dev.pitufos.client.mixin.GameRendererAccessor;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.resource.Identifier;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Mouse events with fractions of a gui pixel, and the blurred world behind the menu. */
abstract class MenuScreen extends Screen {
    private static final Identifier BLUR = new Identifier("shaders/post/blur.json");
    /** The key press that opened this screen; the game hands it to the new screen as well. */
    private final long openedBy = Keyboard.getEventNanoseconds();
    private int lastButton = -1;
    private long lastClick;
    private double lastX, lastY;
    private boolean down, blurred;

    abstract void clicked(double x, double y, int button, boolean doubled);
    abstract void dragged(double x, double y);
    abstract void released();
    abstract void scrolled(double x, double y, int amount);

    @Override public boolean shouldPauseGame() { return false; }

    /** Also runs after a resize. */
    @Override public void init() {
        Keyboard.enableRepeatEvents(true);
        if (blurred || minecraft.world == null || !GLX.usePostProcess || minecraft.gameRenderer.hasShader()) return;
        ((GameRendererAccessor) minecraft.gameRenderer).pitufos$loadShader(BLUR);
        blurred = true;
    }

    @Override public void removed() {
        Keyboard.enableRepeatEvents(false);
        if (blurred) minecraft.gameRenderer.closeShader();
        blurred = false;
        UiAtlas.release();
        Backdrop.release();
    }

    @Override public void handleKeyboard() {
        if (Keyboard.getEventKeyState() && Keyboard.getEventNanoseconds() == openedBy) return;
        super.handleKeyboard();
    }

    @Override public void handleMouse() {
        double x = Mouse.getEventX() * (double) width / minecraft.width, y = height - (Mouse.getEventY() + 1) * (double) height / minecraft.height;
        int button = Mouse.getEventButton(), wheel = Mouse.getEventDWheel();
        if (button >= 0 && Mouse.getEventButtonState()) {
            long now = System.currentTimeMillis();
            boolean doubled = button == lastButton && now - lastClick < 250 && Math.hypot(x - lastX, y - lastY) < 3;
            lastButton = button;
            lastClick = now;
            lastX = x;
            lastY = y;
            down = true;
            clicked(x, y, button, doubled);
        } else if (button >= 0) {
            down = false;
            released();
        } else if (wheel != 0) scrolled(x, y, Integer.signum(wheel));
        else if (down) dragged(x, y);
    }
}
