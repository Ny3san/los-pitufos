package dev.pitufos.client.modules.combat;

import com.google.gson.JsonPrimitive;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CombatCheck {
    public static void run() {
        check(CombatRules.ticks(new RangeSetting("", 0, 0, 0, 500)) == 0, "0 ms must not wait");
        check(CombatRules.ticks(new RangeSetting("", 101, 101, 0, 500)) == 3, "Milliseconds must round up to ticks");
        RangeSetting range = new RangeSetting("", 3, 6, 0, 500);
        int[] rolls = new int[10];
        for (int i = 0; i < 10_000; i++) rolls[range.roll()]++; // outside 0 to 9 it throws
        check(rolls[3] > 0 && rolls[6] > 0 && rolls[3] + rolls[4] + rolls[5] + rolls[6] == 10_000 && rolls[4] > rolls[3] && rolls[5] > rolls[6], "Rolls stay in the range and favor its middle");
        // Armor that absorbs 64%: Breach IV takes 60 points off, and never adds damage beyond the hit itself.
        check(Math.abs(CombatRules.breached(20, 7.2, 4) - 19.2) < 1e-6 && CombatRules.breached(20, 12, 4) == 20 && Math.abs(CombatRules.breached(20, 7.2, 0) - 7.2) < 1e-6, "Breach");
        AABB player = new AABB(0.2, 64, 0.2, 0.8, 65.8, 0.8);
        check(CombatRules.inPath(player, Vec3.ZERO, new BlockPos(0, 64, 0)), "Block inside the player");
        check(!CombatRules.inPath(player, Vec3.ZERO, new BlockPos(1, 64, 0)), "Block next to a still player");
        check(CombatRules.inPath(player, new Vec3(0.2, 0, 0), new BlockPos(1, 64, 0)), "Block in front of a walking player");
        check(!CombatRules.inPath(player, new Vec3(-0.2, 0, 0), new BlockPos(1, 64, 0)), "Block behind a walking player");

        for (double time = 0; time < 60; time += 0.05) {
            AABB part = AimAssist.drifted(player, time, 1);
            check(player.minmax(part).equals(player) && part.getXsize() > 0.1, "Aim Drift stays on the body");
        }
        // Head yaw 0 looks south (+z).
        check(AutoShieldBreaker.faces(0, new Vec3(1, 0, 2)) && !AutoShieldBreaker.faces(0, new Vec3(1, 0, -2)), "Shield covers the front half");

        check(SafeAnchor.blastDamage(0, 1, 10) == 71 && SafeAnchor.blastDamage(5, 0, 10) == 1 && SafeAnchor.blastDamage(11, 1, 10) == 0,
            "Anchor damage must match vanilla");
        // Anchor at 0 64 0, player three blocks east: a block at 1 64 0 hides feet and head, one behind the anchor hides nothing.
        List<Vec3> body = List.of(new Vec3(3.2, 64, 0.5), new Vec3(3.2, 65.8, 0.5));
        Vec3 anchor = Vec3.atCenterOf(new BlockPos(0, 64, 0));
        check(SafeAnchor.openRays(body, anchor, new AABB(new BlockPos(1, 64, 0))) == 0, "Cover between player and anchor");
        check(SafeAnchor.openRays(body, anchor, new AABB(new BlockPos(-1, 64, 0))) == 2, "Cover behind the anchor");
        ballistics();
        aimPoint();
        keyTaps();
        check(CombatRules.ticks(new NumberSetting("", 150, 0, 500, 50)) == 3, "Timeouts are in milliseconds too");
        RangeSetting old = CombatRules.ms("", 0, 1000);
        old.load(new JsonPrimitive(5));
        check(old.get().equals(new RangeSetting.Range(250, 250)), "Saved ticks must become milliseconds");
        // A player launched off the ground who holds a movement key: two packets of two ticks each give the whole flight.
        Vec3 move = new Vec3(0.3, 0.9, -0.2), key = new Vec3(0, 0, 0.02), feet = Vec3.ZERO;
        Vec3[] flight = new Vec3[14];
        for (int i = 0; i < flight.length; i++) {
            flight[i] = feet;
            feet = feet.add(move);
            move = new Vec3(move.x * 0.91 + key.x, (move.y - 0.08) * 0.98, move.z * 0.91 + key.z);
        }
        Track.Motion seen = Track.Motion.air(flight[2], flight[4].subtract(flight[2]), 2, Vec3.ZERO);
        check(flight[4].add(seen.after(9)).distanceTo(flight[13]) < 0.001, "Flight not predicted: " + flight[4].add(seen.after(9)) + " for " + flight[13]);
        check("perfect".equals(JumpReset.verdict(0)) && "early (-50 ms)".equals(JumpReset.verdict(-1)) && "late (+150 ms)".equals(JumpReset.verdict(3))
            && JumpReset.verdict(4) == null && JumpReset.verdict(-2) == null, "Jump Reset compares -1 to +3 ticks");

        check(CombatRules.smashBonus(1.5) == 0 && CombatRules.smashBonus(3) == 12 && CombatRules.smashBonus(8) == 22 && CombatRules.smashBonus(20) == 34, "Mace damage per block of fall");
        // From 2 blocks up at 0.84 per tick the charge lands in the second tick, with the feet still above the floor.
        double burst = AntiFallDamage.burstHeight(2, 1.62, -0.84, -0.78);
        check(burst > 0.2 && burst < 0.3 && AntiFallDamage.burstHeight(0.5, 1.62, -0.84, -0.78) <= 0, "Burst before the landing");

        check(Triggerbot.slowdown(1000) == 1 && Triggerbot.slowdown(1080) == 1 && Triggerbot.slowdown(2000) == 2 && Triggerbot.slowdown(60_000) == 4, "TPS Sync");
        AABB standing = new AABB(0.2, 64, 0.2, 0.8, 65.8, 0.8);
        check(AutoCobweb.catches(new BlockPos(0, 64, 0), standing) && !AutoCobweb.catches(new BlockPos(1, 64, 0), standing), "Web at the feet, not beside them");
        check(!AutoCobweb.catches(new BlockPos(0, 65, 0), standing), "Web at the head is not under the player");
        check(AutoCobweb.catches(new BlockPos(0, 63, 0), standing) && !AutoCobweb.catches(new BlockPos(0, 62, 0), standing), "Web one block below a falling player");
    }

    private static void ballistics() {
        Vec3 eye = new Vec3(0.5, 65.52, 0.5);
        // Ground everywhere below y 64: the path ends there.
        List<Vec3> flat = Ballistics.arrowPath(eye, new Vec3(0, -0.4, 1), (a, b) -> b.y < 64 ? a.lerp(b, (a.y - 64) / (a.y - b.y)) : null);
        check(Math.abs(flat.getLast().y - 64) < 1e-6 && Math.abs(flat.get(2).y - (65.52 - 0.4 - 0.446)) < 1e-6, "Arrow: move, drag, then gravity");
        BlockPos spot = Ballistics.cartSpot(flat, 3, pos -> pos.getY() == 64);
        check(new BlockPos(0, 64, 3).equals(spot), "Flat ground: cart in front of the arrow, not " + spot);
        check(Ballistics.cartSpot(flat, 3, pos -> false) == null, "No fitting spot");
        List<Vec3> fast = Ballistics.arrowPath(eye, new Vec3(0, 0, 3), (a, b) -> null);
        check(Ballistics.cartSpot(fast, 3, pos -> pos.getZ() < 6) == null, "A full draw leaves the reach before the cart exists");
        // Downhill: ground at 61 in front of a ledge. Uphill: ground at 65 from z 3 on.
        List<Vec3> down = Ballistics.arrowPath(eye, new Vec3(0, -0.9, 0.7), (a, b) -> b.y < 61 ? a.lerp(b, (a.y - 61) / (a.y - b.y)) : null);
        check(Ballistics.cartSpot(down, 3, pos -> pos.getY() == 61) != null, "Downhill");
        List<Vec3> up = Ballistics.arrowPath(eye, new Vec3(0, 0.05, 1), (a, b) -> null);
        BlockPos high = Ballistics.cartSpot(up, 3, pos -> pos.getY() == 65 && pos.getZ() >= 3);
        check(high != null, "Uphill");

        // Safe Cart: a block has to hide the player from the cart and still let the arrow by.
        for (double away : new double[] {3, 3.5, 4, 4.4}) check(crossbowCover(away), "Safe Cart, crossbow from " + away);
        for (int draw : new int[] {5, 6, 8}) check(bowCover(draw), "Safe Cart, bow drawn " + draw + " ticks");
        check(!bowCover(10), "Safe Cart: an arrow drawn longer is out of reach before the block stands");

        Vec3 enemy = new Vec3(3, 70, 20);
        Vec3 aim = Ballistics.pearlAim(eye, Vec3.ZERO, tick -> enemy);
        AABB box = new AABB(enemy, enemy).inflate(0.3);
        check(aim != null && Ballistics.pearlHit(eye, aim, Vec3.ZERO, tick -> box, (a, b) -> false) > 0, "Pearl: the solved aim must hit");
        check(Ballistics.pearlHit(eye, aim, Vec3.ZERO, tick -> box, (a, b) -> b.z > 10) == -1, "Pearl: a wall stops it");
        check(Ballistics.pearlAim(eye, Vec3.ZERO, tick -> new Vec3(0, 64, 500)) == null, "Pearl: out of range");
    }

    private static void aimPoint() {
        AABB body = new AABB(0.2, 64, 2.2, 0.8, 65.8, 2.8);
        check(SilentAura.point(new Vec3(0, 65, 0), body).distanceTo(new Vec3(0.5, 65, 2.5)) < 1e-6, "Aim at eye height on the body");
        check(SilentAura.point(new Vec3(0, 80, 0), body).y < 65.8 && SilentAura.point(new Vec3(0, 50, 0), body).y > 64, "Aim stays on the body");
        // The path that is drawn and the solved pearl must agree: it passes the point the pearl was aimed at.
        Vec3 eye = new Vec3(0.5, 65.52, 0.5), enemy = new Vec3(3, 70, 20);
        List<Vec3> pearl = Ballistics.path(eye, Ballistics.pearlAim(eye, Vec3.ZERO, tick -> enemy).scale(1.5), 0.03, 0.99, false, 80, (a, b) -> null);
        check(pearl.stream().anyMatch(at -> at.distanceTo(enemy) < 0.6), "Drawn pearl path misses the solved target");
    }

    private static void keyTaps() {
        Input running = new Input(true, false, true, false, false, false, true);
        check(KeyTaps.apply(running) == running, "No request: same keys");
        KeyTaps.letGo = 1;
        KeyTaps.back = 2;
        Input first = KeyTaps.apply(running), second = KeyTaps.apply(running);
        check(!first.forward() && first.backward() && first.left() && !first.sprint() && second.backward() && !second.forward(), "Back for two ticks");
        check(KeyTaps.apply(running) == running, "Keys come back by themselves");
        KeyTaps.jump = 1;
        check(KeyTaps.apply(running).jump() && KeyTaps.apply(running) == running, "One jump input");
    }

    /** Blocks around a cart on the floor at {@code cart} that leave at most 3 of 45 rays to a player with the feet at {@code feet}. */
    private static List<BlockPos> safeCovers(Vec3 feet, BlockPos cart) {
        List<Vec3> rays = new java.util.ArrayList<>();
        for (double x : new double[] {-0.27, 0, 0.27}) for (int y = 0; y < 5; y++) for (double z : new double[] {-0.27, 0, 0.27})
            rays.add(feet.add(x, y * 1.8 / 4.6, z));
        Vec3 center = Vec3.atBottomCenterOf(cart).add(0, 0.0625, 0);
        AABB body = new AABB(feet.x - 0.35, feet.y, feet.z - 0.35, feet.x + 0.35, feet.y + 1.8, feet.z + 0.35);
        return BlockPos.betweenClosedStream(cart.offset(-3, 0, -3), cart.offset(3, 1, 3)).map(BlockPos::immutable)
            .filter(at -> !at.equals(cart) && !new AABB(at).intersects(body) && SafeAnchor.openRays(rays, center, new AABB(at)) <= 3).toList();
    }

    private static boolean crossbowCover(double away) {
        BlockPos cart = new BlockPos(0, 64, 0), fire = new BlockPos(0, 64, 1);
        Vec3 feet = new Vec3(0.5, 64, 0.5 + away), from = feet.add(0, 1.52, 0);
        for (BlockPos cover : safeCovers(feet, cart)) for (double up : new double[] {0.35, 0.15, 0.55, 0.65}) for (double z : new double[] {0, -0.3, 0.3}) {
            Vec3 end = Ballistics.cartBox(cart).clip(from, new Vec3(0.5, 64.0625 + up, 0.5 + z)).orElse(null);
            if (!cover.equals(fire) && end != null && new AABB(fire).deflate(0.1).clip(from, end).isPresent() && !SafeCart.blocks(cover, from, end)) return true;
        }
        return false;
    }

    /** Some angle, as Turn Shot may pick, takes the arrow over the block into a cart in reach that it meets on its fourth move or later. */
    private static boolean bowCover(int draw) {
        double pull = draw / 20.0, speed = (pull * pull + pull * 2) / 3 * 3;
        Vec3 feet = new Vec3(0.5, 64, 0.5), from = feet.add(0, 1.52, 0);
        for (int pitch = -60; pitch <= 80; pitch += 3) {
            List<Vec3> path = Ballistics.arrowPath(from, Vec3.directionFromRotation(pitch, 0).scale(speed), (a, b) -> b.y < 64 ? a.lerp(b, (a.y - 64) / (a.y - b.y)) : null);
            BlockPos cart = Ballistics.cartSpot(path, 4, at -> at.getY() == 64 && Vec3.atBottomCenterOf(at).distanceTo(feet.add(0, 1.62, 0)) <= 4.5);
            if (cart != null && safeCovers(feet, cart).stream().anyMatch(cover -> {
                for (int i = 1; i < path.size(); i++) if (SafeCart.blocks(cover, path.get(i - 1), path.get(i))) return false;
                return true;
            })) return true;
        }
        return false;
    }

    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
