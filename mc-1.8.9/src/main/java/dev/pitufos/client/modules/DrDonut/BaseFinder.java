package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.DrDonut.BaseClues.Group;
import dev.pitufos.client.modules.DrDonut.BaseClues.Kind;
import dev.pitufos.client.modules.DrDonut.BaseClues.Marker;
import dev.pitufos.client.modules.misc.AntiBot;
import dev.pitufos.client.render.ChunkScan;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.FinderPanel;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/** Adds up what players leave in a chunk. Every clue has its points, see {@link Kind}. */
public final class BaseFinder extends Module {
    private final HeaderSetting hSearch = add(new HeaderSetting("Search"));
    private final NumberSetting minScore = add(new NumberSetting("Min Score", 6, 0, 50, 1).whole().desc("Minimum total points. Live players always appear."));
    private final ModeSetting sensitivity = add(new ModeSetting("Sensitivity", "All", "All", "Low", "Medium", "High")
        .desc("Show one confidence band. Low is under 15, medium 15–29, high 30+."));
    private final HeaderSetting hInspection = add(new HeaderSetting("Inspect"));
    private final BoolSetting inspect = add(new BoolSetting("Look-to-inspect", true));
    private final BoolSetting discovery = add(new BoolSetting("Discovery panel", true).desc("Show the nearest find when not aiming."));
    private final ModeSetting alerts = add(new ModeSetting("Alerts", "Off", "Off", "Sound", "Chat"));
    private final NumberSetting alertCooldown = add(new NumberSetting("Alert Cooldown", 5, 1, 60, 1).whole().suffix("s"));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final BoolSetting render = add(new BoolSetting("Render", true));
    private final BoolSetting chunks = add(new BoolSetting("Chunk Boxes", true));
    private final BoolSetting blockMarkers = add(new BoolSetting("Block Markers", true));
    private final NumberSetting fillOpacity = add(new NumberSetting("Fill Opacity", 0.12, 0, 1, 0.01));
    private final NumberSetting range = add(new NumberSetting("Range", 128, 16, 256, 8).suffix("m"));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", true));
    private final HeaderSetting hLines = add(new HeaderSetting("Lines"));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false).desc("Draw a line from your crosshair to each chunk."));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final ColorSetting highlightColor = add(new ColorSetting("Highlight Color", "#A692FF"));
    private final BoolSetting[] signals = new BoolSetting[BaseClues.GROUPS.length];
    private final ColorSetting[] colors = new ColorSetting[BaseClues.GROUPS.length];

    private record Flag(int total, int level, Box box, List<Marker> clues) {}
    private static final String[] CONFIDENCE = {"LOW", "MEDIUM", "HIGH", "LIVE"};
    private static final long ALERT_GAP_MS = 4000;
    private boolean scanShafts, scanLights;
    private final ChunkScan<Marker> scanner = new ChunkScan<>(chunk -> BaseClues.scan(chunk, scanShafts, scanLights));
    private final List<Flag> flags = new ArrayList<>();
    private final Map<Long, Long> alertedChunks = new HashMap<>();
    private long alertAt;
    private int ticks;
    private Flag nearest;
    private ClientWorld world;

    public BaseFinder() {
        super("Base Finder", "Finds storage, farms, tunnels and underground players.", Category.DRDONUT, "Bases");
        alertCooldown.visibleWhen(() -> !alerts.is("Off"));
        chunks.visibleWhen(render::on);
        blockMarkers.visibleWhen(render::on);
        walls.visibleWhen(render::on);
        hLines.visibleWhen(render::on);
        tracers.visibleWhen(render::on);
        fillOpacity.visibleWhen(render::on);
        highlightColor.visibleWhen(() -> render.on() && chunks.on());
        for (Group group : BaseClues.GROUPS) {
            int i = group.ordinal();
            signals[i] = add(new BoolSetting("Find " + group.label, true));
            signals[i].visibleWhen(() -> false); // the switches above the rows, see drawPreview
            colors[i] = add(new ColorSetting(group.label + " Color", group.color));
        }
    }

    private boolean on(Kind kind) { return signals[kind.group.ordinal()].on(); }

    @Override public void onDisable() { release(); }

    private void release() {
        scanner.clear();
        flags.clear();
        alertedChunks.clear();
        nearest = null;
        world = null;
        ticks = 0;
        alertAt = 0;
    }

    private static long key(BlockPos pos) { return (long) (pos.getX() >> 4) << 32 | pos.getZ() >> 4 & 0xFFFFFFFFL; }
    private static BlockPos at(Entity e) { return new BlockPos(Math.floor(e.x), Math.floor(e.y), Math.floor(e.z)); }

    private boolean underground(BlockPos at) { return at.getY() < mc.world.getHeight(at).getY() - 5; }

    @Override public void onTick() {
        if (mc.world != world) {
            release();
            world = mc.world;
        }
        if (mc.player == null || mc.world == null || (ticks++ & (scanner.busy() ? 0 : 3)) != 0) return;
        boolean shafts = on(Kind.SHAFT), lights = on(Kind.HIDDEN);
        if (shafts && !scanShafts || lights && !scanLights) scanner.clear();
        scanShafts = shafts;
        scanLights = lights;

        BlockPos here = at(mc.player);
        int radius = Math.min(mc.options.viewDistance, (int) Math.ceil(range.dbl() / 16)) + 1;
        Map<Long, List<Marker>> byChunk = new HashMap<>();
        for (Marker marker : scanner.collect(mc.world, here.getX() >> 4, here.getZ() >> 4, radius)) add(byChunk, marker);
        if (on(Kind.DISPLAY)) for (Entity entity : mc.world.entities) {
            if ((entity instanceof ArmorStandEntity || entity instanceof ItemFrameEntity) && underground(at(entity))) merge(byChunk, new Marker(Kind.DISPLAY, 1, at(entity), entity.getShape(), null));
        }
        if (on(Kind.LIVE)) for (PlayerEntity other : mc.world.players) {
            if (other == mc.player || other.isSpectator() || AntiBot.isBot(other) || Friends.has(other) || !underground(at(other))) continue;
            add(byChunk, new Marker(Kind.LIVE, 1, at(other), other.getShape(), other.getGameProfile().getName()));
        }

        double limit = range.dbl() * range.dbl(), best = Double.POSITIVE_INFINITY;
        long now = System.currentTimeMillis();
        Flag alert = null;
        List<Long> fresh = new ArrayList<>();
        nearest = null;
        flags.clear();
        for (var entry : byChunk.entrySet()) {
            List<Marker> clues = entry.getValue();
            clues.removeIf(c -> !on(c.kind()) || mc.player.getSquaredDistanceToCenter(c.pos()) > limit);
            int total = 0, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
            boolean live = false;
            for (Marker c : clues) {
                total += c.points();
                live |= c.live();
                minY = Math.min(minY, c.pos().getY());
                maxY = Math.max(maxY, c.pos().getY());
            }
            if (clues.isEmpty() || !live && total < minScore.intValue()) continue;
            clues.sort((a, b) -> Integer.compare(b.points(), a.points()));
            int level = live ? 3 : total >= 30 ? 2 : total >= 15 ? 1 : 0;
            // live players always show
            if (!live && !sensitivity.is("All") && !sensitivity.get().equalsIgnoreCase(CONFIDENCE[level])) continue;
            BlockPos first = clues.get(0).pos();
            Flag flag = new Flag(total, level, BaseClues.chunkBox(first.getX() >> 4, first.getZ() >> 4, minY, maxY), clues);
            flags.add(flag);
            for (Marker clue : clues) {
                double distance = mc.player.getSquaredDistanceToCenter(clue.pos());
                if (distance >= best) continue;
                best = distance;
                nearest = flag;
            }
            if (alerts.is("Off")) continue;
            // a chunk already announced stays quiet for as long as it keeps being flagged
            if (alertedChunks.computeIfPresent(entry.getKey(), (k, last) -> now) != null) continue;
            fresh.add(entry.getKey());
            if (alert == null || total > alert.total()) alert = flag;
        }
        alertedChunks.values().removeIf(last -> now - last >= alertCooldown.intValue() * 1000L);
        // one notice for everything new, and none while the previous one is still up
        if (alert == null || now - alertAt < ALERT_GAP_MS) return;
        for (Long chunk : fresh) alertedChunks.put(chunk, now);
        alertAt = now;
        if (alerts.is("Sound")) {
            Donut.sound("random.orb");
            return;
        }
        BlockPos pos = alert.clues().get(0).pos();
        Donut.say("§dBase Finder§f: " + alert.clues().get(0).label() + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
            + " (" + alert.total() + " pts, " + CONFIDENCE[alert.level()] + ")" + (fresh.size() > 1 ? "  +" + (fresh.size() - 1) : ""));
    }

    private static void add(Map<Long, List<Marker>> byChunk, Marker marker) { byChunk.computeIfAbsent(key(marker.pos()), k -> new ArrayList<>()).add(marker); }

    /** One marker per kind per chunk: later ones only add to the count. */
    private static void merge(Map<Long, List<Marker>> byChunk, Marker marker) {
        List<Marker> clues = byChunk.computeIfAbsent(key(marker.pos()), k -> new ArrayList<>());
        for (int i = 0; i < clues.size(); i++) {
            Marker old = clues.get(i);
            if (old.kind() != marker.kind()) continue;
            clues.set(i, new Marker(old.kind(), old.count() + marker.count(), old.pos(), old.box(), null));
            return;
        }
        clues.add(marker);
    }

    private int color(Kind kind) { return colors[kind.group.ordinal()].argb(); }

    @Override public void onRender3d() {
        if (!render.on() || flags.isEmpty() || !chunks.on() && !blockMarkers.on()) return;
        Render3D.begin(walls.on(), 2);
        for (int i = 0; i < flags.size(); i++) {
            Flag flag = flags.get(i);
            if (chunks.on()) box(flag.box(), flag.level() == 3 ? color(Kind.LIVE) : highlightColor.argb(), 0.35f, true);
            if (blockMarkers.on()) for (int j = 0; j < flag.clues().size(); j++) box(flag.clues().get(j).box(), color(flag.clues().get(j).kind()), 1, !chunks.on());
        }
        Render3D.end();
    }

    private void box(Box b, int color, float opacity, boolean traced) {
        double x = (b.minX + b.maxX) / 2, y = (b.minY + b.maxY) / 2, z = (b.minZ + b.maxZ) / 2;
        if (traced && tracers.on()) EspDraw.tracer(x, y, z, walls.on(), color);
        if (!EspDraw.view().onScreen(x, y, z, 12 + (b.maxY - b.minY) / 2)) return;
        Render3D.outline(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, color);
        if (fillOpacity.dbl() > 0) Render3D.fill(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, Colors.mulAlpha(color, fillOpacity.flt() * opacity));
    }

    /** Along the crosshair to the box: 0 inside it, infinite when it is not in the way. */
    private static double distance(Box b) {
        var v = EspDraw.view();
        double near = 0, far = Double.POSITIVE_INFINITY;
        for (int axis = 0; axis < 3; axis++) {
            double from = axis == 0 ? v.x : axis == 1 ? v.y : v.z, step = axis == 0 ? v.fx : axis == 1 ? v.fy : v.fz;
            double a = ((axis == 0 ? b.minX : axis == 1 ? b.minY : b.minZ) - from) / step, c = ((axis == 0 ? b.maxX : axis == 1 ? b.maxY : b.maxZ) - from) / step;
            near = Math.max(near, Math.min(a, c));
            far = Math.min(far, Math.max(a, c));
        }
        return near <= far ? near : Double.POSITIVE_INFINITY;
    }

    private static double distance(BlockPos p) { return EspDraw.view().dist2(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    @Override public void onRenderHud(Canvas c) {
        if (nearest == null || mc.player == null || mc.screen != null) return;
        Flag selected = null;
        Marker focus = null;
        if (inspect.on()) {
            double best = Double.POSITIVE_INFINITY, bestChunk = Double.POSITIVE_INFINITY;
            for (Flag flag : flags) {
                if (chunks.on() && focus == null) {
                    double d = distance(flag.box());
                    if (d > 0 && d < bestChunk) {
                        bestChunk = d;
                        selected = flag;
                    }
                }
                for (Marker marker : flag.clues()) {
                    double d = distance(marker.box());
                    if (d < best) {
                        best = d;
                        selected = flag;
                        focus = marker;
                    }
                }
            }
        }
        boolean aimed = selected != null;
        if (!aimed && !discovery.on()) return;
        if (!aimed) selected = nearest;
        if (focus == null) for (Marker clue : selected.clues()) if (focus == null || distance(clue.pos()) < distance(focus.pos())) focus = clue;
        BlockPos pos = focus.pos();
        int accent = color(focus.kind()) | 0xFF000000, light = Colors.lerp(accent, 0xFFFFFFFF, 0.45f);
        UiAtlas.prepare();
        String title = focus.label() + (focus.live() ? "" : "  ×" + focus.count()), badge = CONFIDENCE[selected.level()];
        String coords = Math.round(Math.sqrt(distance(pos))) + " m   ·   X " + pos.getX() + "   Y " + pos.getY() + "   Z " + pos.getZ();
        int w = FinderPanel.width(c, title, coords, badge, 188), signals = selected.clues().size(), rows = aimed ? Math.min(4, signals - 1) : 0;
        int h = FinderPanel.HEADER + 22 + rows * 21;
        boolean beside = aimed && c.width / 2 >= w + 22;
        int x = beside ? c.width / 2 + 15 : 8, y = beside ? Math.max(6, (c.height - h) / 2) : 8;
        FinderPanel.header(c, x, y, w, h, focus.kind().icon, title, coords, badge, accent);
        int summary = y + FinderPanel.HEADER;
        UiAtlas.fill(c, x + 10, summary, x + w - 10, summary + 1, 0x25FFFFFF);
        String score = selected.total() + " pts   ·   " + signals + (signals == 1 ? " signal" : " signals"), count = flags.size() + (flags.size() == 1 ? " chunk" : " chunks");
        int right = x + w - 10 - UiAtlas.width(count, 1);
        UiAtlas.text(c, UiAtlas.fit(score, right - x - 16, 1.05f), x + 10, summary + 6, light, 1.05f);
        UiAtlas.text(c, count, right, summary + 6, 0xFFBBC4DA, 1);
        int row = 0;
        for (Marker clue : selected.clues()) {
            if (row == rows) break;
            if (clue == focus) continue;
            int ty = summary + 20 + row++ * 21;
            ClickGuiScreen.roundedSurface(c, x + 7, ty, w - 14, 19, 5, 0x10FFFFFF, 0x07FFFFFF);
            c.item(clue.kind().icon, x + 10, ty + 1);
            String qty = clue.live() ? "LIVE" : "×" + clue.count();
            int qx = x + w - 14 - UiAtlas.width(qty, 1.1f);
            UiAtlas.text(c, UiAtlas.fit(clue.label(), qx - x - 36, 1.1f), x + 31, ty + 5, 0xFFE4E8F2, 1.1f);
            UiAtlas.text(c, qty, qx, ty + 5, Colors.lerp(color(clue.kind()) | 0xFF000000, 0xFFFFFFFF, 0.45f), 1.1f);
        }
    }

    // ---- menu: what to look for

    private static final int ROW = 30, TOP = 24, ALL = 58;

    @Override public int previewHeight() { return TOP + ROW * signals.length; }

    @Override public void previewClick(int x, int y, int width) {
        if (y < TOP) {
            if (x < width - ALL || y < 1 || y >= 20) return;
            boolean all = true;
            for (BoolSetting s : signals) all &= s.on();
            for (BoolSetting s : signals) s.set(!all);
            return;
        }
        int i = (y - TOP) / ROW;
        if (i < signals.length && (y - TOP) % ROW < ROW - 3) signals[i].toggle();
    }

    @Override public void drawPreview(Canvas g, int x, int y, int w, int mouseX, int mouseY) {
        int enabled = 0;
        for (BoolSetting s : signals) if (s.on()) enabled++;
        UiAtlas.text(g, enabled + " of " + signals.length + " selected", x + 3, y + 6, 0xFFB4BED6, 0.94f);
        String action = enabled == signals.length ? "Clear all" : "Select all";
        boolean hot = mouseX >= w - ALL && mouseX < w && mouseY >= 1 && mouseY < 20;
        ClickGuiScreen.roundedSurface(g, x + w - ALL, y + 1, ALL, 19, 6, hot ? 0x47B9DAFF : 0x24B9DAFF, 0x14B9DAFF);
        UiAtlas.text(g, action, x + w - (ALL + UiAtlas.width(action, 0.92f)) / 2, y + 6, 0xFFD6E9FF, 0.92f);
        for (Group group : BaseClues.GROUPS) {
            int i = group.ordinal(), ty = y + TOP + i * ROW, rgb = colors[i].argb() | 0xFF000000;
            boolean on = signals[i].on(), hover = mouseX >= 0 && mouseX < w && mouseY >= ty - y && mouseY < ty - y + ROW - 3;
            ClickGuiScreen.roundedSurface(g, x, ty, w, ROW - 3, 6, hover ? 0x35B9DAFF : on ? Colors.alpha(rgb, 0x20) : 0x50090C16, 0x50090C16);
            g.item(group.icon, x + 6, ty + 5);
            UiAtlas.text(g, group.label, x + 28, ty + 4, on ? 0xFFF2F5FF : 0xFF9EA8BF, 1);
            UiAtlas.text(g, UiAtlas.fit(group.hint, w - 57, 0.85f), x + 28, ty + 15, 0xFFADB9CD, 0.85f);
            int track = on ? rgb : 0xFF50586C, knob = on ? 0xFF111521 : 0xFFC5CBD6;
            ClickGuiScreen.roundedSurface(g, x + w - 22, ty + 9, 16, 8, 4, track, track);
            ClickGuiScreen.roundedSurface(g, x + w - (on ? 13 : 21), ty + 10, 6, 6, 3, knob, knob);
        }
    }
}
