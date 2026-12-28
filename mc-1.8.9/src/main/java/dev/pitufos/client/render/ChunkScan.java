package dev.pitufos.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/** Searches the blocks of the chunks around a point, a few chunks per pass, and searches one again when a block in it changed. */
public final class ChunkScan<T> {
    public static final long BUDGET_NANOS = 2_000_000;
    /** Set by Performance: how long one pass may take. */
    public static long budgetNanos = BUDGET_NANOS;
    /** What the last pass took. */
    public static long lastNanos;
    private static final int CHUNKS_PER_PASS = 8;
    /** A chunk that keeps changing, like a running farm, waits this many passes between searches. */
    private static final int EDIT_AGE = 5;

    private static final class Entry<T> {
        WorldChunk chunk;
        int edits, pass;
        List<T> items;
    }

    private final Map<Long, Entry<T>> cache = new HashMap<>();
    private final List<T> out = new ArrayList<>();
    private final Function<WorldChunk, List<T>> search;
    private int pass, left;
    private long deadline;
    private boolean busy;

    public ChunkScan(Function<WorldChunk, List<T>> search) { this.search = search; }

    public void clear() {
        cache.clear();
        out.clear();
    }

    /** Queues the chunks whose items match for another search. They keep their items until it runs. */
    public void refresh(Predicate<List<T>> stale) { for (Entry<T> e : cache.values()) if (stale.test(e.items)) e.edits = -1; }

    /** What is known of the loaded chunks within {@code radius} chunks, nearest first. The next call reuses the list. */
    public List<T> collect(World world, int centerX, int centerZ, int radius) {
        long start = System.nanoTime();
        pass++;
        out.clear();
        left = CHUNKS_PER_PASS;
        deadline = start + budgetNanos;
        for (int ring = 0; ring <= radius; ring++) for (int dx = -ring; dx <= ring; dx++)
            for (int dz = -ring; dz <= ring; dz += Math.abs(dx) == ring || ring == 0 ? 1 : 2 * ring) visit(world.getChunkAt(centerX + dx, centerZ + dz));
        if (pass % 16 == 0) cache.values().removeIf(e -> Math.max(Math.abs(e.chunk.chunkX - centerX), Math.abs(e.chunk.chunkZ - centerZ)) > radius);
        busy = left == 0 || System.nanoTime() >= deadline;
        lastNanos = System.nanoTime() - start;
        return out;
    }

    /** The last pass did not get to all the chunks. */
    public boolean busy() { return busy; }

    private void visit(WorldChunk chunk) {
        if (chunk.isEmpty()) return; // not loaded
        long key = (long) chunk.chunkX << 32 | chunk.chunkZ & 0xFFFFFFFFL;
        Entry<T> e = cache.get(key);
        int edits = ((ChunkEdits) chunk).pitufos$edits();
        boolean fresh = e == null || e.chunk != chunk;
        if ((fresh || e.edits != edits && pass - e.pass >= EDIT_AGE) && left > 0 && System.nanoTime() < deadline) {
            left--;
            if (fresh) cache.put(key, e = new Entry<>());
            fresh = false;
            e.chunk = chunk;
            e.edits = edits;
            e.pass = pass;
            e.items = search.apply(chunk);
        }
        if (!fresh) out.addAll(e.items);
    }
}
