package dev.pitufos.client.modules.combat;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Bow shot with Flame: the rail one tick after the arrow leaves, the TNT minecart the tick after, in the arrow's way.
 * With {@link SafeCart} a block follows the cart, so the arrow has to come one tick later and pass over that block.
 * Only a burning arrow detonates the cart. Bow only; the crossbow variant is another technique.
 */
public final class InstaCart extends Combo {
    /** The cart exists from the arrow's third move on. */
    private static final int CART_MOVE = 3;
    /** No arrow is followed farther than this: past it, nothing is in reach. */
    private static final double FAR = 8;
    /** How far the cart can hurt: twice the power of 4 + 1.5 * the speed of a full shot. */
    private static final double BLAST_RANGE = 17;
    /** Turns to try for a shot that passes no spot, pitch and yaw in degrees, the smallest first. */
    private static final List<int[]> TURNS = new ArrayList<>();
    static {
        for (int pitch = -45; pitch <= 60; pitch += 3) for (int yaw = -20; yaw <= 20; yaw += 10) TURNS.add(new int[] {pitch, yaw});
        TURNS.sort(Comparator.comparingInt(turn -> turn[0] * turn[0] + turn[1] * turn[1]));
    }

    private static boolean turning;

    { addBindMode(); }

    private final NumberSetting minCharge = add(new NumberSetting("Min Charge", 50, 50, 1000, 50).whole().suffix(" ms")
        .desc("Shots drawn shorter than this place no cart. Minecraft itself needs 150 ms for an arrow."));

    { addSwapBack("Switch Back To Bow", "Bow Back Delay", 0, 0); }

    private final NumberSetting fov = add(new NumberSetting("Silent Aim FOV", 180, 5, 180, 5).suffix("°")
        .desc("Farthest turn to the side for the rail and the cart, away from your camera."));

    { addExtras(); }

    private final BoolSetting turn = add(new BoolSetting("Turn Shot", true));

    private BlockPos spot;
    /** The block of Safe Cart; null when the cart needs none. */
    private BlockPos cover;
    private boolean railed, carted, shot;

    public InstaCart() {
        super("InstaCart", "Shoot a Flame bow: puts a rail and a TNT minecart in front of the arrow. Turns by itself for the clicks. Draw the bow only a little.", "Cart", false);
        turn.desc("When the arrow would pass no spot, as above or below a player, turns the shot to the closest one that works.");
    }

    /** Mixin hook: the bow stays drawn for this tick. */
    public static boolean turning() { return turning; }

    @Override
    public void onPreTick() {
        turning = false;
        super.onPreTick();
    }

    @Override boolean ready(LocalPlayer p) { return AnchorMacro.playing(p); } // also while the bow is drawn

    @Override
    void watch(LocalPlayer p) {
        // Vanilla lets the bow go later in this tick.
        if (!p.isUsingItem() || !p.getUseItem().is(Items.BOW) || mc.options.keyUse.isDown()) return;
        float power = BowItem.getPowerForTime(p.getTicksUsingItem());
        if (power < 0.1f || p.getTicksUsingItem() < CombatRules.ticks(minCharge)) return;
        if (CombatRules.enchantment(p.getUseItem(), Enchantments.FLAME) == 0) fail("the bow needs Flame");
        else if (AnchorMacro.findInHotbar(p, Items.TNT_MINECART) == AnchorMacro.NO_SLOT) fail("no TNT minecart in your hotbar");
        else if (findRail(p) == AnchorMacro.NO_SLOT) fail("no rail in your hotbar");
        else {
            Vec3 carried = p.position().subtract(p.xo, p.yo, p.zo);
            Map<BlockPos, Boolean> known = new HashMap<>();
            Map<BlockPos, List<BlockPos>> covers = new HashMap<>();
            Vec3 eye = p.getEyePosition();
            plan(p, eye, p.getLookAngle(), power, carried, known, covers);
            if (spot == null && turn.on()) {
                power = BowItem.getPowerForTime(p.getTicksUsingItem() + 1);
                for (int[] by : TURNS) {
                    if (Math.abs(p.getXRot() + by[0]) > 90) continue;
                    Vec3 look = Vec3.directionFromRotation(p.getXRot() + by[0], p.getYRot() + by[1]);
                    if (!plan(p, eye.add(carried), look, power, carried, known, covers)) continue;
                    turning = true;
                    Rotations.snap(p, eye.add(look.scale(FAR))); // every tick longer on the string changes the flight
                    break;
                }
            }
            railed = carted = false;
            PitufosClient.LOGGER.debug("InstaCart: power {}, spot {}, turned {}", power, spot, turning);
            if (spot == null && known.containsValue(true) && SafeCart.refusal(p) != null) fail(SafeCart.refusal(p));
            else if (spot == null) fail(turn.on() ? "no floor for the cart in reach, or draw less" : "the arrow passes no spot in reach, draw less or aim lower");
            else if (CombatRules.yawOff(p, Vec3.atBottomCenterOf(spot)) > fov.dbl()) fail("the cart is outside Silent Aim FOV");
            else if (Friends.inBlastRange(mc.level, Vec3.atBottomCenterOf(spot), BLAST_RANGE)) fail("a friend is too close");
            else begin(turning ? 3 : 2);
            shot = !turning;
        }
    }

