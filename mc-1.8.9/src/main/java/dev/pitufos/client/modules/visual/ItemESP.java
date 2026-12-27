package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.ChunkScan;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.FinderPanel;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ItemListSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.resource.Identifier;
import net.minecraft.text.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

public final class ItemESP extends Module {
    private static final int PER_CHUNK = 512, MAX_BLOCKS = 4096;
    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final ItemListSetting items = add(new ItemListSetting("Items").desc("Left-click to select, right-click to change color."));
    private final BoolSetting drops = add(new BoolSetting("Dropped Items", true));
    private final BoolSetting placed = add(new BoolSetting("Placed Blocks", true));
    private final HeaderSetting hInspection = add(new HeaderSetting("Inspection"));
    private final BoolSetting inspect = add(new BoolSetting("Look-to-inspect", true));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final ModeSetting style = add(new ModeSetting("Style", "Outline", EspDraw.STYLES));
    private final NumberSetting width = add(new NumberSetting("Line Width", 2, 0.5, 8, 0.5));
    private final NumberSetting opacity = add(new NumberSetting("Fill Opacity", 0.12, 0.01, 1, 0.01));
    private final NumberSetting range = add(new NumberSetting("Range", 64, 8, 256, 4).suffix("m"));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", true));
    private final HeaderSetting hLines = add(new HeaderSetting("Lines"));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final BoolSetting perItem = add(new BoolSetting("Per-item Colors", true));
    private final ColorSetting color = add(new ColorSetting("Color", "#FFD93D"));

    private record Selection(ItemStack icon, int color) {}
    private record Marker(BlockPos pos, int block) {}

    private final Map<Item, Selection> wantedItems = new IdentityHashMap<>();
    /** By block id. */
    private final Selection[] wantedBlocks = new Selection[4096];
    private final ChunkScan<Marker> scanner = new ChunkScan<>(this::search);
    private final List<Marker> blocks = new ArrayList<>();
    private final List<ItemEntity> dropped = new ArrayList<>();
    private int version = -1, ticks, scanY;
    private Object world;
    private ItemStack hovered;
    private double nearest;
    private int accent;
    private boolean groundItem;

    public ItemESP() {
        super("ItemESP", "Block ESP too: highlights the blocks and drops you pick. Aim at a box to inspect it.", Category.VISUAL, "ESP");
        color.visibleWhen(() -> !perItem.on());
        opacity.visibleWhen(() -> !style.is("Outline"));
        width.visibleWhen(() -> !style.is("Fill") || tracers.on());
    }

    @Override public void onDisable() {
        scanner.clear();
        blocks.clear();
        dropped.clear();
        wantedItems.clear();
        hovered = null;
        world = null;
        version = -1;
    }

    private void resolve() {
        onDisable();
        world = mc.world;
        version = items.version();
        for (String id : items.get().keySet()) {
            Item item = Item.REGISTRY.get(new Identifier(id));
            if (item != null) wantedItems.put(item, new Selection(new ItemStack(item), items.color(id)));
        }
        Arrays.fill(wantedBlocks, null);
        for (Block block : Block.REGISTRY) {
            Item item = block == Blocks.LIT_REDSTONE_ORE ? Item.byBlock(Blocks.REDSTONE_ORE) : Item.byBlock(block);
            // doors, beds, burning furnaces and the like have no item of their own
            if (item == null) item = block.getDropItem(block.defaultState(), new Random(0), 0);
            wantedBlocks[Block.getId(block)] = wantedItems.get(item);
        }
        ticks = 0;
    }

