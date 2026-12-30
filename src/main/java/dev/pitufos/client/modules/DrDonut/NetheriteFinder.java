package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.ChunkScan;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.FinderPanel;
import dev.pitufos.client.render.PaletteGhosts;
import dev.pitufos.client.render.TargetRenderer;
import dev.pitufos.client.render.TargetSet;
import dev.pitufos.client.setting.*;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** Ancient debris the client can see, and 16x16x16 areas whose palette lists debris that the server hides. */
public final class NetheriteFinder extends Module {
    private static final int DEBRIS = 0, AREA = 1;
    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final BoolSetting areas = add(new BoolSetting("Hidden Areas", true).desc("Marks 16x16x16 areas that hold debris somewhere, without the exact place."));
    private final NumberSetting range = add(new NumberSetting("Range", 96, 16, 256, 8).suffix("m"));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final NumberSetting opacity = add(new NumberSetting("Fill Opacity", 0.1, 0, 1, 0.01));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false).desc("Lines to the debris itself, not to the areas."));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final ColorSetting debrisColor = add(new ColorSetting("Debris Color", "#FF8954"));
    private final ColorSetting areaColor = add(new ColorSetting("Area Color", "#A67C52"));

    private final ChunkScan<AABB> scanner = new ChunkScan<>(NetheriteFinder::scan, 32);
    private final TargetSet targets = new TargetSet();
    private final TargetRenderer.Style style = new TargetRenderer.Style();
    private final int[] palette = new int[8];
    private int ticks;

    public NetheriteFinder() {
        super("NetheriteFinder", "Shows ancient debris in the Nether, and the areas where the server hides some.", Category.DRDONUT, "Ores");
        areaColor.visibleWhen(areas::on);
        style.outline = style.walls = true;
        style.lineWidth = 2;
        Layers.onRelease(Layers.Layer.WORLD, this::release);
    }

    private void release() { scanner.clear(); targets.release(); }
    @Override public void onDisable() { release(); }

    @Override public void onTick() {
        if (mc.level == null || mc.player == null || ticks++ % 5 != 0) return;
        targets.clear();
        // DonutSMP's own Nether worlds are not minecraft:the_nether, but they have no sky either
        if (mc.level.dimensionType().hasSkyLight()) return;
        int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4, radius = (range.intValue() >> 4) + 1;
        for (AABB box : scanner.collect(mc.level, cx, cz, radius)) targets.add(box, DEBRIS, 0);
        if (areas.on()) PaletteGhosts.forEach(mc.level, cx, cz, radius, (chunk, section) -> {
            if (section.blocks().contains(Blocks.ANCIENT_DEBRIS)) targets.add(section.box(), AREA, 0);
        });
    }

    private static List<AABB> scan(LevelChunk chunk) {
        List<AABB> out = new ArrayList<>(0);
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < chunk.getSections().length; i++) {
            var section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.ANCIENT_DEBRIS))) continue;
            int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int j = 0; j < 4096; j++) {
                if (section.getBlockState(j & 15, j >> 8, j >> 4 & 15).is(Blocks.ANCIENT_DEBRIS))
                    out.add(new AABB(new BlockPos(x0 + (j & 15), y0 + (j >> 8), z0 + (j >> 4 & 15))));
            }
        }
        return out;
    }

    @Override public void onRender3d(LevelRenderContext ctx) {
        if (targets.size() == 0 || mc.player == null) return;
        for (int type = DEBRIS; type <= AREA; type++) {
            int color = (type == DEBRIS ? debrisColor : areaColor).argb(), i = type * 4;
            palette[i] = color;
            palette[i + 1] = Colors.mulAlpha(color, opacity.flt());
            palette[i + 2] = type == DEBRIS ? color : 0;
            palette[i + 3] = TargetRenderer.ENABLED;
        }
        style.fill = opacity.dbl() > 0;
        style.tracer = tracers.on();
        style.range = range.dbl();
        TargetRenderer.draw(ctx, targets, palette, style);
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        int debris = debrisColor.argb(), area = areaColor.argb(), at = y + Preview.MIDDLE + 6;
        Preview.scene(c, "nether", x, y, w, () -> {
            Preview.cube(c, FinderPanel.icon(Items.ANCIENT_DEBRIS), x + w * 0.27f, at, 2, debris, Colors.mulAlpha(debris, opacity.flt()), style.lineWidth);
            if (tracers.on()) Preview.line(c, x + w / 2f, y + 10, x + w * 0.27f, at, debris, 1.5f);
            if (areas.on()) Preview.cube(c, null, x + w * 0.71f, at, 4.4f, area, Colors.mulAlpha(area, opacity.flt()), style.lineWidth);
        });
    }
}
