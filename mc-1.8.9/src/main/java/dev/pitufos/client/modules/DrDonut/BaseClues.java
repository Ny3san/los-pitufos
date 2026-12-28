package dev.pitufos.client.modules.DrDonut;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.WorldChunkSection;

/** One marker per kind per chunk, even in very large farms. */
final class BaseClues {
    /** What the menu switches on and off. */
    enum Group {
        PLAYERS("Players", "Players below the surface", "#61ACFF", new ItemStack(Items.SKULL, 1, 3)),
        STORAGE("Storage", "Chests, furnaces, redstone", "#FFC555", block(Blocks.CHEST)),
        FARMS("Farms", "Crops and long vines", "#85E58A", new ItemStack(Items.WHEAT)),
        BUILDS("Builds", "Torches, shafts, obsidian", "#FF8954", block(Blocks.TORCH)),
        HIDDEN("Hidden blocks", "Light without a source", "#FF66D9", new ItemStack(Items.GLOWSTONE_DUST));

        final String label, hint, color;
        final ItemStack icon;

        Group(String label, String hint, String color, ItemStack icon) {
            this.label = label;
            this.hint = hint;
            this.color = color;
            this.icon = icon;
        }
    }

    enum Kind {
        STORAGE(Group.STORAGE, "Storage", 2, block(Blocks.CHEST)),
        EQUIPMENT(Group.STORAGE, "Equipment", 6, block(Blocks.ENDER_CHEST)),
        MACHINE(Group.STORAGE, "Machines", 3, block(Blocks.HOPPER)),
        DISPLAY(Group.STORAGE, "Armor / frames", 2, new ItemStack(Items.ARMOR_STAND)),
        REDSTONE(Group.STORAGE, "Redstone parts", 2, new ItemStack(Items.REDSTONE)),
        CROPS(Group.FARMS, "Crops", 1, new ItemStack(Items.WHEAT)),
        GROWTH(Group.FARMS, "Tall growth", 3, block(Blocks.VINE)),
        LIGHT(Group.BUILDS, "Lighting", 1, block(Blocks.TORCH)),
        OBSIDIAN(Group.BUILDS, "Obsidian", 1, block(Blocks.OBSIDIAN)),
        SHAFT(Group.BUILDS, "Dug shaft", 6, block(Blocks.LADDER)),
        FILLED(Group.BUILDS, "Refilled shaft", 6, block(Blocks.STONE)),
        HIDDEN(Group.HIDDEN, "Hidden light", 6, new ItemStack(Items.GLOWSTONE_DUST)),
        LIVE(Group.PLAYERS, "Live Players", 15, new ItemStack(Items.SKULL, 1, 3));

        final Group group;
        final String label;
        final ItemStack icon;
        final int weight;

        Kind(Group group, String label, int weight, ItemStack icon) {
            this.group = group;
            this.label = label;
            this.weight = weight;
            this.icon = icon;
        }
    }

    private static ItemStack block(Block block) { return new ItemStack(Item.byBlock(block)); }

    static final Kind[] KINDS = Kind.values();
    static final Group[] GROUPS = Group.values();

    record Marker(Kind kind, int count, BlockPos pos, Box box, String player) {
        String label() { return player == null ? kind.label : player; }
        boolean live() { return kind == Kind.LIVE; }
        int points() { return count * kind.weight; }
    }

    /** Box over the whole 16x16 chunk, at the depth of what was found in it. */
    static Box chunkBox(int cx, int cz, int minY, int maxY) {
        int x = cx << 4, z = cz << 4;
        return new Box(x, minY - 1, z, x + 16, Math.max(maxY + 2, minY + 4), z + 16);
    }

    static Box blockBox(BlockPos p) { return new Box(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 1, p.getZ() + 1); }

