package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BrewingStandBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.util.math.Box;

/** Highlights chests, hoppers and a few other storage blocks. */
public final class StorageESP extends Module {
    private enum Type { CHEST, TRAPPED, ENDER, HOPPER, MACHINE }
    private record Target(Box box, Type type) {}

    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final BoolSetting chests = add(new BoolSetting("Chests", true));
    private final BoolSetting trapped = add(new BoolSetting("Trapped Chests", true));
    private final BoolSetting ender = add(new BoolSetting("Ender Chests", true));
    private final BoolSetting hoppers = add(new BoolSetting("Hoppers", true));
    private final BoolSetting machines = add(new BoolSetting("Machines", false)
        .desc("Furnaces, dispensers, droppers and brewing stands. Villages have many."));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final ModeSetting style = add(new ModeSetting("Style", "Both", EspDraw.STYLES).desc("Outline, filled box or both."));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.0, 0.5, 8.0, 0.5).desc("Thickness of the outline."));
    private final NumberSetting fillAlpha = add(new NumberSetting("Fill Opacity", 0.25, 0.02, 1.0, 0.01).desc("Opacity multiplier of the filled box."));
    private final NumberSetting range = add(new NumberSetting("Range", 96, 8, 256, 4).suffix("m").desc("Maximum distance to highlight."));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", true).desc("Draw even when blocks are in the way."));
    private final BoolSetting fade = add(new BoolSetting("Distance Fade", false).desc("Fade highlights out towards the range limit."));
    private final HeaderSetting hLines = add(new HeaderSetting("Lines"));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false).desc("Draw a line from your crosshair to each storage."));
    private final BoolSetting tracerTypeColor = add(new BoolSetting("Tracer Uses Type Color", true));
    private final ColorSetting tracerColor = add(new ColorSetting("Tracer Color", "#FFFFFFC8"));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final ColorSetting cChest = add(new ColorSetting("Chest", "#FFAA00"));
    private final ColorSetting cTrapped = add(new ColorSetting("Trapped Chest", "#FF3C3C"));
    private final ColorSetting cEnder = add(new ColorSetting("Ender Chest", "#AA3CFF"));
    private final ColorSetting cHopper = add(new ColorSetting("Hopper", "#8C8C96"));
    private final ColorSetting cMachine = add(new ColorSetting("Machine", "#5CC8FF"));
    private final BoolSetting sameFill = add(new BoolSetting("Fill Matches Outline", true).desc("Use the outline colour for the filled box."));
    private final ColorSetting fillColor = add(new ColorSetting("Custom Fill", "#FFFFFF"));
    private final List<Target> targets = new ArrayList<>();
    private int ticks;

    public StorageESP() {
        super("StorageESP", "Highlights chests, hoppers and other storage blocks.", Category.VISUAL, "ESP");
        tracerTypeColor.visibleWhen(tracers::on);
        tracerColor.visibleWhen(() -> tracers.on() && !tracerTypeColor.on());
        fillAlpha.visibleWhen(() -> !style.is("Outline"));
        sameFill.visibleWhen(() -> !style.is("Outline"));
        fillColor.visibleWhen(() -> !style.is("Outline") && !sameFill.on());
    }

    @Override public void onEnable() { ticks = 0; }
    @Override public void onDisable() { targets.clear(); }

    @Override public void onTick() {
        if (mc.world == null || mc.player == null) { targets.clear(); return; }
        if (ticks++ % 10 != 0) return;
        targets.clear();
        for (BlockEntity be : mc.world.blockEntities) {
            Type type = typeOf(be);
            if (type == null || !on(type)) continue;
            Box box = boundsOf(be);
            if (be instanceof ChestBlockEntity chest) {
                chest.updateShape();
                if (chest.northNeighbor != null || chest.westNeighbor != null) continue; // drawn together with its other half
                BlockEntity other = chest.southNeighbor != null ? chest.southNeighbor : chest.eastNeighbor;
                if (other != null) box = box.union(boundsOf(other));
            }
            targets.add(new Target(box, type));
        }
    }

    private static Box boundsOf(BlockEntity be) {
        var block = be.getWorld().getBlockState(be.getPos()).getBlock();
        block.updateShape(be.getWorld(), be.getPos());
        return block.getOutlineShape(be.getWorld(), be.getPos());
    }

    private static Type typeOf(BlockEntity be) {
        if (be instanceof ChestBlockEntity chest) return chest.getChestType() == 1 ? Type.TRAPPED : Type.CHEST;
        if (be instanceof EnderChestBlockEntity) return Type.ENDER;
        if (be instanceof HopperBlockEntity) return Type.HOPPER;
        return be instanceof FurnaceBlockEntity || be instanceof DispenserBlockEntity || be instanceof BrewingStandBlockEntity ? Type.MACHINE : null;
    }

    private boolean on(Type t) {
        return switch (t) {
            case CHEST -> chests.on(); case TRAPPED -> trapped.on(); case ENDER -> ender.on(); case HOPPER -> hoppers.on(); case MACHINE -> machines.on();
        };
    }

    private int colorOf(Type t) {
        return (switch (t) {
            case CHEST -> cChest; case TRAPPED -> cTrapped; case ENDER -> cEnder; case HOPPER -> cHopper; case MACHINE -> cMachine;
        }).argb();
    }

    @Override public void onRender3d() {
        if (targets.isEmpty()) return;
        boolean outline = !style.is("Fill"), fill = !style.is("Outline");
        var view = EspDraw.view();
        Render3D.begin(walls.on(), lineWidth.flt());
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            Box b = t.box;
            double x = (b.minX + b.maxX) / 2, y = (b.minY + b.maxY) / 2, z = (b.minZ + b.maxZ) / 2;
            float seen = seen(x, y, z);
            if (seen == 0 || !on(t.type) || !view.onScreen(x, y, z, 1.3)) continue;
            int color = colorOf(t.type);
            if (outline) Render3D.outline(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, Colors.mulAlpha(color, seen));
            if (fill) Render3D.fill(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, Colors.mulAlpha(sameFill.on() ? color : fillColor.argb(), fillAlpha.flt() * seen));
        }
        Render3D.end();
        if (!tracers.on()) return;
        Render3D.begin(walls.on(), Math.max(1, lineWidth.flt() * 0.75f));
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            Box b = t.box;
            double x = (b.minX + b.maxX) / 2, y = (b.minY + b.maxY) / 2, z = (b.minZ + b.maxZ) / 2;
            float seen = seen(x, y, z);
            if (seen > 0 && on(t.type)) EspDraw.tracer(x, y, z, walls.on(), Colors.mulAlpha(tracerTypeColor.on() ? colorOf(t.type) : tracerColor.argb(), seen));
        }
        Render3D.end();
    }

    /** 0 out of range, else how strong the colours are. */
    private float seen(double x, double y, double z) {
        double distance = Math.sqrt(EspDraw.view().dist2(x, y, z));
        return distance > range.dbl() ? 0 : fade.on() ? (float) Math.max(0.1, 1 - distance / range.dbl()) : 1;
    }
}
