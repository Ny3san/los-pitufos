package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One model of {@code assets/pitufosclient/cosmetics.json} or {@code knives.json}, the same files and the same class for
 * every version. {@code cosmeticos/cosmetics/export.py} writes them from the Blender scenes and describes what is in them. One unit
 * is a pixel and y points down, from the joint of the part of the player it sits on or from the handle of the knife.
 */
final class CosmeticModel {
    static final List<CosmeticModel> ALL = load("cosmetics.json");
    /** Clips of the file, in its order; only wings have the last. All are loops of the same length, so they stay in step while they mix. */
    private static final int IDLE = 0, MOVE = 1, FALL = 2, SNEAK = 3, FLY = 4;
    private static final int LOOP = 64, SAMPLES = 32, KEY = 7;
    /** Per corner in the file: place, normal, tint, material, two bones and the share of the first. */
    private static final int CORNER = 16;
    /** In blocks squared: beyond the first {@link #lod}, beyond the second the one of that. */
    private static final int[] DETAIL = {5 * 5, 10 * 10};
    /** The two lights of the game's entities, for the reflections. */
    private static final float[] LIGHTS = {0.162f, 0.808f, -0.566f, -0.162f, 0.808f, 0.566f};

    final String name, slot, part;
    final int[] palette;
    /** The colors as drawn, and which of them are the main part, that the player can paint. */
    private final int[] drawn;
    private final boolean[] main;
    private final float[] rough, metal;
    private final boolean[] glows;
    /** Parent and joint of each bone; parents come first. */
    private final float[] joints;
    private String mesh, clips;
    /** The same model with fewer corners (Decimate in export.py), for players further away, which may have such a model itself; null when the file has none. */
    final CosmeticModel lod;

    // since it was first worn
    /** How far it reaches down into the head, in pixels. */
    private float sunk;
    /** Four corners per face, the glowing faces last, from {@link #glowFrom}. */
    int[] quads;
    int glowFrom;
    /** The part of {@link #quads} that the camera of the last {@link #shade} can see: all but the backs of closed bodies. */
    int[] shown;
    int shownCount, shownGlowFrom;
    /** Whether the model has holes only where another of its bodies covers them, and per face whether its body is closed: then nobody sees the back. */
    private final boolean closed;
    private boolean[] backless;
    /** Per edge: its two corners, then the faces beside it as places in {@link #quads}, -1 for none. */
    private int[] edges;
    private boolean[] lit;
    /** Per corner x, y, z and normal: at rest, in this frame, and as the camera sees them. */
    private float[] rest;
    float[] at, seen;
    int[] colors;
    private float[] tints, shares;
    private byte[] materials, bones;
    /** Whether {@link #at} is the pose without motion. */
    private boolean resting;
    private short[] keys;
    private float[] turns, lights;

    private CosmeticModel(JsonObject json) {
        name = json.get("name").getAsString();
        slot = json.get("slot").getAsString();
        part = json.get("part").getAsString();
        closed = json.has("closed");
        JsonArray all = json.getAsJsonArray("materials");
        palette = new int[all.size()];
        rough = new float[palette.length];
        metal = new float[palette.length];
        glows = new boolean[palette.length];
        main = new boolean[palette.length];
        for (int i = 0; i < palette.length; i++) {
            JsonArray material = all.get(i).getAsJsonArray();
            palette[i] = 0xFF000000 | Integer.parseInt(material.get(0).getAsString(), 16);
            rough[i] = material.get(1).getAsFloat();
            metal[i] = material.get(2).getAsFloat();
            glows[i] = material.get(3).getAsFloat() >= 0.5f;
            main[i] = material.size() > 4;
        }
        drawn = palette.clone();
        mesh = json.get("mesh").getAsString();
        JsonArray rig = json.getAsJsonArray("bones");
        joints = new float[rig == null ? 0 : rig.size() * 4];
        for (int i = 0; i < joints.length; i++) joints[i] = rig.get(i / 4).getAsJsonArray().get(i % 4).getAsFloat();
        clips = rig == null ? null : json.get("clips").getAsString();
        JsonObject fewer = json.getAsJsonObject("lod");
        if (fewer == null) {
            lod = null;
            return;
        }
        JsonObject same = new JsonObject();
        for (java.util.Map.Entry<String, JsonElement> e : json.entrySet()) if (!e.getKey().equals("lod") && !e.getKey().equals("closed")) same.add(e.getKey(), e.getValue());
        for (java.util.Map.Entry<String, JsonElement> e : fewer.entrySet()) same.add(e.getKey(), e.getValue());
        lod = new CosmeticModel(same);
    }

