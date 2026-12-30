package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.*;
import dev.pitufos.client.setting.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Marks other players with a glow, a box, a flat frame or their bones. */
public final class PlayerESP extends Module {
    private static final int CARD = 104;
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

    private final TargetSet targets = new TargetSet();
    private final TargetRenderer.Style draw = new TargetRenderer.Style();
    private final Skeleton bones = new Skeleton();
    private final int[] palette = {0, 0, 0, TargetRenderer.ENABLED | TargetRenderer.DYE_OUTLINE | TargetRenderer.DYE_FILL};
    private PlayerSkinWidget preview;

    public PlayerESP() {
        super("PlayerESP", "Marks other players through walls.", Category.VISUAL, "ESP");
        instance = this;
        filter.rows.forEach(this::add);
        look.visibleWhen(() -> shape.is("Glow"));
        width.visibleWhen(() -> !shape.is("Glow") && !shape.is("Fill"));
        opacity.visibleWhen(this::filled);
        playerColor.visibleWhen(() -> mode.is("Custom"));
        draw.walls = true;
        Layers.onRelease(Layers.Layer.GUI, () -> preview = null);
        Layers.onRelease(Layers.Layer.WORLD, this::release);
    }

    private boolean filled() { return shape.is("Fill") || shape.is("Both"); }

    private void release() {
        targets.release();
        bones.release();
    }

    @Override public void onDisable() { release(); }

    private static int healthColor(float t) { return Colors.lerp(0xFFFF394C, 0xFF42FF83, Math.clamp(t, 0f, 1f)) | 0xFF000000; }

    private int colorOf(Player p, double distance) {
        return filter.color(p, mode.is("Health") ? healthColor(p.getHealth() / p.getMaxHealth())
            : mode.is("Distance") ? healthColor((float) (distance / range.dbl())) : playerColor.argb());
    }

    /** Outline colour for the glow shader, 0 to leave the entity alone. Called by EntityRendererMixin. */
    public static int glowColor(Entity e) {
        PlayerESP m = instance;
        if (m == null || !m.isEnabled() || !m.shape.is("Glow") || mc.player == null || !(e instanceof Player p) || !m.filter.shows(p)) return 0;
        double distance = EspDraw.cameraPos().distanceTo(p.position());
        return distance > m.range.dbl() ? 0 : m.colorOf(p, distance) | 0xFF000000;
    }

    /**
     * The outline pass draws the aura instead of vanilla's line. Not while resources load: the injected DLL brings the shader with
     * that reload, and a missing one makes the game throw out the player's resource packs.
     */
    public static boolean aura() { return instance != null && instance.isEnabled() && instance.shape.is("Glow") && instance.look.is("Aura") && mc.gui.overlay() == null; }

