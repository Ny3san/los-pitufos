package dev.pitufos.client.modules.combat;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntFunction;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Where another player is going, from the positions the server sent: what the client draws trails them by some ticks.
 * shortcut: every packet counts as two ticks, which is off for a moment when a hit makes the server send an extra one.
 */
public final class Track {
    private static final Vec3d ZERO = new Vec3d(0, 0, 0);
    private static final Map<PlayerEntity, Track> ALL = new WeakHashMap<>();
    /** No position for this many ticks: the player stands still, since the server sends every second tick while they move. */
    private static final int STILL = 5;
    /** Vanilla player movement in the air per tick, and the most a held movement key adds to it. */
    private static final double GRAVITY = 0.08, FALL_DRAG = 0.98, AIR_DRAG = 0.91, KEYS = 0.026;
    /** Positions come in steps of 1/32 block, so the gravity between them is off by up to this. */
    private static final double ROUNDING = 0.02;
    /** How far ahead walls and the floor are looked for, and the height of a wall nobody jumps on. */
    private static final double SEARCH = 64, WALL = 1.1;

    private Vec3d at, before = ZERO, last = ZERO;
    /** Packets in a row that fit a free flight. */
    private int flown;
    /** Keys of a player who ran before the jump. */
    private Vec3d run = ZERO;
    private int seen;
    /** Height where the current fall started. */
    private double peak;

    /** Called for every position the server sends for {@code player}. */
    public static void packet(PlayerEntity player, Vec3d position) {
        Track track = ALL.computeIfAbsent(player, key -> new Track());
        track.before = track.at == null || player.ticks - track.seen >= STILL ? ZERO : track.last;
        track.last = track.at == null ? ZERO : position.subtract(track.at);
        double gravity = (track.before.y * FALL_DRAG * FALL_DRAG - track.last.y) / (2 * FALL_DRAG * (1 + FALL_DRAG));
        track.flown = Math.abs(gravity - GRAVITY) <= ROUNDING && track.last.y != 0 ? track.flown + 1 : 0;
        if (track.flown == 0) {
            boolean ran = Math.abs(track.before.y) < 0.01 && CombatRules.flat(track.before) > 0.2;
            track.run = ran ? CombatRules.scale(flat(track.before).normalize(), KEYS) : ZERO;
        }
        if (track.at == null || position.y >= track.at.y || player.onGround) track.peak = position.y;
        track.at = position;
        track.seen = player.ticks;
    }

    private static Vec3d flat(Vec3d v) { return new Vec3d(v.x, 0, v.z); }

    /** How far {@code player} is n ticks after now from where the client shows them, if they keep going like in the last packets. */
    static IntFunction<Vec3d> of(PlayerEntity player) {
        Track track = ALL.get(player);
        if (track == null || player.ticks - track.seen >= STILL) return tick -> ZERO;
        int age = player.ticks - track.seen;
        Vec3d from = track.at, shown = new Vec3d(player.x, player.y, player.z);
        boolean ground = player.onGround && Math.abs(track.last.y) < 0.01;
        Motion motion = ground ? new Motion(CombatRules.scale(flat(track.last), 0.5), ZERO, 0, 1) : Motion.air(track.before, track.last, track.flown, track.run);
        Vec3d flat = flat(motion.speed);
        double room = flat.length() < 0.01 ? SEARCH : free(from.add(0, WALL, 0), CombatRules.scale(flat.normalize(), SEARCH));
        double drop = ground ? 0 : free(from, new Vec3d(0, -SEARCH, 0));
        return tick -> {
            Vec3d way = motion.after(tick + age);
            double far = CombatRules.flat(way), kept = far > room ? room / far : 1;
            return from.subtract(shown).add(way.x * kept, Math.max(way.y, -drop), way.z * kept);
        };
    }

    /** Blocks {@code player} fell since the highest point; the server sends no fall distance. */
    static double fallen(PlayerEntity player) {
        Track track = ALL.get(player);
        return track == null || player.onGround ? 0 : track.peak - track.at.y;
    }

    private static double free(Vec3d from, Vec3d way) {
        var hit = CombatRules.ray(from, from.add(way), true);
        return hit == null ? SEARCH : from.distanceTo(hit.facePos);
    }

    /** The move of the last tick, what the held keys add per tick, gravity and the horizontal drag. */
    record Motion(Vec3d speed, Vec3d keys, double gravity, double drag) {
        /** From the moves of the last two packets, two ticks each, after {@code flown} packets of free flight; {@code run} until those tell the keys. */
        static Motion air(Vec3d before, Vec3d last, int flown, Vec3d run) {
            Vec3d keys = run; // the ground still slowed the first move
            if (flown >= 2) {
                keys = CombatRules.scale(flat(last.subtract(CombatRules.scale(before, AIR_DRAG * AIR_DRAG))), 1 / (2 * (1 + AIR_DRAG)));
                if (keys.length() > KEYS) keys = CombatRules.scale(keys.normalize(), KEYS);
            }
            Vec3d first = CombatRules.scale(last.subtract(keys), 1 / (1 + AIR_DRAG));
            double firstY = (last.y + FALL_DRAG * GRAVITY) / (1 + FALL_DRAG);
            return new Motion(new Vec3d(last.x - first.x, last.y - firstY, last.z - first.z), keys, GRAVITY, AIR_DRAG);
        }

        Vec3d after(int ticks) {
            Vec3d way = ZERO, move = speed;
            for (int i = 0; i < ticks; i++) {
                move = new Vec3d(move.x * drag + keys.x, (move.y - gravity) * FALL_DRAG, move.z * drag + keys.z);
                way = way.add(move);
            }
            return way;
        }
    }
}