    private static final Map<Block, Kind> OF = new java.util.HashMap<>();
    static {
        of(Kind.STORAGE, Blocks.CHEST, Blocks.TRAPPED_CHEST);
        of(Kind.EQUIPMENT, Blocks.ENDER_CHEST, Blocks.BEACON, Blocks.ENCHANTING_TABLE);
        of(Kind.MACHINE, Blocks.HOPPER, Blocks.FURNACE, Blocks.LIT_FURNACE, Blocks.DISPENSER, Blocks.DROPPER, Blocks.BREWING_STAND, Blocks.CRAFTING_TABLE,
            Blocks.REPEATER, Blocks.POWERED_REPEATER, Blocks.COMPARATOR, Blocks.POWERED_COMPARATOR, Blocks.PISTON, Blocks.STICKY_PISTON, Blocks.REDSTONE_WIRE);
        of(Kind.REDSTONE, Blocks.REDSTONE_TORCH, Blocks.UNLIT_REDSTONE_TORCH, Blocks.REDSTONE_BLOCK, Blocks.REDSTONE_LAMP, Blocks.LIT_REDSTONE_LAMP, Blocks.LEVER,
            Blocks.DAYLIGHT_DETECTOR, Blocks.INVERTED_DAYLIGHT_DETECTOR);
        of(Kind.CROPS, Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.PUMPKIN_STEM, Blocks.MELON_STEM);
        of(Kind.GROWTH, Blocks.VINE);
        of(Kind.LIGHT, Blocks.TORCH, Blocks.LIT_PUMPKIN); // sea lanterns belong to ocean monuments
        of(Kind.OBSIDIAN, Blocks.OBSIDIAN);
    }

    private static void of(Kind kind, Block... blocks) { for (Block block : blocks) OF.put(block, kind); }

    /** By block number, for the scan that asks for every block in a section. */
    private static final Kind[] BY_ID = new Kind[4096];
    static { OF.forEach((block, kind) -> BY_ID[Block.getId(block)] = kind); }

    /** The blocks as the game keeps them: block number * 16 + data. */
    private static final int STONE = Block.getId(Blocks.STONE) << 4, GRAVEL = Block.getId(Blocks.GRAVEL) << 4;
    /** Blocks of vine one below the other, layers of stone in a row that make a refilled shaft, and blocks that make a dug one. */
    private static final int LONG_VINE = 16, FILLED_LAYERS = 2, FILLED_TOP = 64, SHAFT = 8, SHAFT_TOP = 60, LIGHT_TOP = 64;

    private final int[] counts = new int[KINDS.length];
    private final BlockPos[] first = new BlockPos[KINDS.length];
    private final char[][] blocks = new char[16][];
    private final int x0, z0;

