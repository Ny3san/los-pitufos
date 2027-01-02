package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.misc.SharedRole;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** What the players of the client show each other, as {@link Online} heard it last. The same class in every version. */
final class SharedCosmetics {
    static final String[] SLOTS = {"Hat", "Face", "Back"};
    static final int BACK = 2, SHOULDER = 3;
    /** In ms: who was not asked for this long is forgotten. */
    private static final long OLD = 180_000;
    /** In ns: how long {@link Wearer#walled} keeps its answer. */
    private static final long LOOK = 100_000_000;
    /** Written on the game's thread only. */
    private static final Map<UUID, Wearer> known = new ConcurrentHashMap<>();

    interface Wall { boolean at(int x, int y, int z); }

    /** Whether a full block lies between two places. One around the camera itself does not count: Freecam looks out of the ground. */
    static boolean wall(double x, double y, double z, double toX, double toY, double toZ, Wall wall) {
        double dx = toX - x, dy = toY - y, dz = toZ - z;
        int steps = (int) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 4) + 1;
        boolean out = false;
        for (int i = 0; i < steps; i++) {
            double k = (double) i / steps;
            boolean full = wall.at((int) Math.floor(x + dx * k), (int) Math.floor(y + dy * k), (int) Math.floor(z + dz * k));
            if (full && out) return true;
            out |= !full;
        }
        return false;
    }

    /** What someone wears, and how it moves. Skin, role and name only come from players who have you as a friend. */
    static final class Wearer {
        final CosmeticModel[] worn = new CosmeticModel[SLOTS.length];
        /** Null: as the model is drawn. */
        final Integer[] colors = new Integer[SHOULDER + 1];
        /** Of each slot and of the Mini-Me, like the colors. 1 is normal. */
        final float[] sizes = {1, 1, 1, 1}, speeds = {1, 1, 1, 1};
        boolean hideCape;
        boolean skull;
        int pets;
        /** The hash of a texture of Mojang, null for the real skin. */
        String skin;
        boolean slim;
        /** The last skin of the game and what it became, see Disguise. */
        Object plain, dressed;
        /** Null: the role of the server. */
        SharedRole role;
        /** The name of Disguise, null for the real one. */
        String alias;
        final CosmeticModel.Motion[] motions = {new CosmeticModel.Motion(), new CosmeticModel.Motion(), new CosmeticModel.Motion(), new CosmeticModel.Motion()};
        /** What each slot wore in the last frame, and since when: a new piece settles into place. */
        private final CosmeticModel[] before = new CosmeticModel[SLOTS.length];
        private final long[] since = new long[SLOTS.length];
        private long checked, looked;
        private boolean walled;

        /** Every piece one frame further, each at its own speed. See {@link CosmeticModel.Motion#step}. */
        void step(float speed, float drop, boolean sneaking, boolean flying) {
            for (int i = 0; i < motions.length; i++) {
                if (i == SHOULDER ? pets != 0 : worn[i] != null) motions[i].step(speed, drop, sneaking, flying, speeds[i], i != SHOULDER && worn[i].wings());
            }
        }

        /** How far the piece of a slot is still closed. */
        float folded(int slot) {
            long now = System.nanoTime();
            if (worn[slot] != before[slot]) since[slot] = now;
            before[slot] = worn[slot];
            float open = 1 - Math.min(1, (now - since[slot]) / 6e8f);
            return open * open * open;
        }

        /** Whether walls cover a player with feet at x, y, z from the camera. Nobody sees the cosmetics then, but the game goes on drawing them. */
        boolean walled(double fromX, double fromY, double fromZ, double x, double y, double z, Wall wall) {
            long now = System.nanoTime();
            if (now - looked < LOOK) return walled;
            looked = now;
            double dx = x - fromX, dz = z - fromZ, wide = 1.1 / Math.max(0.01, Math.sqrt(dx * dx + dz * dz)), sideX = -dz * wide, sideZ = dx * wide;
            // head, feet, the tips of the wings and the top of a hat
            return walled = wall(fromX, fromY, fromZ, x, y + 1.6, z, wall) && wall(fromX, fromY, fromZ, x, y + 0.2, z, wall)
                && wall(fromX, fromY, fromZ, x + sideX, y + 1.5, z + sideZ, wall) && wall(fromX, fromY, fromZ, x - sideX, y + 1.5, z - sideZ, wall)
                && wall(fromX, fromY, fromZ, x, y + 2.6, z, wall);
        }

        boolean coversCape() { return hideCape && worn[BACK] != null; }

        /** Models this version does not have stay away, and nobody is larger than the sliders allow. */
        private void read(JsonObject shown) {
            JsonObject look = part(shown, "look"), dress = part(shown, "dress"), role = part(dress, "role");
            JsonElement texture = dress == null ? null : dress.get("skin");
            skin = texture != null && texture.isJsonPrimitive() && texture.getAsString().matches("[0-9a-f]{50,64}") ? texture.getAsString() : null;
            slim = skin != null && dress.get("slim").getAsBoolean();
            this.role = role == null ? null : new SharedRole(role.get("name").getAsString(), role.get("color").getAsInt() & 0xFFFFFF, role.has("look") ? role.get("look").getAsString() : "");
            JsonElement named = dress == null ? null : dress.get("alias");
            alias = named != null && named.isJsonPrimitive() ? Disguise.plain(named.getAsString()) : null;
            for (int i = 0; i < SLOTS.length; i++) {
                CosmeticModel m = look == null ? null : CosmeticModel.of(look.getAsJsonArray("worn").get(i).getAsString());
                worn[i] = m != null && m.slot.equals(SLOTS[i]) ? m : null;
            }
            pets = look != null && look.has("pets") ? look.get("pets").getAsInt() & 3 : 0;
            skull = look != null && look.has("skull") && look.get("skull").getAsBoolean();
            if (look == null) return;
            hideCape = look.get("hideCape").getAsBoolean();
            // a client from before "each" has one size for all, a speed for wings only and no Mini-Me to change
            JsonArray each = look.get("each") instanceof JsonArray a ? a : null, paints = look.get("colors") instanceof JsonArray a ? a : null;
            for (int i = 0; i <= SHOULDER; i++) {
                JsonArray own = each == null ? null : each.get(i).getAsJsonArray();
                boolean wings = i == BACK && worn[i] != null && worn[i].wings();
                sizes[i] = Math.max(50, Math.min(150, own != null ? own.get(0).getAsInt() : i == SHOULDER ? 100 : look.get("size").getAsInt())) / 100f;
                speeds[i] = Math.max(0, Math.min(300, own != null ? own.get(1).getAsInt() : wings ? look.get("wingSpeed").getAsInt() : 100)) / 100f;
                JsonElement paint = own != null ? own.get(2) : paints == null || i == SHOULDER ? null : paints.get(i);
                colors[i] = paint == null || paint.isJsonNull() ? null : (Integer) (0xFF000000 | Integer.parseInt(paint.getAsString().substring(1), 16));
            }
        }

        private static JsonObject part(JsonObject of, String name) { return of != null && of.get(name) instanceof JsonObject o ? o : null; }
    }

    /** Null while nothing is known of the player. */
    static Wearer of(UUID player) { return known.get(player); }

    static void clear() { known.clear(); }

    /** The skins to keep. */
    static Set<String> skins() {
        Set<String> all = new LinkedHashSet<>();
        for (Wearer w : known.values()) if (w.skin != null) all.add(w.skin);
        return all;
    }

    /** Whom to ask for: everyone near, then the others who were not asked for longest. Bots and players without a Mojang account have no uuid of version 4. */
    static List<UUID> oldest(Collection<UUID> near, Collection<UUID> listed, int most) {
        Comparator<UUID> age = Comparator.comparingLong(id -> known.get(id) == null ? 0 : known.get(id).checked);
        List<UUID> all = new ArrayList<>(near.stream().filter(id -> id.version() == 4).sorted(age).toList());
        listed.stream().filter(id -> id.version() == 4 && !near.contains(id)).sorted(age).forEach(all::add);
        return List.copyOf(all.subList(0, Math.min(most, all.size())));
    }

    /** The answer for the players in {@code asked}; one that is missing shows nothing. */
    static void heard(JsonObject looks, List<UUID> asked) {
        long now = System.currentTimeMillis();
        known.values().removeIf(w -> now - w.checked > OLD);
        for (UUID id : asked) {
            Wearer w = known.computeIfAbsent(id, i -> new Wearer());
            w.checked = now;
            try {
                w.read(looks.getAsJsonObject(AccountCertificate.plain(id)));
            } catch (RuntimeException e) {
                w.read(null);
                PitufosClient.LOGGER.warn("Broken cosmetics of {}", id, e);
            }
        }
    }

    private SharedCosmetics() {}
}
