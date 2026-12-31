package dev.pitufos.client.gui;

import dev.pitufos.client.modules.visual.Online;
import net.minecraft.client.Minecraft;

/** What a player the staff blocked sees at the top of the game. The menu says why, see {@link ClickGuiScreen}. */
public final class BlockNotice {
    private static final float SCALE = 1.5f;

    public static void draw(Canvas g) {
        if (Online.sanction() == null || Minecraft.getInstance().screen instanceof ClickGuiScreen) return;
        var font = Minecraft.getInstance().textRenderer;
        int w = Math.round(font.getWidth(ClickGuiScreen.BLOCKED) * SCALE), x = (g.width - w) / 2;
        UiAtlas.prepare();
        UiAtlas.fill(g, x - 8, 4, x + w + 8, 24, 0xD0180C0E);
        UiAtlas.fill(g, x - 8, 23, x + w + 8, 24, 0xFFFF5560);
        g.pose().pushMatrix();
        g.pose().translate(x, 8);
        g.pose().scale(SCALE, SCALE);
        g.text(font, ClickGuiScreen.BLOCKED, 0, 0, 0xFFFF8086);
        g.pose().popMatrix();
    }

    private BlockNotice() {}
}