    static List<CosmeticModel> load(String file) {
        List<CosmeticModel> all = new ArrayList<>();
        try (InputStreamReader in = new InputStreamReader(CosmeticModel.class.getResourceAsStream("/assets/pitufosclient/" + file), StandardCharsets.UTF_8)) {
            for (JsonElement json : new JsonParser().parse(in).getAsJsonArray()) all.add(new CosmeticModel(json.getAsJsonObject()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return all;
    }

    /** The modes of a slot, "None" first. */
    static String[] names(String slot) {
        List<String> names = new ArrayList<>(List.of("None"));
        for (CosmeticModel m : ALL) if (m.slot.equals(slot)) names.add(m.name);
        return names.toArray(String[]::new);
    }

    /** Null for "None". */
    static CosmeticModel of(String name) { return of(ALL, name); }

    static CosmeticModel of(List<CosmeticModel> models, String name) {
        for (CosmeticModel m : models) if (m.name.equals(name)) return m;
        return null;
    }

    boolean wings() { return name.endsWith("Wings"); }
    boolean rigged() { return joints.length > 0; }

    /** What is worn of it at this distance, in blocks squared. */
    CosmeticModel from(double away) {
        CosmeticModel m = this;
        for (int step = 0; step < DETAIL.length && m.lod != null && away > DETAIL[step]; step++) m = m.lod;
        return m;
    }

    /** The size a player chose, as it can be worn: what goes around the head is never narrower than it. */
    float fit(float size) { return slot.equals("Face") ? Math.max(1, size) : size; }

    /** The height that stays where it is while the size changes: a hat grows from the top of the head, the rest from the middle of its part. */
    float middle() { return slot.equals("Hat") ? -8 : part.equals("head") ? -4 : 5; }

    /** How far a hat has to rise: over a helmet, and out of the head once it has become too narrow to go around it. */
    float rise(float size, boolean helmet) {
        if (!slot.equals("Hat")) return 0;
        if (at == null) unpack();
        return (helmet ? 1 : 0) + sunk * size * Math.max(0, Math.min(1, (1 - size) * 6));
    }

    /** Puts the main part in one color, its darker pieces as much darker as they are drawn. Null: as drawn. */
    void paint(Integer rgb) {
        int brightest = 1;
        for (int i = 0; i < drawn.length; i++) if (main[i]) brightest = Math.max(brightest, light(drawn[i]));
        for (int i = 0; i < drawn.length; i++) {
            palette[i] = drawn[i];
            if (rgb == null || !main[i]) continue;
            float share = light(drawn[i]) / (float) brightest;
            // black would hide the light and with it the shape
            palette[i] = pack(Math.max(24, (rgb >> 16 & 255) * share), Math.max(24, (rgb >> 8 & 255) * share), Math.max(24, (rgb & 255) * share));
        }
    }

    private static int light(int rgb) { return Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255)); }

    // ---- how the player moves

    /** How much of each clip shows. Every change starts and ends softly, whatever the player does. */
    static final class Motion {
        /** Value and speed of moving, falling, sneaking and flying with an elytra. */
        private final float[] eased = new float[8];
        /** In ticks, as fast as the player wants it. */
        private double loop;
        private long last;

        /** @param speed of the player over the ground, 1 for a sprint; drop: blocks fallen in a tick; pace: of the animation, 1 is normal */
        void step(float speed, float drop, boolean sneaking, boolean flying, double pace, boolean wings) {
            long now = System.nanoTime();
            float seconds = Math.min(0.25f, (now - last) / 1e9f);
            last = now;
            ease(0, Math.min(1, speed), 7, seconds);
            ease(2, Math.max(0, Math.min(1, (drop - 0.2f) / 0.5f)), 8, seconds);
            ease(4, sneaking ? 1 : 0, 6.5f, seconds);
            ease(6, flying ? 1 : 0, 8, seconds);
            float climb = wings ? eased[6] * Math.max(0, Math.min(1, -drop)) : 0; // up takes more strokes than gliding down
            loop += seconds * 20 * pace * (1 + climb);
        }

        double ticks() { return loop; }

        /** A spring without a bounce. */
        private void ease(int i, float target, float stiff, float seconds) {
            float off = eased[i] - target, fade = (float) Math.exp(-stiff * seconds), push = (eased[i + 1] + stiff * off) * seconds;
            eased[i + 1] = (eased[i + 1] - stiff * push) * fade;
            eased[i] = target + (off + push) * fade;
        }
    }

    /** Puts every corner where it belongs now. {@code folded}: how far something just put on is still closed; {@code motion} null: at rest. */
    void pose(Motion motion, float folded) {
        if (at == null) unpack();
        if (!rigged()) return;
        boolean still = motion == null && folded <= 0.001f;
        if (still && resting) return; // as the player before left it
        resting = still;
        double time = motion == null ? 0 : motion.loop % LOOP / LOOP * SAMPLES;
        int sample = (int) time % SAMPLES, next = (sample + 1) % SAMPLES;
        float between = (float) (time - (int) time);
        for (int bone = 0; bone < joints.length / 4; bone++) {
            key(IDLE, bone, sample, next, between, 1);
            if (motion != null) {
                key(MOVE, bone, sample, next, between, motion.eased[0]);
                key(FALL, bone, sample, next, between, motion.eased[2]);
                if (wings()) key(FLY, bone, sample, next, between, motion.eased[6]);
            }
            key(SNEAK, bone, sample, next, between, Math.max(folded, motion == null ? 0 : motion.eased[4]));
            turn(bone);
        }
        for (int c = 0, i = 0; i < at.length; c++, i += 6) {
            int a = bones[c * 2] * 12, b = bones[c * 2 + 1] * 12;
            float share = shares[c], other = 1 - share;
            for (int row = 0; row < 3; row++) {
                int m = a + row * 4, n = b + row * 4;
                float x = turns[m] * share + turns[n] * other, y = turns[m + 1] * share + turns[n + 1] * other, z = turns[m + 2] * share + turns[n + 2] * other;
                at[i + row] = x * rest[i] + y * rest[i + 1] + z * rest[i + 2] + turns[m + 3] * share + turns[n + 3] * other;
                at[i + 3 + row] = x * rest[i + 3] + y * rest[i + 4] + z * rest[i + 5];
            }
        }
    }

    /** Mixes the pose of a clip into the key. */
    private void key(int clip, int bone, int sample, int next, float between, float share) {
        if (share <= 0.001f) return;
        int a = ((clip * (joints.length / 4) + bone) * SAMPLES + sample) * KEY, b = a + (next - sample) * KEY;
        float side = 0;
        for (int i = 0; i < 4; i++) side += key[i] * keys[a + i];
        for (int i = 0; i < KEY; i++) {
            float value = (keys[a + i] + (keys[b + i] - keys[a + i]) * between) / (i < 4 ? side < 0 ? -32767f : 32767f : 256f);
            key[i] = share >= 1 ? value : key[i] + (value - key[i]) * share;
        }
    }

    /** The rows of the matrix of a bone: its own turn around its joint, then that of its parent. */
    private void turn(int bone) {
        float x = key[0], y = key[1], z = key[2], w = key[3], s = 2 / (x * x + y * y + z * z + w * w);
        float[] own = local;
        own[0] = 1 - s * (y * y + z * z); own[1] = s * (x * y - z * w); own[2] = s * (x * z + y * w);
        own[4] = s * (x * y + z * w); own[5] = 1 - s * (x * x + z * z); own[6] = s * (y * z - x * w);
        own[8] = s * (x * z - y * w); own[9] = s * (y * z + x * w); own[10] = 1 - s * (x * x + y * y);
        int joint = bone * 4 + 1, parent = (int) joints[bone * 4] * 12, out = bone * 12;
        for (int row = 0; row < 12; row += 4)
            own[row + 3] = joints[joint + row / 4] + key[4 + row / 4] - own[row] * joints[joint] - own[row + 1] * joints[joint + 1] - own[row + 2] * joints[joint + 2];
        if (parent < 0) {
            System.arraycopy(own, 0, turns, out, 12);
            return;
        }
        for (int row = 0; row < 12; row += 4) for (int column = 0; column < 4; column++)
            turns[out + row + column] = turns[parent + row] * own[column] + turns[parent + row + 1] * own[4 + column] + turns[parent + row + 2] * own[8 + column] + (column == 3 ? turns[parent + row + 3] : 0);
    }

    private final float[] local = new float[12], key = new float[KEY];

    /**
     * Colors for this frame, as roughness and metal look from the camera: the game itself only knows matt surfaces. Also
     * fills {@link #seen}. {@code view} takes the model to the camera, column by column.
     */
    void shade(float[] view) {
        float scale = (float) Math.sqrt(view[0] * view[0] + view[1] * view[1] + view[2] * view[2]);
        boolean flat = scale > 0.5f; // a picture in a menu: seen straight on, and there y points down
        float up = flat ? -1 : 1;
        if (lights == null) prepare();
        for (int i = 0; i < at.length; i += 6) {
            float x = at[i], y = at[i + 1], z = at[i + 2];
            seen[i] = view[0] * x + view[4] * y + view[8] * z + view[12];
            seen[i + 1] = view[1] * x + view[5] * y + view[9] * z + view[13];
            seen[i + 2] = view[2] * x + view[6] * y + view[10] * z + view[14];
        }
        cull(view, flat);
        for (int c = 0, i = 0; i < at.length; c++, i += 6) {
            if (!lit[c]) continue;
            float a = at[i + 3], b = at[i + 4], d = at[i + 5], px = seen[i], py = seen[i + 1], pz = seen[i + 2];
            float nx = view[0] * a + view[4] * b + view[8] * d, ny = view[1] * a + view[5] * b + view[9] * d, nz = view[2] * a + view[6] * b + view[10] * d;
            float length = 1 / Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
            nx *= length; ny *= length; nz *= length;
            int material = materials[c], base = palette[material];
            float red = tints[c * 3] * (base >> 16 & 255), green = tints[c * 3 + 1] * (base >> 8 & 255), blue = tints[c * 3 + 2] * (base & 255);
            if (glows[material]) { // lit from all sides
                seen[i + 3] = 0; seen[i + 4] = up; seen[i + 5] = 0;
                colors[c] = pack(red, green, blue);
                continue;
            }
            // the light of the sky reaches around the edges, or upright sides turn grey
            float ly = ny + 0.3f * up, round = 1 / Math.max(1e-6f, (float) Math.sqrt(nx * nx + ly * ly + nz * nz));
            seen[i + 3] = nx * round; seen[i + 4] = ly * round; seen[i + 5] = nz * round;
            float gloss = 1 - rough[material];
            if (gloss > 0.35f) {
                float vx = 0, vy = 0, vz = 1;
                if (!flat) {
                    float far = -1 / Math.max(1e-6f, (float) Math.sqrt(px * px + py * py + pz * pz));
                    vx = px * far; vy = py * far; vz = pz * far;
                }
                float facing = nx * vx + ny * vy + nz * vz;
                if (facing < 0) { facing = -facing; vx = -vx; vy = -vy; vz = -vz; }
                float rx = 2 * facing * nx - vx, ry = (2 * facing * ny - vy) * up, rz = 2 * facing * nz - vz;
                float wide = 0.2f + rough[material], sky = Math.max(0, Math.min(1, (ry + wide) / (2 * wide)));
                sky = sky * sky * (3 - 2 * sky);
                float shine = Math.max(rx * LIGHTS[0] + ry * LIGHTS[1] + rz * LIGHTS[2], rx * LIGHTS[3] + ry * LIGHTS[4] + rz * LIGHTS[5]);
                float iron = metal[material], edge = 1 - facing;
                float spot = shine <= 0 ? 0 : shine / (lights[material] * (1 - shine) + shine) * gloss * gloss; // Schlick's quick power
                float white = 255 * (spot * 0.8f + edge * edge * edge * sky * gloss * 0.3f), mirror = 1 + iron * (sky * 0.65f - 0.3f);
                red = red * mirror + white * (1 - iron + iron * (base >> 16 & 255) / 255);
                green = green * mirror + white * (1 - iron + iron * (base >> 8 & 255) / 255);
                blue = blue * mirror + white * (1 - iron + iron * (base & 255) / 255);
            }
            colors[c] = pack(red, green, blue);
        }
    }

    /** Fills {@link #shown} and marks its corners in {@link #lit}. */
    private void cull(float[] view, boolean flat) {
        float mirror = view[0] * (view[5] * view[10] - view[6] * view[9]) - view[4] * (view[1] * view[10] - view[2] * view[9]) + view[8] * (view[1] * view[6] - view[2] * view[5]), side = Math.signum(mirror);
        Arrays.fill(lit, false);
        int to = 0;
        for (int f = 0; f < quads.length; f += 4) {
            if (f == glowFrom) shownGlowFrom = to;
            // the game draws a face as two triangles, and a bent one can show only one of them
            if (!flat && backless[f / 4] && facing(f, 1, 2) * side <= 0 && facing(f, 2, 3) * side <= 0) continue;
            for (int i = 0; i < 4; i++) lit[shown[to++] = quads[f + i]] = true;
        }
        if (glowFrom == quads.length) shownGlowFrom = to;
        shownCount = to;
    }

    /** Above 0 if the triangle of a face runs counterclockwise for the camera, which is at 0, 0, 0. */
    private float facing(int face, int second, int third) {
        int a = quads[face] * 6, b = quads[face + second] * 6, c = quads[face + third] * 6;
        float x = seen[b] - seen[a], y = seen[b + 1] - seen[a + 1], z = seen[b + 2] - seen[a + 2];
        float u = seen[c] - seen[a], v = seen[c + 1] - seen[a + 1], w = seen[c + 2] - seen[a + 2];
        return -((y * w - z * v) * seen[a] + (z * u - x * w) * seen[a + 1] + (x * v - y * u) * seen[a + 2]);
    }

    /** Two corners for each edge where the model ends or turns away from the camera of the last {@link #shade}. Returns how many numbers it wrote. */
    int silhouette(int[] to) {
        int count = 0;
        for (int e = 0; e < edges.length; e += 4) {
            if (edges[e + 3] < 0 && closed) continue;
            if (edges[e + 3] >= 0) {
                int one = turned(edges[e + 2]);
                if (one != 0 && one == turned(edges[e + 3])) continue;
            }
            to[count++] = edges[e];
            to[count++] = edges[e + 1];
        }
        return count;
    }

    /** 1 or -1, or 0 for a face that is bent so that its triangles differ. */
    private int turned(int face) {
        boolean one = facing(face, 1, 2) > 0;
        return one != facing(face, 2, 3) > 0 ? 0 : one ? 1 : -1;
    }

    int edgeCount() { return edges.length / 4; }

    private static int pack(float red, float green, float blue) {
        return 0xFF000000 | Math.min(255, (int) red) << 16 | Math.min(255, (int) green) << 8 | Math.min(255, (int) blue);
    }

    /** How small the highlight of each material is. */
    private void prepare() {
        lights = new float[palette.length];
        for (int i = 0; i < lights.length; i++) lights[i] = 6 + 90 * (1 - rough[i]) * (1 - rough[i]);
    }

    // ---- the file

    private void unpack() {
        ByteBuffer in = ByteBuffer.wrap(Base64.getDecoder().decode(mesh)).order(ByteOrder.LITTLE_ENDIAN);
        int corners = in.getInt(), faces = in.getInt();
        if (in.remaining() != corners * CORNER + faces * 8) throw new IllegalStateException("The model " + name + " is cut off");
        rest = new float[corners * 6];
        seen = new float[corners * 6];
        colors = new int[corners];
        tints = new float[corners * 3];
        shares = new float[corners];
        materials = new byte[corners];
        bones = new byte[corners * 2];
        for (int c = 0; c < corners; c++) {
            for (int i = 0; i < 3; i++) rest[c * 6 + i] = in.getShort() / 256f;
            for (int i = 3; i < 6; i++) rest[c * 6 + i] = in.get() / 127f;
            if (Math.abs(rest[c * 6]) < 4 && Math.abs(rest[c * 6 + 2]) < 4) sunk = Math.max(sunk, 8 + rest[c * 6 + 1]);
            for (int i = 0; i < 3; i++) tints[c * 3 + i] = (in.get() & 255) / 127.5f;
            materials[c] = in.get();
            bones[c * 2] = in.get();
            bones[c * 2 + 1] = in.get();
            shares[c] = (in.get() & 255) / 255f;
        }
        int[] file = new int[faces * 4];
        for (int i = 0; i < file.length; i++) file[i] = in.getShort() & 0xFFFF;
        quads = new int[file.length];
        int to = 0;
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) glowFrom = to;
            for (int f = 0; f < file.length; f += 4) if (glows[materials[file[f]]] == (pass == 1)) {
                System.arraycopy(file, f, quads, to, 4);
                to += 4;
            }
        }
        if (clips != null) {
            turns = new float[joints.length * 3];
            var motions = ByteBuffer.wrap(Base64.getDecoder().decode(clips)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            keys = new short[motions.remaining()];
            motions.get(keys);
        }
        mesh = clips = null;
        at = rest.clone();
        connect();
    }