    /** Finds {@link #spot} and {@link #cover} for an arrow shot from {@code eye} along {@code look}; false when it passes no spot that works. */
    private boolean plan(LocalPlayer p, Vec3 eye, Vec3 look, float power, Vec3 carried, Map<BlockPos, Boolean> known, Map<BlockPos, List<BlockPos>> covers) {
        Vec3 velocity = look.scale(power * 3).add(carried.x, p.onGround() ? 0 : carried.y, carried.z);
        List<Vec3> path = Ballistics.arrowPath(eye.subtract(0, 0.1, 0), velocity, (from, to) -> {
            if (from.distanceTo(eye) > FAR) return from;
            var hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
        });
        for (int move = CART_MOVE; move <= CART_MOVE + 1; move++) {
            spot = Ballistics.cartSpot(path, move, pos -> known.computeIfAbsent(pos, at -> fits(p, at)));
            if (spot == null) return false;
            for (BlockPos at : covers.computeIfAbsent(spot, rail -> SafeCart.covers(p, rail))) {
                cover = at;
                if (at == null || move > CART_MOVE && passes(path, at)) return true;
            }
        }
        spot = null;
        return false;
    }

    private static boolean passes(List<Vec3> path, BlockPos cover) {
        for (int i = 1; i < path.size(); i++) if (SafeCart.blocks(cover, path.get(i - 1), path.get(i))) return false;
        return true;
    }

    @Override
    void step(LocalPlayer p) {
        if (!shot) { // vanilla lets the bow go later in this tick
            shot = true;
            return;
        }
        Rotations.now = true; // the arrow does not wait; rail and cart are on its path, so the turn is small
        try {
            put(p);
        } finally {
            Rotations.now = false;
        }
    }

    private void put(LocalPlayer p) {
        if (carted) {
            if (SafeCart.place(p, swap, cover)) end("cart covered"); else fail("no clear click for the block of Auto Safe Cart");
            return;
        }
        boolean rail = mc.level.getBlockState(spot).is(BlockTags.RAILS);
        if (!railed && !rail) {
            railed = true;
            int slot = findRail(p);
            if (slot == AnchorMacro.NO_SLOT || !CombatRules.place(p, swap, slot, spot, true)) fail("no clear click for the rail");
            else state("rail placed", 1);
            return;
        }
        int slot = AnchorMacro.findInHotbar(p, Items.TNT_MINECART);
        if (!rail) fail("the rail is gone");
        else if (slot == AnchorMacro.NO_SLOT || !CombatRules.click(p, swap, slot,
                CombatRules.clearPoint(p, spot, 0.49, hit -> hit.getBlockPos().equals(spot)), hit -> hit.getBlockPos().equals(spot))) fail("no clear click for the cart");
        else if (cover == null) end("cart placed");
        else {
            carted = true;
            state("cart placed", 1);
        }
    }

    static boolean fits(LocalPlayer p, BlockPos pos) {
        if (Vec3.atBottomCenterOf(pos).distanceTo(p.getEyePosition()) > p.blockInteractionRange()) return false;
        BlockState state = mc.level.getBlockState(pos);
        if (state.is(BlockTags.RAILS)) return CombatRules.clearPoint(p, pos, 0.49, hit -> hit.getBlockPos().equals(pos)) != null;
        int rail = findRail(p);
        return state.canBeReplaced() && state.getFluidState().isEmpty() && BaseRailBlock.canSupportRigidBlock(mc.level, pos.below())
            && CombatRules.clearPoint(p, pos, 0.51, hit -> pos.equals(CombatRules.spot(p, rail, hit))) != null;
    }

    static int findRail(LocalPlayer p) {
        Inventory items = p.getInventory();
        for (int i = 0; i < 9; i++) if (items.getItem(i).is(ItemTags.RAILS)) return i;
        return AnchorMacro.NO_SLOT;
    }
}
