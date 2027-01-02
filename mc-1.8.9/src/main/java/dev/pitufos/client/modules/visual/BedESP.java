package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.ChunkScan;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.chunk.WorldChunk;

/** Beds, and above each one what its defense is made of. */
public final class BedESP extends Module {
    private static final double HEIGHT = 0.5625;
    private static final int MAX_ICONS = 5;
    private record Bed(Box box, List<ItemStack> defense) {}

    private final NumberSetting range = add(new NumberSetting("Range", 96, 8, 256, 4).suffix("m").desc("Maximum distance to highlight."));
    private final ModeSetting style = add(new ModeSetting("Style", "Both", EspDraw.STYLES).desc("Outline, filled box or both."));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.0, 0.5, 8.0, 0.5).desc("Thickness of the outline."));
    private final NumberSetting fillAlpha = add(new NumberSetting("Fill Opacity", 0.25, 0.02, 1.0, 0.01).desc("Opacity multiplier of the filled box."));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", true).desc("Draw even when blocks are in the way."));
    private final BoolSetting defense = add(new BoolSetting("Show Defense", true).desc("Shows above the bed which blocks protect it, and how many."));
    private final NumberSetting layers = add(new NumberSetting("Defense Radius", 3, 1, 5, 1).whole().suffix(" blocks").desc("How far from the bed a block counts as its defense."));
    private final BoolSetting distance = add(new BoolSetting("Show Distance", true).desc("Shows how far away the bed is."));
    private final ColorSetting color = add(new ColorSetting("Color", "#FF4B5C"));

    private final ChunkScan<BlockPos> scanner = new ChunkScan<>(BedESP::search);
    private final List<Bed> beds = new ArrayList<>();
    private final float[] point = new float[2];
    private Object world;
    private int ticks;

    public BedESP() {
        super("BedESP", "Highlights beds and shows the blocks around them.", Category.VISUAL, "BedWars");
        fillAlpha.visibleWhen(() -> !style.is("Outline"));
        lineWidth.visibleWhen(() -> !style.is("Fill"));
        layers.visibleWhen(defense::on);
    }

    @Override public void onDisable() {
        scanner.clear();
        beds.clear();
        world = null;
        ticks = 0;
    }

    /** The heads of the beds in a chunk. */
    private static List<BlockPos> search(WorldChunk chunk) {
        List<BlockPos> out = new ArrayList<>();
        int bed = Block.getId(Blocks.BED);
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            if (sections[i] == null || sections[i].isEmpty()) continue;
            char[] states = sections[i].getBlockStates();
            for (int at = 0; at < states.length; at++) if (states[at] >> 4 == bed && (states[at] & 8) != 0)
                out.add(new BlockPos((chunk.chunkX << 4) + (at & 15), (i << 4) + (at >> 8), (chunk.chunkZ << 4) + (at >> 4 & 15)));
        }
        return out;
    }

    @Override public void onTick() {
        if (world != mc.world) onDisable();
        world = mc.world;
        if (mc.world == null || mc.player == null || ticks++ % 5 != 0) return;
        beds.clear();
        var view = EspDraw.view();
        for (BlockPos head : scanner.collect(mc.world, (int) Math.floor(view.x) >> 4, (int) Math.floor(view.z) >> 4, (int) Math.ceil(range.dbl() / 16))) {
            var state = mc.world.getBlockState(head);
            if (state.getBlock() != Blocks.BED || view.dist2(head.getX() + 0.5, head.getY(), head.getZ() + 0.5) > range.dbl() * range.dbl()) continue;
            BlockPos foot = head.offset(state.get(BedBlock.FACING).getOpposite());
            BlockPos low = new BlockPos(Math.min(head.getX(), foot.getX()), head.getY(), Math.min(head.getZ(), foot.getZ()));
            BlockPos high = new BlockPos(Math.max(head.getX(), foot.getX()), head.getY(), Math.max(head.getZ(), foot.getZ()));
            beds.add(new Bed(new Box(low.getX(), low.getY(), low.getZ(), high.getX() + 1, low.getY() + HEIGHT, high.getZ() + 1), defense.on() ? defense(low, high) : List.of()));
        }
    }

    /** The blocks around and above the bed, the most common ones first. What is below it is the island. */
    private List<ItemStack> defense(BlockPos low, BlockPos high) {
        int r = layers.intValue();
        Map<Block, ItemStack> found = new HashMap<>();
        for (BlockPos pos : BlockPos.iterateRegion(low.add(-r, 0, -r), high.add(r, r, r))) {
            var state = mc.world.getBlockState(pos);
            Block block = state.getBlock();
            if (block == Blocks.AIR || block == Blocks.BED) continue;
            Item item = Item.byBlock(block);
            if (item == null) continue; // water, fire and the like
            ItemStack stack = found.get(block);
            if (stack == null) found.put(block, new ItemStack(item, 1, block.getMetadataFromState(state)));
            else stack.size++;
        }
        return found.values().stream().sorted((a, b) -> b.size - a.size).limit(MAX_ICONS).toList();
    }

    @Override public void onRender3d() {
        if (beds.isEmpty()) return;
        var view = EspDraw.view();
        int argb = color.argb();
        Render3D.begin(walls.on(), lineWidth.flt());
        for (int i = 0; i < beds.size(); i++) {
            Box b = beds.get(i).box;
            if (!view.onScreen((b.minX + b.maxX) / 2, b.minY + 0.3, (b.minZ + b.maxZ) / 2, 1.3)) continue;
            if (!style.is("Fill")) Render3D.outline(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, argb);
            if (!style.is("Outline")) Render3D.fill(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, Colors.mulAlpha(argb, fillAlpha.flt()));
        }
        Render3D.end();
    }

    @Override public void onRenderHud(Canvas c) {
        if (mc.screen != null) return;
        UiAtlas.prepare();
        var view = EspDraw.view();
        for (int i = 0; i < beds.size(); i++) {
            Bed bed = beds.get(i);
            Box b = bed.box;
            if (bed.defense.isEmpty() && !distance.on() || !EspDraw.project((b.minX + b.maxX) / 2, b.maxY + 0.6, (b.minZ + b.maxZ) / 2, c, point)) continue;
            String far = distance.on() ? Math.round(Math.sqrt(view.dist2((b.minX + b.maxX) / 2, b.minY, (b.minZ + b.maxZ) / 2))) + "m" : "";
            int icons = bed.defense.size() * 20 + 4, w = icons + (far.isEmpty() ? 0 : UiAtlas.width(far, 0.8f) + 6), x = Math.round(point[0]) - w / 2, y = Math.round(point[1]) - 28;
            ClickGuiScreen.roundedSurface(c, x, y, w, 28, 5, 0xB0101114, 0xB0101114);
            if (!far.isEmpty()) UiAtlas.text(c, far, x + icons + 1, y + 11, 0xFFFAFAFA, 0.8f);
            for (int j = 0; j < bed.defense.size(); j++) {
                ItemStack stack = bed.defense.get(j);
                String count = Integer.toString(stack.size);
                c.item(stack, x + 4 + j * 20, y + 2);
                UiAtlas.text(c, count, x + 12 + j * 20 - UiAtlas.width(count, 0.8f) / 2, y + 20, 0xFFFAFAFA, 0.8f);
            }
        }
    }
}