    @Override public void onRender3d(LevelRenderContext ctx) {
        if (mc.level == null || mc.player == null) return;
        boolean skeleton = shape.is("Skeleton"), flat = shape.is("2D"), box = shape.is("Box") || filled();
        if (!skeleton && !flat && !box && !healthBar.on()) return;
        var players = mc.level.players();
        targets.clear();
        double back = 1.0 - mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), limit = range.dbl();
        EspDraw.View view = EspDraw.view();
        Render3D.Batch batch = skeleton || flat || healthBar.on() ? Render3D.begin(ctx, view.cam, true) : null;
        double len = Math.max(1e-4, Math.hypot(view.fx(), view.fz())), sideX = -view.fz() / len, sideZ = view.fx() / len;
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            // the bounds of the current pose, moved to where the model is drawn
            var b = p.getBoundingBox();
            double dx = (p.xOld - p.getX()) * back, dy = (p.yOld - p.getY()) * back, dz = (p.zOld - p.getZ()) * back;
            double x = (b.minX + b.maxX) * 0.5 + dx, y1 = b.minY + dy, y2 = b.maxY + dy, z = (b.minZ + b.maxZ) * 0.5 + dz;
            double distance = Math.sqrt(view.dist2(x, (y1 + y2) * 0.5, z));
            if (distance > limit || !view.onScreen(x, (y1 + y2) * 0.5, z, 2) || !filter.shows(p)) continue;
            int color = colorOf(p, distance);
            if (skeleton) bones.draw(batch, p, color, width.flt());
            if (box) targets.add(b.minX + dx, y1, b.minZ + dz, b.maxX + dx, y2, b.maxZ + dz, 0, color);
            double half = (b.maxX - b.minX) * 0.5 + 0.1;
            if (flat) frame(batch, x - sideX * half, z - sideZ * half, x + sideX * half, z + sideZ * half, y1, y2, color);
            if (healthBar.on()) {
                float health = Math.clamp(p.getHealth() / p.getMaxHealth(), 0f, 1f);
                double near = half + 0.06, far = near + 0.07;
                batch.face(x - sideX * far, z - sideZ * far, x - sideX * near, z - sideZ * near, y1 + (y2 - y1) * health, y2, 0xB0101216);
                batch.face(x - sideX * far, z - sideZ * far, x - sideX * near, z - sideZ * near, y1, y1 + (y2 - y1) * health, healthColor(health));
            }
        }
        if (batch != null) batch.draw();
        if (targets.size() == 0) return;
        palette[0] = 0xFF000000;
        palette[1] = Colors.mulAlpha(0xFF000000, opacity.flt());
        draw.outline = !shape.is("Fill");
        draw.fill = filled();
        draw.lineWidth = width.flt();
        draw.range = limit;
        TargetRenderer.draw(ctx, targets, palette, draw);
    }

    private void frame(Render3D.Batch batch, double lx, double lz, double hx, double hz, double y1, double y2, int color) {
        float w = width.flt();
        batch.line(lx, y1, lz, hx, y1, hz, color, w);
        batch.line(lx, y2, lz, hx, y2, hz, color, w);
        batch.line(lx, y1, lz, lx, y2, lz, color, w);
        batch.line(hx, y1, hz, hx, y2, hz, color, w);
    }

    // ---- the picture above the settings

    @Override public int previewHeight(HeaderSetting page) { return page == hStyle ? CARD + 4 : 0; }

    public void rotatePreview(MouseButtonEvent click, double dx, double dy) {
        if (preview != null) preview.mouseDragged(click, dx, dy);
    }

    private static void bones(GuiGraphicsExtractor c, int x, int y, int stroke, int color) {
        c.fill(x, y - 26, x + stroke, y + 5, color);
        c.fill(x - 10, y - 13, x + 10, y - 13 + stroke, color);
        c.fill(x - 4, y + 5, x + 4, y + 5 + stroke, color);
        for (int side = -1; side <= 1; side += 2) {
            c.fill(x + side * 10, y - 13, x + side * 10 + stroke, y + 7, color);
            c.fill(x + side * 4, y + 5, x + side * 4 + stroke, y + 27, color);
        }
    }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        int cx = x + w / 2, cy = y + CARD / 2, l = cx - 19, r = cx + 19, t = cy - 32, b = cy + 32;
        int color = mode.is("Custom") ? playerColor.argb() : healthColor(0.8f);
        Preview.picture(c, "night", x, y, w, CARD);
        if (mouseY >= 0 && mouseY < CARD) ClickGuiScreen.roundedSurface(c, x, y, w, CARD, 7, 0x18FFFFFF, 0x08FFFFFF, 0);
        if (filled()) c.fill(l, t, r, b, Colors.mulAlpha(color, opacity.flt()));
        if (shape.is("Glow")) for (int i = look.is("Aura") ? 3 : 1; i > 0; i--) {
            int glow = Colors.mulAlpha(color, 0.12f);
            ClickGuiScreen.roundedSurface(c, cx - 17 - i * 3, cy - 32 - i * 3, 34 + i * 6, 64 + i * 6, 12, glow, glow, 0);
        }
        if (mc.player != null) {
            // Vanilla skin pictures use absolute GUI coordinates, ignoring the drawer's pose.
            var pose = c.pose();
            int size = Math.max(1, Math.round(64 * pose.m00()));
            if (preview == null) preview = new PlayerSkinWidget(size, size, mc.getEntityModels(), () -> mc.player.getSkin());
            preview.setRectangle(size, size, Math.round(cx * pose.m00() + pose.m20()) - size / 2,
                    Math.round(cy * pose.m11() + pose.m21()) - size / 2);
            preview.extractRenderState(c, -1, -1, 0);
        }
        int stroke = Math.max(1, Math.round(width.flt() / (mc.getWindow().getGuiScale() * c.pose().m00())));
        if (shape.is("Skeleton")) bones(c, cx, cy, stroke, color);
        else if (!shape.is("Glow") && !shape.is("Fill")) {
            c.fill(l, t, r, t + stroke, color);
            c.fill(l, b - stroke, r, b, color);
            c.fill(l, t, l + stroke, b, color);
            c.fill(r - stroke, t, r, b, color);
        }
        if (healthBar.on()) {
            c.fill(l - 6, t, l - 3, b, 0xFF394055);
            c.fill(l - 6, t + (b - t) / 5, l - 3, b, healthColor(0.8f));
        }
    }
}
