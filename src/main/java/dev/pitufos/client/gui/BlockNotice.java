package dev.pitufos.client.gui;

import dev.pitufos.client.modules.visual.Online;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** What a player the staff blocked sees at the top of the game. The menu says why, see {@link ClickGuiScreen}. */
public final class BlockNotice {
    private static final float SCALE = 1.5f;

    public static void draw(GuiGraphicsExtractor c) {
        if (Online.sanction() == null || Minecraft.getInstance().gui.screen() instanceof ClickGuiScreen) return;
        var font = Minecraft.getInstance().font;
        int w = Math.round(font.width(ClickGuiScreen.BLOCKED) * SCALE), x = (c.guiWidth() - w) / 2;
        c.fill(x - 8, 4, x + w + 8, 24, 0xD0180C0E);
        c.fill(x - 8, 23, x + w + 8, 24, 0xFFFF5560);
        c.pose().pushMatrix();
        c.pose().translate(x, 8);
        c.pose().scale(SCALE, SCALE);
        c.text(font, ClickGuiScreen.BLOCKED, 0, 0, 0xFFFF8086, true);
        c.pose().popMatrix();
    }

    private BlockNotice() {}
}
