package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.FinderPanel;
import dev.pitufos.client.render.TargetRenderer;
import dev.pitufos.client.render.TargetSet;
import dev.pitufos.client.setting.*;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;

/** What the server sends about blocks that it hides: their data (chests, spawners, ...) and the light they give. */
public final class HiddenBlocks extends Module {
    private static final int MOST = 4096, MOST_LIGHTS = 20_000, DATA = 0, LIGHT = 1;

    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final BoolSetting blocks = add(new BoolSetting("Block Data", true).desc("Chests, spawners, signs and others the server tells about when it sends a chunk."));
    private final BoolSetting onlyHidden = add(new BoolSetting("Only Hidden", true).desc("Leaves out the ones you can see. Storage ESP shows those."));
    private final BoolSetting lights = add(new BoolSetting("Light", false).desc("Marks lit places below Y 0 that no sky reaches."));
    private final NumberSetting minLight = add(new NumberSetting("Min Light", 5, 1, 15, 1).whole());
    private final NumberSetting maxY = add(new NumberSetting("Highest Y", 64, -60, 320, 4).whole());
    private final NumberSetting range = add(new NumberSetting("Range", 128, 16, 512, 8).suffix("m"));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final BoolSetting chat = add(new BoolSetting("Chat Notify", false).desc("Writes the kind and the place of each hidden block."));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false).desc("Lines to the blocks, not to the light."));
    private final NumberSetting opacity = add(new NumberSetting("Fill Opacity", 0.2, 0, 1, 0.01));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final ColorSetting blockColor = add(new ColorSetting("Block Color", "#FF66D9"));
    private final ColorSetting lightColor = add(new ColorSetting("Light Color", "#FFF07A40"));

    private final Map<BlockPos, BlockEntityType<?>> sent = new LinkedHashMap<>();
    private final java.util.Set<BlockPos> told = new java.util.HashSet<>();
    private final TargetSet targets = new TargetSet();
    private final TargetRenderer.Style style = new TargetRenderer.Style();
    private final int[] palette = new int[8];
    private int ticks;

    public HiddenBlocks() {
        super("HiddenBlocks", "Shows blocks and light the server sends although it hides the blocks. Sees chunks that load while it is on.", Category.DRDONUT, "Bases");
        onlyHidden.visibleWhen(blocks::on);
        chat.visibleWhen(blocks::on);
        blockColor.visibleWhen(blocks::on);
        minLight.visibleWhen(lights::on);
        lightColor.visibleWhen(lights::on);
        style.outline = style.walls = true;
        style.lineWidth = 2;
        Layers.onRelease(Layers.Layer.WORLD, this::release);
    }

    private void release() { sent.clear(); told.clear(); targets.release(); }
    @Override public void onDisable() { release(); }

    @Override public void onPacketApplied(Packet<?> packet) {
        if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) {
            chunk.getChunkData().getBlockEntitiesTagsConsumer(chunk.getX(), chunk.getZ()).accept((pos, type, tag) -> add(pos, type));
        } else if (packet instanceof ClientboundBlockEntityDataPacket data) add(data.getPos(), data.getType());
    }

    private void add(BlockPos pos, BlockEntityType<?> type) {
        if (sent.size() >= MOST) sent.remove(sent.keySet().iterator().next());
        sent.put(pos.immutable(), type);
    }

    @Override public void onTick() {
        if (mc.level == null || mc.player == null || ticks++ % 20 != 0) return;
        targets.clear();
        if (blocks.on()) for (var entry : sent.entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getY() > maxY.intValue() || !mc.level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;
            boolean hidden = !entry.getValue().isValid(mc.level.getBlockState(pos));
            if (!hidden && onlyHidden.on()) continue;
            targets.add(new AABB(pos), DATA, 0);
            if (chat.on() && hidden && told.add(pos)) Donut.say("Hidden §d" + BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entry.getValue()).getPath()
                + "§f at §a" + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        }
        if (lights.on()) findLights();
    }

    private void findLights() {
        var block = mc.level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        var sky = mc.level.getLightEngine().getLayerListener(LightLayer.SKY);
        var center = new BlockPos(mc.player.getBlockX() >> 4, 0, mc.player.getBlockZ() >> 4);
        var cursor = new BlockPos.MutableBlockPos();
        int left = MOST_LIGHTS;
        for (var at : BlockPos.spiralAround(center, range.intValue() >> 4, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH)) {
            if (!mc.level.hasChunk(at.getX(), at.getZ())) continue;
            for (int sectionY = mc.level.getMinY() >> 4; sectionY < 0; sectionY++) {
                var layer = block.getDataLayerData(SectionPos.of(at.getX(), sectionY, at.getZ()));
                if (layer == null || layer.isEmpty()) continue;
                for (int i = 0; i < 4096; i++) {
                    int light = layer.get(i & 15, i >> 8, i >> 4 & 15);
                    if (light < minLight.intValue()) continue;
                    cursor.set((at.getX() << 4) + (i & 15), (sectionY << 4) + (i >> 8), (at.getZ() << 4) + (i >> 4 & 15));
                    if (cursor.getY() > maxY.intValue() || sky.getLightValue(cursor) >= light) continue;
                    targets.add(cursor.getX(), cursor.getY(), cursor.getZ(), cursor.getX() + 1, cursor.getY() + 1, cursor.getZ() + 1, LIGHT, 0);
                    if (--left == 0) return;
                }
            }
        }
    }

    @Override public void onRender3d(LevelRenderContext ctx) {
        if (targets.size() == 0 || mc.player == null) return;
        for (int type = DATA; type <= LIGHT; type++) {
            int color = (type == DATA ? blockColor : lightColor).argb(), i = type * 4;
            palette[i] = color;
            palette[i + 1] = Colors.mulAlpha(color, opacity.flt());
            palette[i + 2] = type == DATA ? color : 0;
            palette[i + 3] = TargetRenderer.ENABLED;
        }
        style.fill = opacity.dbl() > 0;
        style.tracer = tracers.on();
        style.range = range.dbl();
        TargetRenderer.draw(ctx, targets, palette, style);
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        ItemStack[] items = {FinderPanel.icon(Items.CHEST), FinderPanel.icon(Items.SPAWNER), FinderPanel.icon(Items.TORCH)};
        int[] colors = new int[6], lines = new int[3];
        for (int i = 0; i < 3; i++) {
            if (!(i == 2 ? lights : blocks).on()) continue;
            int argb = (i == 2 ? lightColor : blockColor).argb();
            Preview.style(colors, i, "Both", argb, argb, opacity.flt());
            if (tracers.on() && i < 2) lines[i] = argb;
        }
        Preview.scene(c, "cave", x, y, w, () -> {
            Preview.cubes(c, x, w, y + Preview.MIDDLE + 14, items, colors, style.lineWidth);
            Preview.tracers(c, x, w, y + 10, y + Preview.MIDDLE + 14, lines, 1.5f);
        });
    }
}
