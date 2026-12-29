package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.render.Skeleton;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.entity.Entity;
import net.minecraft.resource.Identifier;
import net.minecraft.entity.living.player.PlayerEntity;

/** Marks other players with a glow, a box, a flat frame or their bones. */
public final class PlayerESP extends Module {
    private static final int CARD = 104, WHITE = 0xFFFFFFFF;
    /** Mixin state: the armor being drawn belongs to the outline, in one color. */
    public static boolean outlining;
    private static PlayerESP instance;
    private final HeaderSetting hStyle = add(new HeaderSetting("Style"));
    private final ModeSetting shape = add(new ModeSetting("Mode", "Glow", "Glow", "Box", "Fill", "Both", "2D", "Skeleton")
        .desc("Glow: outline around the model. Box, Fill, Both: 3D box. 2D: flat frame facing you. Skeleton: the bones in their pose."));
    private final ModeSetting look = add(new ModeSetting("Glow Look", "Aura", "Aura", "Line")
        .desc("Aura: soft light around the outline and a light fill. Line: the vanilla outline."));
    private final NumberSetting width = add(new NumberSetting("Line Width", 1.5, 0.5, 8, 0.5));
    private final NumberSetting opacity = add(new NumberSetting("Fill Opacity", 0.3, 0.01, 1, 0.01));
    private final BoolSetting healthBar = add(new BoolSetting("Health Bar", false).desc("Next to the player."));
    private final ModeSetting mode = add(new ModeSetting("Color Mode", "Custom", "Custom", "Health", "Distance")
        .desc("Health and distance go from red to green. Teammates and friends keep their color."));
    private final ColorSetting playerColor = add(new ColorSetting("Player Color", "#FFFFFF"));
    private final HeaderSetting hPlayers = add(new HeaderSetting("Players"));
    private final NumberSetting range = add(new NumberSetting("Range", 96, 16, 512, 8).suffix("m")
        .desc("Only players loaded by the client can appear."));
    private final PlayerFilter filter = new PlayerFilter();
    /** The outline shader the game has loaded is the aura. */
    private boolean auraLoaded;

    public PlayerESP() {
        super("PlayerESP", "Marks other players through walls.", Category.VISUAL, "ESP");
        instance = this;
        filter.rows.forEach(this::add);
        look.visibleWhen(() -> shape.is("Glow"));
        width.visibleWhen(() -> !shape.is("Glow") && !shape.is("Fill"));
        opacity.visibleWhen(this::filled);
        playerColor.visibleWhen(() -> mode.is("Custom"));
    }

    private boolean filled() { return shape.is("Fill") || shape.is("Both"); }
    private static int healthColor(float t) { return Colors.lerp(0xFFFF394C, 0xFF42FF83, t) | 0xFF000000; }

    private int colorOf(PlayerEntity p, double distance) {
        return filter.color(p, mode.is("Health") ? healthColor(p.getHealth() / p.getMaxHealth())
            : mode.is("Distance") ? healthColor((float) (distance / range.dbl())) : playerColor.argb());
    }

    // ---- glow, called by WorldRendererMixin and LivingEntityRendererMixin

    public static boolean glows() { return instance != null && instance.isEnabled() && instance.shape.is("Glow") && mc.player != null; }

    /** 0 to leave the entity out. */
    public static int glowColor(Entity e) {
        PlayerESP m = instance;
        if (!(e instanceof PlayerEntity p) || !m.filter.shows(p)) return 0;
        double distance = Math.sqrt(EspDraw.view().dist2(p.x, p.y, p.z));
        return distance > m.range.dbl() ? 0 : m.colorOf(p, distance) | 0xFF000000;
    }

    public static boolean aura() { return glows() && instance.look.is("Aura"); }

    // ---- the picture above the settings, as in the 26.2 version

    @Override public int previewHeight() { return CARD + 4; }

    private static void rect(Canvas c, int l, int t, int r, int b, int color) { ClickGuiScreen.roundedSurface(c, l, t, r - l, b - t, 0, color, color); }

    private static void bones(Canvas c, int x, int y, int stroke, int color) {
        rect(c, x, y - 26, x + stroke, y + 5, color);
        rect(c, x - 10, y - 13, x + 10, y - 13 + stroke, color);
        rect(c, x - 4, y + 5, x + 4, y + 5 + stroke, color);
        for (int side = -1; side <= 1; side += 2) {
            rect(c, x + side * 10, y - 13, x + side * 10 + stroke, y + 7, color);
            rect(c, x + side * 4, y + 5, x + side * 4 + stroke, y + 27, color);
        }
    }

