package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * One cosmetic of {@code assets/pitufosclient/cosmetics.json}, the same file for every version. One unit is a pixel of
 * the player model and y points down, from the joint of the part it sits on. A shape is a box {x, y, z, width, height,
 * depth} or a ring around the y axis {x, y, z, radius, other y, radius there, sides}. "turn" is {x, y, z, degrees around
 * x, y, z}, "mirror" repeats the shape on the other side, "c" is one of the colors; the first can be changed.
 */
final class CosmeticModel {
    static final List<CosmeticModel> ALL = load();

    final String name, slot, part;
    final int[] palette;
    /** The first color as drawn, for the player who sets none. */
    final int color;
    /** Null without wings. They point to the side from where they meet the back. */
    final KnifeModel still = new KnifeModel(), right, left;

    private CosmeticModel(JsonObject json) {
        name = json.get("name").getAsString();
        slot = json.get("slot").getAsString();
        part = json.get("part").getAsString();
        JsonArray colors = json.getAsJsonArray("colors");
        palette = new int[colors.size()];
        for (int i = 0; i < palette.length; i++) palette[i] = 0xFF000000 | Integer.parseInt(colors.get(i).getAsString(), 16);
        color = palette[0];
        for (JsonElement shape : json.getAsJsonArray("shapes")) add(still, shape.getAsJsonObject(), false);
        JsonArray wings = json.getAsJsonArray("wings");
        right = wings == null ? null : new KnifeModel();
        left = wings == null ? null : new KnifeModel();
        if (wings != null) for (JsonElement shape : wings) {
            add(right, shape.getAsJsonObject(), false);
            add(left, shape.getAsJsonObject(), true);
        }
    }

    private static List<CosmeticModel> load() {
        List<CosmeticModel> all = new ArrayList<>();
        try (var in = new InputStreamReader(CosmeticModel.class.getResourceAsStream("/assets/pitufosclient/cosmetics.json"), StandardCharsets.UTF_8)) {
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
    static CosmeticModel of(String name) {
        for (CosmeticModel m : ALL) if (m.name.equals(name)) return m;
        return null;
    }

    private static void add(KnifeModel to, JsonObject shape, boolean mirrored) {
        shape(to, shape, mirrored);
        if (shape.has("mirror")) shape(to, shape, !mirrored);
    }

    private static void shape(KnifeModel to, JsonObject shape, boolean mirrored) {
        int color = shape.get("c").getAsInt();
        float[] turn = shape.has("turn") ? numbers(shape, "turn") : new float[6];
        if (shape.has("box")) {
            float[] b = numbers(shape, "box");
            float[] middle = {b[0] + b[3] / 2, b[1] + b[4] / 2, b[2] + b[5] / 2};
            for (int axis = 0; axis < 3; axis++) for (int end = 0; end < 2; end++) {
                float[] face = new float[12];
                for (int corner = 0; corner < 4; corner++) for (int i = 0; i < 3; i++) {
                    boolean far = i == axis ? end == 1 : i == (axis + 1) % 3 ? corner == 1 || corner == 2 : corner >= 2;
                    face[corner * 3 + i] = b[i] + (far ? b[3 + i] : 0);
                }
                quad(to, color, face, middle, turn, mirrored);
            }
            return;
        }
        float[] c = numbers(shape, "cone");
        float[] middle = {c[0], (c[1] + c[4]) / 2, c[2]};
        for (int i = 0; i < c[6]; i++) {
            double from = i / c[6] * Math.TAU, until = (i + 1) / c[6] * Math.TAU;
            quad(to, color, new float[] {
                c[0] + c[3] * (float) Math.cos(from), c[1], c[2] + c[3] * (float) Math.sin(from), c[0] + c[3] * (float) Math.cos(until), c[1], c[2] + c[3] * (float) Math.sin(until),
                c[0] + c[5] * (float) Math.cos(until), c[4], c[2] + c[5] * (float) Math.sin(until), c[0] + c[5] * (float) Math.cos(from), c[4], c[2] + c[5] * (float) Math.sin(from)}, middle, turn, mirrored);
        }
    }

    private static float[] numbers(JsonObject shape, String key) {
        JsonArray json = shape.getAsJsonArray(key);
        float[] numbers = new float[json.size()];
        for (int i = 0; i < numbers.length; i++) numbers[i] = json.get(i).getAsFloat();
        return numbers;
    }

    /** Puts the face where it belongs, its corners around so that the light falls on the side away from {@code middle}. */
    private static void quad(KnifeModel to, int color, float[] face, float[] middle, float[] turn, boolean mirrored) {
        float[] m = middle.clone();
        turn(m, 0, turn, mirrored);
        for (int i = 0; i < 12; i += 3) turn(face, i, turn, mirrored);
        float px = face[6] - face[0], py = face[7] - face[1], pz = face[8] - face[2], qx = face[9] - face[3], qy = face[10] - face[4], qz = face[11] - face[5];
        float out = 0;
        float[] normal = {py * qz - pz * qy, pz * qx - px * qz, px * qy - py * qx};
        for (int i = 0; i < 3; i++) out += normal[i] * ((face[i] + face[3 + i] + face[6 + i] + face[9 + i]) / 4 - m[i]);
        if (out < 0) for (int i = 0; i < 3; i++) {
            float swap = face[3 + i];
            face[3 + i] = face[9 + i];
            face[9 + i] = swap;
        }
        to.cap(color, face);
    }

    private static void turn(float[] at, int i, float[] turn, boolean mirrored) {
        for (int axis = 2; axis >= 0; axis--) {
            if (turn[3 + axis] == 0) continue;
            int a = (axis + 1) % 3, b = (axis + 2) % 3;
            double angle = Math.toRadians(turn[3 + axis]), u = at[i + a] - turn[a], v = at[i + b] - turn[b];
            at[i + a] = (float) (turn[a] + u * Math.cos(angle) - v * Math.sin(angle));
            at[i + b] = (float) (turn[b] + u * Math.sin(angle) + v * Math.cos(angle));
        }
        if (mirrored) at[i] = -at[i];
    }
}
