package dev.pitufos.client.modules.combat;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Way of enemies with a mace through the air and on the ground, and what they can hit from there. shortcut: not while they glide, since {@link Track} knows falls only. */
public final class MacePrediction extends Module {
    private static final String OUTLINE = "Outline", BOX = "Box", BOTH = "Both";
    /** What a mace hit reaches, and how far around it a smash knocks others back. */
    private static final double REACH = 3, KNOCKBACK = 3.5;
    private static final double HALF_WIDTH = 0.3, HEIGHT = 1.8, LIFT = 0.05;
    /** Opacity of the filled box, in 1/256 of its color's own. */
    private static final int FILL = 70;
    /** The points of a circle with radius 1. */
    private static final double[] COS = new double[33], SIN = new double[33];

    static {
        for (int i = 0; i < COS.length; i++) {
            COS[i] = Math.cos(Math.PI * 2 * i / (COS.length - 1));
            SIN[i] = Math.sin(Math.PI * 2 * i / (COS.length - 1));
        }
    }

    private record Flight(List<Vec3> path, boolean air, boolean danger) {}

    { addBindMode(); }

    private final ModeSetting mode = add(new ModeSetting("Mode", OUTLINE, OUTLINE, BOX, BOTH).desc("How the landing is drawn."));
    private final BoolSetting airPath = add(new BoolSetting("Predict Air Path", true).desc("Line of the flight to the landing."));
    private final NumberSetting airTime = add(new NumberSetting("Max Air Prediction", 5000, 250, 10000, 250).whole().suffix(" ms").desc("How far ahead a flight is followed."));
    private final ColorSetting airColor = add(new ColorSetting("Air Path Color", "#FFE08A"));
    private final ColorSetting landingColor = add(new ColorSetting("Air Landing Color", "#6CFF8F"));
    private final BoolSetting groundPath = add(new BoolSetting("Predict Ground Path", true).desc("Line of the way on the ground."));
    private final NumberSetting groundTime = add(new NumberSetting("Ground Prediction", 300, 50, 1000, 50).whole().suffix(" ms").desc("How far ahead someone on the ground is followed."));
    private final ColorSetting groundColor = add(new ColorSetting("Ground Path Color", "#8AB8FF"));
    private final BoolSetting circles = add(new BoolSetting("Range Circles", true).desc("Circles around the player and around the landing."));
    private final ColorSetting inner = add(new ColorSetting("Circle Inner", "#FF2020").desc("What a mace hit reaches: 3 blocks."));
    private final ColorSetting outer = add(new ColorSetting("Circle Outer", "#6CFF8F").desc("Where a smash still knocks you back: 3.5 blocks."));
    private final NumberSetting circleAlpha = add(new NumberSetting("Circle Alpha", 255, 0, 255, 5).whole());

    { addExtras(); }

    private final BoolSetting onlyMace = add(new BoolSetting("Only With Mace", true)
        .desc("Only enemies with a mace in hand. Off: every enemy, since they can swap to it last."));
    private final NumberSetting range = add(new NumberSetting("Range", 40, 8, 64, 4).suffix(" blocks"));
    private final ColorSetting dangerColor = add(new ColorSetting("Danger Color", "#FF5555").desc("Of the landing, when you stand inside the inner circle."));
    private final NumberSetting width = add(new NumberSetting("Line Width", 2, 0.5, 8, 0.5));

    /** Rebuilt every tick. */
    private final List<Flight> flights = new ArrayList<>();

    public MacePrediction() {
        super("MacePrediction", "Shows where enemies with a mace will land and whether they reach you.", Category.COMBAT, "Spear x Mace");
        airTime.visibleWhen(airPath::on);
        airColor.visibleWhen(airPath::on);
        landingColor.visibleWhen(airPath::on);
        groundTime.visibleWhen(groundPath::on);
        groundColor.visibleWhen(groundPath::on);
        inner.visibleWhen(circles::on);
        outer.visibleWhen(circles::on);
        circleAlpha.visibleWhen(circles::on);
        Layers.onRelease(Layers.Layer.WORLD, flights::clear);
    }

    @Override public void onDisable() { flights.clear(); }

