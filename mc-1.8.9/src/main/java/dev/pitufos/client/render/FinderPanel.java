package dev.pitufos.client.render;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import net.minecraft.item.ItemStack;

/** The HUD card of the modules that find something. */
public final class FinderPanel {
    private static final float TITLE = 1.32f, DETAIL = 1.08f, BADGE = 1.02f;
    public static final int HEADER = 46;

    /** In the middle of the screen, its top at {@code y}. */
    public static void header(Canvas c, int y, ItemStack stack, String title, String detail, String badge, int accent) {
        int w = width(c, title, detail, badge, 158);
        header(c, (c.width - w) / 2, y, w, HEADER, stack, title, detail, badge, accent);
    }

    public static int width(Canvas c, String title, String detail, String badge, int least) {
        int content = Math.max(UiAtlas.width(title, TITLE) + UiAtlas.width(badge, BADGE) + 20, UiAtlas.width(detail, DETAIL));
        return Math.min(c.width - 12, Math.max(least, Math.min(254, content + 55)));
    }

    /** A card of height {@code h}; the caller draws below the header. */
    public static void header(Canvas c, int x, int y, int w, int h, ItemStack stack, String title, String detail, String badge, int accent) {
        ClickGuiScreen.roundedSurface(c, x, y, w, h, 9, Colors.alpha(accent, 0x70), Colors.alpha(accent, 0x28));
        ClickGuiScreen.roundedSurface(c, x + 1, y + 1, w - 2, h - 2, 8, 0xE0181B22, 0xE00E1015);
        ClickGuiScreen.roundedSurface(c, x + 7, y + 7, 32, 32, 8, Colors.alpha(accent, 0x51), Colors.alpha(accent, 0x19));
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x + 11, y + 11);
        pose.scale(1.5f, 1.5f);
        c.item(stack, 0, 0);
        pose.popMatrix();
        int bw = UiAtlas.width(badge, BADGE) + 12, bx = x + w - bw - 8;
        ClickGuiScreen.roundedSurface(c, bx, y + 7, bw, 16, 8, Colors.alpha(accent, 0x42), Colors.alpha(accent, 0x24));
        UiAtlas.text(c, badge, bx + 6, y + 11, Colors.lerp(accent | 0xFF000000, 0xFFFFFFFF, 0.48f), BADGE);
        UiAtlas.text(c, UiAtlas.fit(title, bx - x - 51, TITLE), x + 46, y + 10, 0xFFF9FAFF, TITLE);
        UiAtlas.text(c, UiAtlas.fit(detail, w - 54, DETAIL), x + 46, y + 27, 0xFFD0D7E9, DETAIL);
    }

    private FinderPanel() {}
}