    /** Finds the edges, and which bodies are closed. Corners in one place that move together count as one. */
    private void connect() {
        Map<List<Float>, Integer> places = new HashMap<>();
        int[] place = new int[colors.length], body = new int[colors.length];
        for (int c = 0; c < place.length; c++) {
            Integer same = places.putIfAbsent(List.of(rest[c * 6], rest[c * 6 + 1], rest[c * 6 + 2], (float) bones[c * 2], (float) bones[c * 2 + 1], shares[c]), c);
            place[c] = same == null ? c : same;
            body[c] = c;
        }
        // an edge between two faces is written once in each direction
        Map<Long, Integer> open = new HashMap<>();
        int[] found = new int[quads.length * 4];
        int count = 0;
        for (int i = 0; i < quads.length; i++) {
            int face = i & ~3, a = quads[i], b = quads[face | i + 1 & 3], from = place[a], to = place[b];
            if (from == to) continue;
            body[root(body, from)] = root(body, to);
            Integer other = open.remove((long) to << 32 | from);
            if (other != null) {
                found[other + 3] = face;
                continue;
            }
            found[count] = a;
            found[count + 1] = b;
            found[count + 2] = face;
            found[count + 3] = -1;
            // a third face on one edge leaves the one before it without a neighbour
            open.put((long) from << 32 | to, count);
            count += 4;
        }
        edges = Arrays.copyOf(found, count);
        boolean[] holes = new boolean[colors.length];
        for (int e = 0; e < count; e += 4) if (edges[e + 3] < 0 && !closed) holes[root(body, place[edges[e]])] = true;
        backless = new boolean[quads.length / 4];
        for (int f = 0; f < quads.length; f += 4) backless[f / 4] = !holes[root(body, place[quads[f]])];
        shown = new int[quads.length];
        lit = new boolean[colors.length];
    }

    private static int root(int[] body, int at) {
        while (body[at] != at) at = body[at] = body[body[at]];
        return at;
    }
}