    /** The front of the player's skin, head to feet in 64 gui pixels. */
    private static void skin(Canvas c, int cx, int top) {
        Identifier s = mc.player.getSkinTextureLocation();
        c.part(s, cx - 8, top, 8, 8, 8, 8, WHITE);
        c.part(s, cx - 8, top + 16, 20, 20, 8, 12, WHITE);
        c.part(s, cx - 16, top + 16, 44, 20, 4, 12, WHITE);
        c.part(s, cx + 8, top + 16, 36, 52, 4, 12, WHITE);
        c.part(s, cx - 8, top + 40, 4, 20, 4, 12, WHITE);
        c.part(s, cx, top + 40, 20, 52, 4, 12, WHITE);
    }

    @Override public void drawPreview(Canvas c, int x, int y, int w, int mouseX, int mouseY) {
        int cx = x + w / 2, cy = y + CARD / 2, l = cx - 19, r = cx + 19, t = cy - 32, b = cy + 32;
        int color = mode.is("Custom") ? playerColor.argb() : healthColor(0.8f);
        ClickGuiScreen.roundedSurface(c, x, y, w, CARD, 7, mouseY >= 0 && mouseY < CARD ? 0xFF343539 : 0xFF222326, 0xFF101113);
        if (filled()) rect(c, l, t, r, b, Colors.mulAlpha(color, opacity.flt()));
        if (shape.is("Glow")) for (int i = look.is("Aura") ? 3 : 1; i > 0; i--) {
            int glow = Colors.mulAlpha(color, 0.12f);
            ClickGuiScreen.roundedSurface(c, cx - 17 - i * 3, cy - 32 - i * 3, 34 + i * 6, 64 + i * 6, 12, glow, glow);
        }
        if (mc.player != null) skin(c, cx, t);
        int stroke = Math.max(1, Math.round(width.flt()));
        if (shape.is("Skeleton")) bones(c, cx, cy, stroke, color);
        else if (!shape.is("Glow") && !shape.is("Fill")) {
            rect(c, l, t, r, t + stroke, color);
            rect(c, l, b - stroke, r, b, color);
            rect(c, l, t, l + stroke, b, color);
            rect(c, r - stroke, t, r, b, color);
        }
        if (healthBar.on()) {
            rect(c, l - 6, t, l - 3, b, 0xFF394055);
            rect(c, l - 6, t + (b - t) / 5, l - 3, b, healthColor(0.8f));
        }
    }

    private void loadShader() {
        if (auraLoaded == aura()) return;
        auraLoaded = !auraLoaded;
        mc.worldRenderer.loadEntityOutline();
    }

    @Override public void onTick() { loadShader(); }
    @Override public void onDisable() { loadShader(); }

    @Override public void onRender3d() {
        boolean skeleton = shape.is("Skeleton"), flat = shape.is("2D"), box = shape.is("Box") || filled();
        if (!skeleton && !flat && !box && !healthBar.on()) return;
        double limit = range.dbl();
        EspDraw.View view = EspDraw.view();
        double len = Math.max(1e-4, Math.hypot(view.fx, view.fz)), sideX = -view.fz / len, sideZ = view.fx / len;
        Render3D.begin(true, width.flt());
        for (int i = 0; i < mc.world.players.size(); i++) {
            PlayerEntity p = mc.world.players.get(i);
            double x = EspDraw.x(p), y1 = EspDraw.y(p), y2 = y1 + p.height, z = EspDraw.z(p), distance = Math.sqrt(view.dist2(x, (y1 + y2) * 0.5, z));
            if (distance > limit || !view.onScreen(x, (y1 + y2) * 0.5, z, 2) || !filter.shows(p)) continue;
            int color = colorOf(p, distance);
            double wide = p.width / 2;
            if (skeleton) Skeleton.draw(p, color);
            if (box && !shape.is("Fill")) Render3D.outline(x - wide, y1, z - wide, x + wide, y2, z + wide, color);
            if (filled()) Render3D.fill(x - wide, y1, z - wide, x + wide, y2, z + wide, Colors.mulAlpha(color, opacity.flt()));
            double half = wide + 0.1;
            if (flat) frame(x - sideX * half, z - sideZ * half, x + sideX * half, z + sideZ * half, y1, y2, color);
            if (healthBar.on()) {
                float health = Math.max(0, Math.min(1, p.getHealth() / p.getMaxHealth()));
                double near = half + 0.06, far = near + 0.07, level = y1 + (y2 - y1) * health;
                Render3D.face(x - sideX * far, z - sideZ * far, x - sideX * near, z - sideZ * near, level, y2, 0xB0101216);
                Render3D.face(x - sideX * far, z - sideZ * far, x - sideX * near, z - sideZ * near, y1, level, healthColor(health));
            }
        }
        Render3D.end();
    }

    private static void frame(double lx, double lz, double hx, double hz, double y1, double y2, int color) {
        Render3D.line(lx, y1, lz, hx, y1, hz, color);
        Render3D.line(lx, y2, lz, hx, y2, hz, color);
        Render3D.line(lx, y1, lz, lx, y2, lz, color);
        Render3D.line(hx, y1, hz, hx, y2, hz, color);
    }
}
