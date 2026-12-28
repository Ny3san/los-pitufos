package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.material.Material;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.WorldChunkS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldChunksS2CPacket;
import net.minecraft.util.math.Box;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.WorldChunkSection;

/** Remembers what a chunk was made of when it unloaded. If it comes back different, someone was there in the meantime. */
public final class ChunkChanges extends Module {
    /** Below this height many servers hide blocks, and what they hide changes on every load. */
    private static final int LOWEST = 32, MOST = 8192, MARKS = 512, MESSAGE_GAP = 40;

    private final HeaderSetting hAlerts = add(new HeaderSetting("Alerts"));
    private final BoolSetting chat = add(new BoolSetting("Chat Notify", true).desc("Writes the coordinates of a new find in your chat."));
    private final BoolSetting sound = add(new BoolSetting("Sound", false));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final NumberSetting opacity = add(new NumberSetting("Fill Opacity", 0.12, 0, 1, 0.01));
    private final NumberSetting range = add(new NumberSetting("Range", 512, 32, 1024, 16).suffix("m"));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", true));
    private final HeaderSetting hLines = add(new HeaderSetting("Lines"));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final ColorSetting color = add(new ColorSetting("Color", "#61ACFF"));

    private final Map<Long, long[]> known = new HashMap<>();
    private final Map<Long, Box> marks = new LinkedHashMap<>();
    /** By block number: grows, flows, melts or spreads without a player. Air follows from the rest. */
    private boolean[] alone;
    private ClientWorld world;
    private int tick, quiet;

    public ChunkChanges() {
        super("Chunk Changes", "Marks chunks that come back with other blocks than when you left them. Someone was there.", Category.DRDONUT, "Bases");
    }

    @Override public void onEnable() { forget(); }
    @Override public void onDisable() { forget(); }
    @Override public void onTick() { tick++; }

    private void forget() {
        known.clear();
        marks.clear();
        world = mc.world;
        tick = quiet = 0;
    }

    private static long key(int cx, int cz) { return (long) cx << 32 | cz & 0xFFFFFFFFL; }

    @Override public boolean onPacket(Packet<?> packet) {
        if (mc.world != world) forget();
        // a whole chunk without any part: the server takes it away
        if (packet instanceof WorldChunkS2CPacket gone && gone.isFull() && gone.getSections() == 0 && mc.world != null) {
            WorldChunk chunk = mc.world.getChunkAt(gone.getChunkX(), gone.getChunkZ());
            if (chunk.isEmpty()) return false;
            if (known.size() >= MOST) known.clear();
            known.put(key(chunk.chunkX, chunk.chunkZ), content(chunk));
        }
        return false;
    }

    @Override public void onPacketApplied(Packet<?> packet) {
        if (packet instanceof WorldChunkS2CPacket one) {
            if (one.isFull() && one.getSections() != 0) compare(one.getChunkX(), one.getChunkZ());
        } else if (packet instanceof WorldChunksS2CPacket many) {
            for (int i = 0; i < many.getChunkCount(); i++) compare(many.getChunkX(i), many.getChunkZ(i));
        }
    }

    private void compare(int cx, int cz) {
        if (mc.world != world) forget();
        long[] before = known.remove(key(cx, cz));
        if (before == null) return;
        long[] now = content(mc.world.getChunkAt(cx, cz));
        for (int i = 0; i < now.length; i++) if (before[i] != now[i]) {
            mark(cx, cz, i << 4);
            return;
        }
    }

    private void mark(int cx, int cz, int y) {
        boolean first = marks.remove(key(cx, cz)) == null; // again at the end of the list
        marks.put(key(cx, cz), BaseClues.chunkBox(cx, cz, y, y + 15));
        if (marks.size() > MARKS) marks.remove(marks.keySet().iterator().next());
        if (!first || tick < quiet) return; // many at once: one message
        quiet = tick + MESSAGE_GAP;
        if (chat.on()) Donut.say("§d" + displayName + "§f: blocks changed around Y " + (y + 8) + " at §a" + ((cx << 4) + 8) + " " + ((cz << 4) + 8));
        if (sound.on()) Donut.sound("random.orb");
    }

    private long[] content(WorldChunk chunk) {
        if (alone == null) alone = alone();
        WorldChunkSection[] sections = chunk.getSections();
        long[] out = new long[sections.length];
        for (int i = LOWEST >> 4; i < sections.length; i++) {
            if (sections[i] == null || sections[i].isEmpty()) continue;
            long sum = 0;
            for (char state : sections[i].getBlockStates()) if (!alone[state >> 4]) sum += mix(state);
            out[i] = sum;
        }
        return out;
    }

    /** Spreads the number of a state, or two swapped blocks could add up to the same. */
    private static long mix(char state) {
        long x = (state + 1L) * 0x9E3779B97F4A7C15L;
        return (x ^ x >>> 31) * 0xBF58476D1CE4E5B9L;
    }

    private static boolean[] alone() {
        boolean[] out = new boolean[4096];
        for (Block block : Block.REGISTRY) {
            Material m = block.getMaterial();
            out[Block.getId(block)] = m == Material.AIR || m.isLiquid() || m.isReplaceable() || block.ticksRandomly() || block instanceof LeavesBlock
                || block == Blocks.DIRT || block == Blocks.SNOW || block == Blocks.FIRE;
        }
        return out;
    }

    @Override public void onRender3d() {
        if (marks.isEmpty() || mc.world != world) return;
        var view = EspDraw.view();
        double far = range.dbl() * range.dbl();
        int line = color.argb(), fill = Colors.mulAlpha(line, opacity.flt());
        Render3D.begin(walls.on(), 2);
        for (Box b : marks.values()) {
            double x = b.minX + 8, y = (b.minY + b.maxY) / 2, z = b.minZ + 8;
            if (view.dist2(x, y, z) > far) continue;
            if (tracers.on()) EspDraw.tracer(x, y, z, walls.on(), line);
            if (!view.onScreen(x, y, z, 15)) continue;
            Render3D.outline(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, line);
            if (opacity.dbl() > 0) Render3D.fill(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, fill);
        }
        Render3D.end();
    }
}