    @Override public void onTick() {
        if (mc.world == null || mc.player == null) return;
        if (version != items.version() || world != mc.world) resolve();
        dropped.clear();
        if (wantedItems.isEmpty()) return;
        if (drops.on()) for (Entity e : mc.world.getEntities()) if (e instanceof ItemEntity drop && wantedItems.containsKey(drop.getItem().getItem())) dropped.add(drop);
        if (!placed.on() || ticks++ % 2 != 0) return;
        var view = EspDraw.view();
        int y = (int) Math.floor(view.y);
        if (Math.abs(scanY - y) > 8 || ticks == 1) {
            scanY = y;
            scanner.refresh(found -> found.size() == PER_CHUNK); // only a full chunk depends on the height of the camera
        }
        blocks.clear();
        double limit = range.dbl() + 4;
        for (Marker marker : scanner.collect(mc.world, (int) Math.floor(view.x) >> 4, (int) Math.floor(view.z) >> 4, (int) Math.ceil(range.dbl() / 16))) {
            BlockPos p = marker.pos;
            if (view.dist2(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > limit * limit) continue;
            int now = Block.getId(mc.world.getBlockState(p).getBlock());
            if (wantedBlocks[now] == null) continue;
            blocks.add(now == marker.block ? marker : new Marker(p, now));
            if (blocks.size() == 2 * MAX_BLOCKS) break;
        }
    }

    /** 0, -1, 1, -2, 2 ... */
    private static int offset(int step) { return (step & 1) == 0 ? step / 2 : -(step + 1) / 2; }

    /** Starts near the camera, so common materials do not fill the list at bedrock. */
    private List<Marker> search(WorldChunk chunk) {
        List<Marker> out = new ArrayList<>();
        var sections = chunk.getSections();
        int center = Math.max(0, Math.min(sections.length - 1, scanY >> 4));
        for (int step = 0; step < sections.length * 2; step++) {
            int i = center + offset(step);
            if (i < 0 || i >= sections.length || sections[i] == null || sections[i].isEmpty()) continue;
            char[] states = sections[i].getBlockStates();
            int start = Math.max(0, Math.min(15, scanY - (i << 4)));
            for (int j = 0; j < 32; j++) {
                int y = start + offset(j);
                if (y < 0 || y > 15) continue;
                for (int at = y << 8, end = at + 256; at < end; at++) {
                    int block = states[at] >> 4;
                    if (wantedBlocks[block] == null) continue;
                    out.add(new Marker(new BlockPos((chunk.chunkX << 4) + (at & 15), (i << 4) + y, (chunk.chunkZ << 4) + (at >> 4 & 15)), block));
                    if (out.size() >= PER_CHUNK) return out;
                }
            }
        }
        return out;
    }

    @Override public void onRender3d() {
        hovered = null;
        if (wantedItems.isEmpty()) return;
        nearest = inspect.on() && mc.screen == null ? Double.POSITIVE_INFINITY : 0;
        Render3D.begin(walls.on(), width.flt());
        int drawn = targets(false);
        Render3D.end();
        if (!tracers.on() || drawn == 0) return;
        Render3D.begin(walls.on(), Math.max(1, width.flt() * 0.75f));
        targets(true);
        Render3D.end();
    }

    private int targets(boolean lines) {
        int n = 0;
        if (drops.on()) for (int i = 0; i < dropped.size(); i++) {
            ItemEntity drop = dropped.get(i);
            Selection selection = wantedItems.get(drop.getItem().getItem());
            if (drop.removed || selection == null) continue;
            // the floating model, not the small box at its feet
            double y = EspDraw.y(drop) + 0.36 + Math.sin((drop.getAge() + EspDraw.partial()) / 10.0 + drop.bobOffset) * 0.1;
            if (target(EspDraw.x(drop), y, EspDraw.z(drop), 0.28, drop.getItem(), selection.color, true, lines)) n++;
        }
        if (placed.on()) for (int i = 0, limit = n + MAX_BLOCKS; i < blocks.size() && n < limit; i++) {
            Marker marker = blocks.get(i);
            Selection selection = wantedBlocks[marker.block];
            BlockPos p = marker.pos;
            if (selection != null && target(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 0.502, selection.icon, selection.color, false, lines)) n++;
        }
        return n;
    }

    /** False when it is too far or, without tracers, off screen. */
    private boolean target(double x, double y, double z, double h, ItemStack stack, int own, boolean drop, boolean line) {
        var view = EspDraw.view();
        if (view.dist2(x, y, z) > range.dbl() * range.dbl()) return false;
        int argb = perItem.on() ? own : color.argb();
        if (line) {
            EspDraw.tracer(x, y, z, walls.on(), argb);
            return true;
        }
        if (!view.onScreen(x, y, z, 0.9)) return tracers.on();
        if (!style.is("Fill")) Render3D.outline(x - h, y - h, z - h, x + h, y + h, z + h, argb);
        if (!style.is("Outline")) Render3D.fill(x - h, y - h, z - h, x + h, y + h, z + h, Colors.mulAlpha(argb, opacity.flt()));
        double hit = nearest == 0 ? 1e9 : enters(view, x, y, z, h);
        if (hit < nearest) {
            nearest = hit;
            hovered = stack;
            accent = argb;
            groundItem = drop;
        }
        return true;
    }

    /** How far along the view the line of sight enters the cube, infinite when it misses. */
    private static double enters(EspDraw.View v, double x, double y, double z, double h) {
        double in = 0, out = Double.POSITIVE_INFINITY;
        for (int axis = 0; axis < 3; axis++) {
            double to = axis == 0 ? x - v.x : axis == 1 ? y - v.y : z - v.z, along = axis == 0 ? v.fx : axis == 1 ? v.fy : v.fz;
            if (Math.abs(along) < 1e-9) along = 1e-9;
            double a = (to - h) / along, b = (to + h) / along;
            in = Math.max(in, Math.min(a, b));
            out = Math.min(out, Math.max(a, b));
        }
        return in <= out ? in : Double.POSITIVE_INFINITY;
    }

    @Override public void onRenderHud(Canvas c) {
        if (hovered == null || mc.screen != null) return;
        var v = EspDraw.view();
        double d = nearest - 0.01;
        if (!walls.on() && d > 0 && mc.world.rayTrace(new Vec3d(v.x, v.y, v.z), new Vec3d(v.x + v.fx * d, v.y + v.fy * d, v.z + v.fz * d)) != null) return;
        UiAtlas.prepare();
        FinderPanel.header(c, Math.max(4, c.height / 2 - FinderPanel.HEADER - 16), hovered, Formatting.strip(hovered.getHoverName()),
            groundItem ? "Dropped item   ·   ×" + hovered.size : "Placed block", Math.round(nearest) + " m", accent);
    }
}
