package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Cobwebs where the player looks, or at the feet of an opponent or in the block right below them. */
public final class AutoCobweb extends Combo {
    /** How far off the crosshair the opponent may be. */
    private static final double DEGREES = 30;

    private static final String MANUAL = "Manual", AUTO = "Auto", FEET = "At Feet", SLOT = "Slot", ORIGINAL = "Original", OFF = "Off";

    private final ModeSetting mode = add(new ModeSetting("Mode", MANUAL, MANUAL, AUTO, FEET)
        .desc("Manual: the bind puts a web where you look. Auto: the bind switches it on, and it catches players by itself. At Feet: the bind puts one at the feet of the player you look at."));
    private final NumberSetting range = add(new NumberSetting("Target Range", 6, 1, 8, 0.5).suffix(" blocks")
        .desc("Farthest player to try. The block itself has to be in your reach."));

    { addDelay(30, 50, "Random time before each web."); }

    private final NumberSetting lead = add(new NumberSetting("Lead Time", 500, 0, 1500, 50).whole().suffix(" ms").desc("How far ahead of a player Auto puts the web."));
    private final BoolSetting onlyFalling = add(new BoolSetting("Only When Falling", false).desc("Auto only catches players who fall."));
    private final NumberSetting maxWebs = add(new NumberSetting("Max Webs Per Fall", 1, 1, 10, 1).whole().suffix(" webs"));
    private final BoolSetting silent = add(new BoolSetting("Silent", false).desc("Switches to the web and back within one click."));
    private final ModeSetting back = add(new ModeSetting("Switch Back", SLOT, SLOT, ORIGINAL, OFF).desc("Where you go after the web: Switch Slot or the slot from before."));
    private final NumberSetting backSlot = add(new NumberSetting("Switch Slot", 1, 1, 9, 1).whole());
    private final BoolSetting headTrap = add(new BoolSetting("Head Trap", false).desc("Puts a second web on top of the first one."));

    { addExtras(); }

    private final BoolSetting rotate = add(new BoolSetting("Rotate", true).desc("At Feet: turns to the block for the click. Off: you aim at it."));

    /** Game time from which Auto may place again. */
    private long nextAt;
    private int webs;
    /** Where the web of Head Trap goes. */
    private BlockPos trap;
    /** A web was placed: Switch Back is due in the next tick. */
    private boolean leaves;

    public AutoCobweb() {
        super("AutoCobweb", "Puts cobwebs where you look, or at the feet of other players.", "UHC", true);
        range.visibleWhen(() -> !mode.is(MANUAL));
        lead.visibleWhen(() -> mode.is(AUTO));
        onlyFalling.visibleWhen(() -> mode.is(AUTO));
        maxWebs.visibleWhen(() -> mode.is(AUTO) && onlyFalling.on());
        back.visibleWhen(() -> !silent.on());
        backSlot.visibleWhen(() -> !silent.on() && back.is(SLOT));
        headTrap.visibleWhen(() -> !mode.is(MANUAL));
        rotate.visibleWhen(() -> mode.is(FEET));
    }

    @Override boolean keyed() { return !mode.is(AUTO); }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        if (leaves && p != null && trap == null) {
            leaves = false;
            if (!back.is(ORIGINAL)) {
                boolean stolen = swap.stolen(p);
                swap.forget();
                if (back.is(SLOT) && !stolen) p.getInventory().setSelectedSlot(backSlot.intValue() - 1);
            }
        }
        super.onPreTick();
    }

    @Override
    void watch(LocalPlayer p) {
        int web = AnchorMacro.findInHotbar(p, Items.COBWEB);
        if (mode.is(AUTO)) {
            if (web != AnchorMacro.NO_SLOT) auto(p, web);
            return;
        }
        if (web == AnchorMacro.NO_SLOT) {
            fail("no cobweb in your hotbar");
            return;
        }
        if (mode.is(MANUAL)) {
            CombatRules.pick();
            BlockPos pos = CombatRules.spot(p, web, mc.hitResult);
            if (pos == null || !place(p, web, pos, false)) fail("no web fits where you look");
            return;
        }
        Player target = CombatRules.aimed(p, range.dbl(), DEGREES);
        if (target == null) {
            fail("no player in front of you");
            return;
        }
        AABB now = target.getBoundingBox();
        BlockPos pos = spot(p, web, now.move(Track.of(target).apply(CombatRules.late(p) + 1)));
        if (pos == null) pos = spot(p, web, now);
        if (pos != null && place(p, web, pos, rotate.on())) trap(pos);
        else if (!Rotations.turning) fail("no reachable spot under " + target.getName().getString());
    }

    private void auto(LocalPlayer p, int web) {
        Player target = CombatRules.aimed(p, range.dbl(), 180);
        if (target == null || target.onGround()) webs = 0;
        if (target == null || mc.level.getGameTime() < nextAt || onlyFalling.on() && (Track.fallen(target) <= 0 || webs >= maxWebs.intValue())) return;
        AABB now = target.getBoundingBox(), then = now.move(Track.of(target).apply(Math.max(CombatRules.late(p), CombatRules.ticks(lead))));
        if (webbed(now) || webbed(then)) return;
        BlockPos pos = spot(p, web, then);
        if (pos == null || !place(p, web, pos, true)) return;
        webs++;
        nextAt = mc.level.getGameTime() + Math.max(CombatRules.late(p), CombatRules.ticks(delay));
        trap(pos);
    }

    private static boolean webbed(AABB box) { return mc.level.getBlockStates(box).anyMatch(state -> state.is(Blocks.COBWEB)); }

    private boolean place(LocalPlayer p, int web, BlockPos pos, boolean aim) {
        if (!CombatRules.place(p, swap, web, pos, aim)) return false;
        if (silent.on()) swap.back(p); else leaves = true;
        return true;
    }

    private void trap(BlockPos pos) {
        if (!headTrap.on()) return;
        trap = pos.above();
        begin(2);
    }

    /** Head Trap. */
    @Override
    void step(LocalPlayer p) {
        int web = AnchorMacro.findInHotbar(p, Items.COBWEB);
        if (web != AnchorMacro.NO_SLOT) place(p, web, trap, true);
        if (!Rotations.turning) end("done");
    }

    @Override void stopped() { trap = null; }

    private BlockPos spot(LocalPlayer p, int web, AABB box) {
        if (!rotate.on() && mode.is(FEET)) {
            CombatRules.pick();
            BlockPos pos = CombatRules.spot(p, web, mc.hitResult);
            return pos != null && catches(pos, box) ? pos : null;
        }
        // The cell under the middle of the opponent first, then what else the feet touch, then the same one block lower.
        for (int down = 0; down < 2; down++) {
            BlockPos center = BlockPos.containing(box.getCenter().x, box.minY - down, box.getCenter().z);
            if (reachable(p, web, center, box)) return center;
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - down, box.minZ), BlockPos.containing(box.maxX, box.minY - down, box.maxZ)))
                if (reachable(p, web, pos, box)) return pos.immutable();
        }
        return null;
    }

    private static boolean reachable(LocalPlayer p, int web, BlockPos pos, AABB box) {
        return catches(pos, box) && CombatRules.clearPoint(p, pos, 0.51, hit -> pos.equals(CombatRules.spot(p, web, hit))) != null;
    }

    /** A cobweb at {@code web} is at the feet of a player with this hitbox, or at most a block below them. */
    static boolean catches(BlockPos web, AABB box) {
        return web.getY() <= box.minY + 0.001 && new AABB(web).intersects(box.expandTowards(0, -1, 0));
    }
}
