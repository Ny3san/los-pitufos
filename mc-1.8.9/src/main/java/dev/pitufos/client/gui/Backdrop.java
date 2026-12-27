package dev.pitufos.client.gui;

import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.render.Colors;
import java.awt.image.BufferedImage;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.DynamicTexture;
import net.minecraft.resource.Identifier;

/** The falling petals of the menu, and the dark glass of the item picker. */
final class Backdrop {
    private static final Identifier GLASS_ID = new Identifier("pitufosclient", "dynamic/glass");
    private static boolean glassReady;

    static void release() {
        if (glassReady) Minecraft.getInstance().getTextureManager().close(GLASS_ID);
        glassReady = false;
    }

    /** x, y, fall, sway, phase, turning speed, size, alpha. */
    private final float[][] petals = new float[46][];
    private float time;

    Backdrop() {
        Random r = new Random(7);
        for (int i = 0; i < petals.length; i++) {
            float near = r.nextFloat(); // the big ones fall faster and show more
            petals[i] = new float[] {r.nextFloat(), r.nextFloat(), 0.022f + near * 0.03f, 0.008f + r.nextFloat() * 0.014f, r.nextFloat() * 6.28f,
                (r.nextFloat() - 0.5f) * 1.6f, 1.4f + near * 1.9f, 0.35f + near * 0.5f};
        }
    }

    void petals(int w, int h, float dt, int color) {
        if (!GuiSettings.PARTICLES.on()) return;
        time += dt;
        for (int i = 0; i < petals.length; i++) {
            float[] p = petals[i];
            p[0] += (0.012f + p[3] * (float) Math.sin(time * 0.9f + p[4])) * dt;
            p[1] += p[2] * dt;
            if (p[1] > 1.04f) {
                p[1] = -0.04f;
                p[0] = (p[0] + 0.37f) % 1;
            }
            if (p[0] > 1.03f) p[0] = -0.03f;
            else if (p[0] < -0.03f) p[0] = 1.03f;
            float turn = p[4] + time * p[5], width = 0.35f + 0.65f * Math.abs((float) Math.cos(turn * 1.7f));
            MenuBatch.turned(Icons.PETAL, p[0] * w, p[1] * h, p[6] * width, p[6], turn, Colors.alpha(i % 3 == 0 ? 0xFFFFF4FA : color, Math.round(255 * p[7])));
        }
    }

    // Bake the asymmetric light and fine grain once per GUI layer.
    private static final int TW = 512, TH = 288;

    private static float light(float x, float y) {
        float t = Math.max(0, 1 - x * x - y * y);
        return t * t;
    }

    private static void prepareGlass() {
        if (glassReady) return;
        BufferedImage img = new BufferedImage(TW, TH, BufferedImage.TYPE_INT_ARGB);
        Random grain = new Random(41);
        for (int y = 0; y < TH; y++) for (int x = 0; x < TW; x++) {
            float u = (float) x / TW, v = (float) y / TH;
            float shine = 23 * light((u - 0.26f) * 2, (v + 0.04f) * 1.45f)
                + 16 * light((u - 0.97f) * 2.8f, (v - 0.36f) * 1.55f)
                + 9 * light((u - 0.06f) * 3, (v - 0.83f) * 2);
            int l = Math.round(4 + shine + 3 * grain.nextFloat());
            int dx = Math.max(0, 7 - Math.min(x, TW - 1 - x));
            int dy = Math.max(0, 7 - Math.min(y, TH - 1 - y));
            int a = Math.clamp((62 - dx * dx - dy * dy) * 17, 0, 255);
            img.setRGB(x, y, (a << 24) | (l * 0x010101 + 0x0102));
        }
        Minecraft.getInstance().getTextureManager().register(GLASS_ID, new DynamicTexture(img));
        glassReady = true;
    }

    static void glass(Canvas c, int x, int y, int w, int h) {
        prepareGlass();
        for (int i = 9; i > 0; i -= 3)
            ClickGuiScreen.roundedSurface(c, x - i, y - i + 2, w + i * 2, h + i * 2, 11 + i,
                0x0D000000, 0x21000000);
        ClickGuiScreen.roundedSurface(c, x - 1, y - 1, w + 2, h + 2, 12, 0x2BFFFFFF, 0x0CFFFFFF);
        int alpha = Math.round(GuiSettings.TRANSLUCENCY.flt() * 2.4f);
        c.blit(GLASS_ID, x, y, w, h, (alpha << 24) | 0xFFFFFF);
    }

    static void dim(Canvas c, int w, int h) {
        int dim = Math.round(GuiSettings.DIM.flt() * 1.8f);
        UiAtlas.gradient(c, 0, 0, w, h, (dim << 24) | 0x08090A, (dim << 24) | 0x010102);
    }
}
