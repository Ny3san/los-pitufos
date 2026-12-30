package dev.pitufos.client.gui;

import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.render.Colors;
import java.awt.image.BufferedImage;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.DynamicTexture;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

/** The falling petals of the second menu; the dark glass, fog and dust of the first. The item picker has the glass as well. */
final class Backdrop {
    private static final Identifier GLASS_ID = new Identifier("pitufosclient", "dynamic/glass");
    private static final Identifier FOG_ID = new Identifier("pitufosclient", "dynamic/fog");
    private static boolean glassReady, fogReady;

    static void release() {
        if (glassReady) Minecraft.getInstance().getTextureManager().close(GLASS_ID);
        if (fogReady) Minecraft.getInstance().getTextureManager().close(FOG_ID);
        glassReady = fogReady = false;
    }

    /** x, y, fall, sway, phase, turning speed, size, alpha. */
    private final float[][] petals = new float[46][];
    /** x, y, their speeds, phase, twinkle, size. */
    private final float[][] dust = new float[54][];
    private float time;

    // fog blobs: x, y (0..1), radius (fraction of the larger screen side), alpha, drift speed, phase
    private static final float[][] BLOBS = {
        {0.50f, 0.52f, 0.62f, 0.20f, 0.10f, 0.0f},
        {0.18f, 0.22f, 0.50f, 0.15f, 0.07f, 1.7f},
        {0.85f, 0.30f, 0.55f, 0.16f, 0.08f, 3.1f},
        {0.72f, 0.88f, 0.58f, 0.16f, 0.06f, 4.6f},
        {0.12f, 0.85f, 0.45f, 0.09f, 0.09f, 2.3f},
    };

    Backdrop() {
        Random r = new Random(7);
        for (int i = 0; i < petals.length; i++) {
            float near = r.nextFloat(); // the big ones fall faster and show more
            petals[i] = new float[] {r.nextFloat(), r.nextFloat(), 0.022f + near * 0.03f, 0.008f + r.nextFloat() * 0.014f, r.nextFloat() * 6.28f,
                (r.nextFloat() - 0.5f) * 1.6f, 1.4f + near * 1.9f, 0.35f + near * 0.5f};
        }
        for (int i = 0; i < dust.length; i++) {
            float roll = r.nextFloat();
            dust[i] = new float[] {r.nextFloat(), r.nextFloat(), (r.nextFloat() - 0.5f) * 0.006f, -0.002f - r.nextFloat() * 0.006f,
                r.nextFloat() * 6.28f, 0.4f + r.nextFloat() * 1.4f, roll < 0.06f ? 3 : roll < 0.35f ? 2 : 1};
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
        int panel = GuiSettings.panel();
        ClickGuiScreen.roundedSurface(c, x, y, w, h, 11, Colors.alpha(panel, alpha / 2), Colors.alpha(panel, alpha / 2));
    }

    private static void prepareFog() {
        if (fogReady) return;
        int s = 64;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
            double t = Math.max(0, 1 - Math.hypot((x + 0.5) / s * 2 - 1, (y + 0.5) / s * 2 - 1));
            img.setRGB(x, y, (int) Math.round(t * t * (3 - 2 * t) * 255) << 24 | 0xFFFFFF); // smoothstep falloff
        }
        var textures = Minecraft.getInstance().getTextureManager();
        textures.register(FOG_ID, new DynamicTexture(img));
        textures.bind(FOG_ID);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        fogReady = true;
    }

    private static void glow(Canvas c, int cx, int cy, int r, int argb) { c.blit(FOG_ID, cx - r, cy - r, r * 2, r * 2, argb); }

    static void mesh(Canvas c, int w, int h, int accent, float dim) {
        prepareFog();
        glow(c, w / 5, h / 5, w / 2, Colors.alpha(accent, Math.round(35 * dim)));
        glow(c, w * 4 / 5, h * 3 / 4, w / 2, Colors.alpha(accent, Math.round(21 * dim)));
    }

    void render(Canvas c, int w, int h, float dt, float fade) {
        time += dt;
        int big = Math.max(w, h);
        if (GuiSettings.FOG.on()) {
            prepareFog();
            for (float[] b : BLOBS) {
                float ox = (float) Math.sin(time * b[4] + b[5]) * 0.07f;
                float oy = (float) Math.cos(time * b[4] * 0.8f + b[5]) * 0.05f;
                int a = Math.round(b[3] * 40 * fade);
                glow(c, Math.round((b[0] + ox) * w), Math.round((b[1] + oy) * h), Math.round(b[2] * big), (a << 24) | 0xA9B0B5);
            }
        }
        if (GuiSettings.PARTICLES.on()) {
            for (float[] d : dust) {
                d[0] += d[2] * dt;
                d[1] += d[3] * dt;
                if (d[1] < -0.02f) {
                    d[1] = 1.02f;
                    d[0] = (d[0] + 0.37f) % 1;
                }
                if (d[0] < -0.02f) d[0] = 1.02f;
                else if (d[0] > 1.02f) d[0] = -0.02f;
                float shine = 0.11f + 0.09f * (float) Math.sin(time * d[5] + d[4]);
                int x = Math.round(d[0] * w), y = Math.round(d[1] * h), s = (int) d[6] + 1;
                UiAtlas.sprite(c, Icons.GLOW.ordinal(), x - s, y - s, s * 2, (Math.round(125 * shine * fade) << 24) | 0xF2F4F6);
            }
        }
    }

    static void dim(Canvas c, int w, int h) {
        int dim = Math.round(GuiSettings.DIM.flt() * 1.8f);
        UiAtlas.gradient(c, 0, 0, w, h, (dim << 24) | 0x08090A, (dim << 24) | 0x010102);
    }
}