    private BaseClues(WorldChunk chunk) {
        x0 = chunk.chunkX << 4;
        z0 = chunk.chunkZ << 4;
        WorldChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < 16; i++) if (sections[i] != null) blocks[i] = sections[i].getBlockStates();
    }

    private void hit(Kind kind, int x, int y, int z) {
        if (counts[kind.ordinal()]++ == 0) first[kind.ordinal()] = new BlockPos(x0 + x, y, z0 + z);
    }

    /** Inside the chunk; air above and below the world. */
    private int at(int x, int y, int z) {
        char[] section = y < 0 || y > 255 ? null : blocks[y >> 4];
        return section == null ? 0 : section[(y & 15) << 8 | z << 4 | x];
    }

    static List<Marker> scan(WorldChunk chunk, boolean shafts, boolean lights) {
        BaseClues clues = new BaseClues(chunk);
        for (int i = 0; i < 16; i++) {
            char[] section = clues.blocks[i];
            if (section == null) continue;
            for (int j = 0; j < 4096; j++) {
                Kind kind = BY_ID[section[j] >> 4];
                if (kind == null) continue;
                int x = j & 15, y = (i << 4) + (j >> 8), z = j >> 4 & 15;
                if (kind != Kind.GROWTH || clues.longVine(x, y, z)) clues.hit(kind, x, y, z);
            }
        }
        if (shafts) {
            clues.shafts();
            clues.filledShafts();
        }
        if (lights) clues.hiddenLights(chunk);
        List<Marker> markers = new ArrayList<>();
        for (Kind kind : KINDS) {
            BlockPos pos = clues.first[kind.ordinal()];
            if (pos != null) markers.add(new Marker(kind, clues.counts[kind.ordinal()], pos, blockBox(pos), null));
        }
        return markers;
    }

    /** True at the lower end of a long vine, so each one counts once. */
    private boolean longVine(int x, int y, int z) {
        if (BY_ID[at(x, y - 1, z) >> 4] == Kind.GROWTH) return false;
        for (int i = 1; i < LONG_VINE; i++) if (BY_ID[at(x, y + i, z) >> 4] != Kind.GROWTH) return false;
        return true;
    }

    /** A hole dug straight down: a tall column of air, one block wide, with walls on all sides. shortcut: skips the edge columns of the chunk; read the neighbours if shafts get missed. */
    private void shafts() {
        for (int x = 1; x < 15; x++) for (int z = 1; z < 15; z++) {
            int height = 0;
            for (int y = 1; y <= SHAFT_TOP; y++) {
                boolean open = at(x, y, z) == 0 && at(x - 1, y, z) != 0 && at(x + 1, y, z) != 0 && at(x, y, z - 1) != 0 && at(x, y, z + 1) != 0;
                height = open ? height + 1 : 0;
                if (height == SHAFT) hit(Kind.SHAFT, x, y, z);
            }
        }
    }

    /**
     * Someone who dug straight down and filled the hole with stone left a stone column, one or two blocks wide, inside
     * patches of granite and the like. shortcut: skips the edge columns of the chunk, like {@link #shafts}.
     */
    private void filledShafts() {
        for (int size = 1; size <= 2; size++) for (int x = 1; x < 16 - size; x++) for (int z = 1; z < 16 - size; z++) {
            int layers = 0;
            for (int y = 1; y < FILLED_TOP; y++) {
                if (!plug(x, y, z, size)) { layers = 0; continue; }
                if (++layers != FILLED_LAYERS || !stone(at(x, y + 1, z)) || !stone(at(x, y - layers, z))) continue;
                hit(Kind.FILLED, x, y, z);
            }
        }
    }

    /** One layer: {@code size} x {@code size} of stone with the same patch block all around, corners too. */
    private boolean plug(int x, int y, int z, int size) {
        int ring = at(x - 1, y, z - 1);
        if (!patch(ring)) return false;
        for (int dx = -1; dx <= size; dx++) for (int dz = -1; dz <= size; dz++) {
            boolean inside = dx >= 0 && dx < size && dz >= 0 && dz < size;
            if (at(x + dx, y, z + dz) != (inside ? STONE : ring)) return false;
        }
        return true;
    }

    /** Granite, diorite and andesite are stone with data 1, 3 and 5. */
    private static boolean patch(int state) { return state == STONE + 1 || state == STONE + 3 || state == STONE + 5 || state == GRAVEL; }
    private static boolean stone(int state) { return state == STONE || patch(state); }

    /**
     * Servers that hide blocks often leave their light. Light always comes from a brighter neighbour, so a lit block
     * without one, that does not shine by itself, is where a light was taken out. shortcut: skips the edge columns, like {@link #shafts}.
     */
    private void hiddenLights(WorldChunk chunk) {
        WorldChunkSection[] sections = chunk.getSections();
        for (int y = 1; y < LIGHT_TOP; y++) {
            if (sections[y >> 4] == null) continue;
            for (int z = 1; z < 15; z++) for (int x = 1; x < 15; x++) {
                int light = light(sections, x, y, z);
                if (light <= 1 || Block.byId(at(x, y, z) >> 4).getLight() >= light) continue;
                if (light(sections, x - 1, y, z) > light || light(sections, x + 1, y, z) > light || light(sections, x, y - 1, z) > light
                    || light(sections, x, y + 1, z) > light || light(sections, x, y, z - 1) > light || light(sections, x, y, z + 1) > light) continue;
                hit(Kind.HIDDEN, x, y, z);
            }
        }
    }

    private static int light(WorldChunkSection[] sections, int x, int y, int z) { return sections[y >> 4] == null ? 0 : sections[y >> 4].getBlockLight(x, y & 15, z); }
}