    @Override
    public void onTick() {
        flights.clear();
        var p = mc.player;
        if (p == null || mc.level == null) return;
        for (Player other : mc.level.players()) {
            boolean air = !other.onGround();
            if (!(air ? airPath : groundPath).on() || !CombatRules.enemy(p, other) || other.isFallFlying() || other.distanceToSqr(p) > range.dbl() * range.dbl()
                || onlyMace.on() && !other.getMainHandItem().is(Items.MACE) && !other.getOffhandItem().is(Items.MACE)) continue;
            var way = Track.of(other);
            List<Vec3> points = new ArrayList<>();
            Vec3 last = other.position();
            points.add(last);
            for (int tick = 1, end = CombatRules.ticks(air ? airTime : groundTime); tick <= end; tick++) {
                Vec3 at = other.position().add(way.apply(tick));
                boolean landed = air && at.y == last.y && tick > 1;
                points.add(last = at);
                if (landed) break;
            }
            if (air && points.getFirst().distanceToSqr(last) < 0.01) continue; // no news from the server
            double x = p.getX() - last.x, z = p.getZ() - last.z, reach = REACH + HALF_WIDTH;
            flights.add(new Flight(points, air, x * x + z * z <= reach * reach && Math.abs(p.getY() - last.y) <= REACH));
        }
    }

    @Override
    public void onRender3d(LevelRenderContext ctx) {
        if (flights.isEmpty()) return;
        var batch = Render3D.begin(ctx, EspDraw.cameraPos(), true);
        for (int f = 0; f < flights.size(); f++) {
            Flight flight = flights.get(f);
            int line = flight.air ? airColor.argb() : groundColor.argb();
            for (int i = 1; i < flight.path.size(); i++) {
                Vec3 a = flight.path.get(i - 1), b = flight.path.get(i);
                batch.line(a.x, a.y, a.z, b.x, b.y, b.z, line, width.flt());
            }
            Vec3 end = flight.path.getLast();
            if (flight.air) {
                int paint = flight.danger ? dangerColor.argb() : landingColor.argb();
                if (!mode.is(BOX)) batch.outline(end.x - HALF_WIDTH, end.y, end.z - HALF_WIDTH, end.x + HALF_WIDTH, end.y + HEIGHT, end.z + HALF_WIDTH, paint, width.flt());
                if (!mode.is(OUTLINE)) batch.fill(end.x - HALF_WIDTH, end.y, end.z - HALF_WIDTH, end.x + HALF_WIDTH, end.y + HEIGHT, end.z + HALF_WIDTH, faded(paint, FILL));
            }
            if (!circles.on()) continue;
            Vec3 start = flight.path.getFirst();
            circles(batch, start);
            if (end.distanceToSqr(start) > 0.01) circles(batch, end);
        }
        batch.draw();
    }

    private void circles(Render3D.Batch batch, Vec3 at) {
        circle(batch, at, REACH, faded(inner.argb(), circleAlpha.intValue() + 1));
        circle(batch, at, KNOCKBACK, faded(outer.argb(), circleAlpha.intValue() + 1));
    }

    private void circle(Render3D.Batch batch, Vec3 at, double radius, int paint) {
        for (int i = 1; i < COS.length; i++)
            batch.line(at.x + COS[i - 1] * radius, at.y + LIFT, at.z + SIN[i - 1] * radius, at.x + COS[i] * radius, at.y + LIFT, at.z + SIN[i] * radius, paint, width.flt());
    }

    /** {@code argb} with {@code part} of 256 of its opacity. */
    private static int faded(int argb, int part) { return (argb >>> 24) * part >> 8 << 24 | argb & 0xFFFFFF; }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, x, y, w, () -> {
            int floor = y + Preview.FLOOR + 4;
            float land = x + w * 0.68f, half = 8;
            if (circles.on()) {
                Preview.ring(c, land, floor, 34, faded(inner.argb(), circleAlpha.intValue() + 1), width.flt());
                Preview.ring(c, land, floor, 42, faded(outer.argb(), circleAlpha.intValue() + 1), width.flt());
            }
            Preview.doll(c, x + 24, y + 44, 1);
            if (airPath.on()) {
                Preview.arc(c, x + 24, y + 44, land, floor, 26, airColor.argb(), width.flt());
                int paint = landingColor.argb();
                if (!mode.is(OUTLINE)) c.fill((int) (land - half), floor - 32, (int) (land + half), floor, faded(paint, FILL));
                if (!mode.is(BOX)) {
                    Preview.line(c, land - half, floor, land + half, floor, paint, width.flt());
                    Preview.line(c, land - half, floor - 32, land + half, floor - 32, paint, width.flt());
                    Preview.line(c, land - half, floor - 32, land - half, floor, paint, width.flt());
                    Preview.line(c, land + half, floor - 32, land + half, floor, paint, width.flt());
                }
            }
            if (groundPath.on()) Preview.line(c, x + 10, floor, x + 46, floor, groundColor.argb(), width.flt());
        });
    }
}
