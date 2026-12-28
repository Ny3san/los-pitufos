package dev.pitufos.dll;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;

/** {@link Bat} over the game while the mod loads. 1.8.9 has no overlays and no reload here, so it is a screen that gives way to the one before. */
final class Loading extends Screen {
    private static final float FADE = 300;
    private static Loading now;

    private final Screen before = Minecraft.getInstance().screen;
    private final long opened = System.currentTimeMillis();
    private long closing;
    private boolean finished;

    static void show() { Minecraft.getInstance().openScreen(now = new Loading()); }

    static void fail() {
        if (now != null && Minecraft.getInstance().screen == now) Minecraft.getInstance().openScreen(now.before);
    }

    static void done() { now.finished = true; }

    /** Escape does not close it. */
    @Override protected void keyPressed(char letter, int key) {}

    @Override public void render(int mouseX, int mouseY, float a) {
        long time = System.currentTimeMillis();
        if (finished) Bat.step(1, 1);
        if (closing == 0 && finished && Bat.full()) closing = time + 250; // long enough to read 100%
        float alpha = closing == 0 ? Math.min(1, (time - opened) / FADE) : Math.min(1, 1 - (time - closing) / FADE);
        if (alpha < 1 && before != null) before.render(-1, -1, a);
        if (alpha > 0) Bat.draw((x0, y0, x1, y1, color) -> fill(x0, y0, x1, y1, color), width, height, alpha);
        else if (closing != 0) minecraft.openScreen(before);
    }
}
