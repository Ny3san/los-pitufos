package dev.pitufos.client.modules.combat;

import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.mixin.ClientLevelAccessor;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Puts a block between the player and a TNT minecart before it explodes: what {@link SafeAnchor} does for anchors. It
 * never detonates. {@link InstaCart} and {@link XbowCart} ask {@link #covers} where the block goes and place it themselves,
 * after the cart: behind the block the rail can no longer be clicked.
 */
public final class SafeCart extends Combo {
    private static final String ANY = "Any Block", NORMAL = "Normal";
    /** Twice the power of 4 + 1.5 * the speed of a crossbow arrow, the most a shot cart can have. */
    private static final double BLAST = 17.5;
    /** Farthest cart looked at, and how far from it the block may stand. */
    private static final int SCAN = 6, RING = 3;
    /** Wait after a block, so one the server refuses is not tried every tick. */
    private static final int PAUSE = 10;
    /** An arrow passes this far from the block. */
    private static final double MARGIN = 0.03;
    /** The answer of {@link #covers} for a cart that needs no block. */
    private static final List<BlockPos> NO_NEED = Collections.singletonList(null);

    private static SafeCart instance;
    /** Block action that placed the last cover, and the last one the server answered. */
    private static int placeSequence, answeredSequence;

    { addBindMode(); }

    private final BoolSetting onlyOnGround = add(new BoolSetting("Only On Ground", true)
        .desc("Only places blocks while you are on the ground. Auto Cart and Xbow Cart place no cart in the air then."));
    private final BoolSetting onlyOwn = add(new BoolSetting("Only Own", true).desc("Covers only carts you placed."));
    private final NumberSetting minDamage = add(new NumberSetting("Min Damage", 4.8, 0, 30, 0.1).suffix(" HP")
        .desc("Covers only carts that would deal at least this damage."));
    private final NumberSetting maxDamage = add(new NumberSetting("Max Damage", 5, 0, 30, 0.1).suffix(" HP")
        .desc("Accepts at most this much damage behind the block. Auto Cart and Xbow Cart place no cart above it."));

    { addDelay(20, 37, "Random wait before the block. Auto Cart and Xbow Cart use their own."); }

    private final ModeSetting how = add(new ModeSetting("Swap", NORMAL, SlotSwap.NONE, NORMAL, SlotSwap.SILENT)
        .desc("None uses the held item. Normal switches hotbar. Silent never shows the switch."));

    { addSwapBack(); }

    private final ModeSetting block = add(new ModeSetting("Block", ANY, ANY, "Obsidian")
        .desc("Any Block takes the first full block of your hotbar. All but obsidian break with the blast."));
    private final NumberSetting fov = add(new NumberSetting("FOV", 180, 1, 180, 1).suffix("°")
        .desc("Farthest turn from your crosshair to place the block."));

    /** Rails the player put a cart on, until that cart shows up; from then on its id counts. */
    private final LongOpenHashSet ownRails = new LongOpenHashSet();
    private final IntOpenHashSet ownCarts = new IntOpenHashSet();
    private int target, wait;

    public SafeCart() {
        super("SafeCart", "Covers you from TNT minecart explosions with a block. Auto Cart and Xbow Cart wait for it.", "Cart", false);
        instance = this;
        Layers.onRelease(Layers.Layer.WORLD, () -> {
            ownRails.clear();
            ownCarts.clear();
            answeredSequence = placeSequence = 0; // sequences start over in every world
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && player == mc.player && player.getItemInHand(hand).is(Items.TNT_MINECART)
                && level.getBlockState(hit.getBlockPos()).is(BlockTags.RAILS)) ownRails.add(hit.getBlockPos().asLong());
            return InteractionResult.PASS;
        });
    }

    public static void blocksAcknowledged(int sequence) { answeredSequence = sequence; }

    /** Why {@link #covers} gave no place; null while this module is off. */
    static String refusal(LocalPlayer p) {
        if (!instance.isEnabled()) return null;
        return instance.slot(p) == AnchorMacro.NO_SLOT ? "Auto Safe Cart has no block in your hotbar"
            : instance.onlyOnGround.on() && !p.onGround() ? "Auto Safe Cart waits until you are on the ground"
            : "Auto Safe Cart finds no cover here: step back, raise its Max Damage or, with the bow, draw less";
    }

    /** Places for a block that leaves little enough damage from a cart on the rail at {@code rail}, the best first. Holds just null when none is needed. */
    static List<BlockPos> covers(LocalPlayer p, BlockPos rail) {
        return instance.isEnabled() ? instance.covers(p, rail, Vec3.atBottomCenterOf(rail).add(0, 0.0625, 0)) : NO_NEED;
    }

    private List<BlockPos> covers(LocalPlayer p, BlockPos rail, Vec3 center) {
        List<Vec3> open = new ArrayList<>();
        int rays = SafeAnchor.castRays(p, center, null, open);
        double damage = damage(p, center, open.size(), rays);
        if (damage < minDamage.dbl() || damage <= maxDamage.dbl()) return NO_NEED;
        int slot = slot(p);
        if (slot == AnchorMacro.NO_SLOT || onlyOnGround.on() && !p.onGround()) return List.of();
        record Cover(BlockPos pos, int open) {}
        List<Cover> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(rail.offset(-RING, -1, -RING), rail.offset(RING, 1, RING))) {
            if (pos.equals(rail) || !mc.level.getBlockState(pos).canBeReplaced()) continue;
            int left = SafeAnchor.openRays(open, center, new AABB(pos));
            if (left == open.size() || damage(p, center, left, rays) > maxDamage.dbl() || CombatRules.angle(p, Vec3.atCenterOf(pos)) > fov.dbl()) continue;
            BlockPos at = pos.immutable();
            if (CombatRules.clearPoint(p, at, 0.51, hit -> at.equals(CombatRules.spot(p, slot, hit))) != null) found.add(new Cover(at, left));
        }
        found.sort(Comparator.comparingInt(Cover::open).thenComparingDouble(cover -> cover.pos.distSqr(rail)));
        return found.stream().map(Cover::pos).toList();
    }

    private static double damage(LocalPlayer p, Vec3 center, int open, int rays) {
        return SafeAnchor.damage(p, center, BLAST, open / (double) rays, mc.level.damageSources().explosion(null, null));
    }

    /** A block at {@code cover} is in the way of an arrow from {@code from} to {@code to}. */
    static boolean blocks(BlockPos cover, Vec3 from, Vec3 to) {
        AABB box = new AABB(cover).inflate(MARGIN);
        return box.contains(from) || box.clip(from, to).isPresent();
    }

    static boolean place(LocalPlayer p, SlotSwap swap, BlockPos cover) {
        int slot = instance.slot(p);
        if (slot == AnchorMacro.NO_SLOT || !CombatRules.place(p, swap, slot, cover, true)) return false;
        placeSequence = ((ClientLevelAccessor) mc.level).pitufos$predictions().currentSequence();
        answeredSequence = placeSequence - 1;
        return true;
    }

    /** The server has the block too. */
    static boolean stands(BlockPos cover) { return answeredSequence >= placeSequence && !mc.level.getBlockState(cover).canBeReplaced(); }

    private int slot(LocalPlayer p) {
        return CombatRules.find(p, 0, 9, stack -> block.is(ANY) ? full(stack) : stack.is(Items.OBSIDIAN));
    }

    /** A plain full block: nothing that falls, opens or explodes. */
    private static boolean full(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        var state = item.getBlock().defaultBlockState();
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !state.hasBlockEntity()
            && !(item.getBlock() instanceof FallingBlock) && !state.is(Blocks.TNT) && !state.is(Blocks.RESPAWN_ANCHOR);
    }

    /** Carts placed by hand or by others. Runs only while no other sequence does. */
    @Override
    void watch(LocalPlayer p) {
        wait--;
        MinecartTNT cart = worst(p);
        if (cart == null) {
            target = -1;
            return;
        }
        if (cart.getId() != target) {
            target = cart.getId();
            wait = CombatRules.ticks(delay);
        }
        if (wait > 0 || how.is(SlotSwap.NONE) && slot(p) != p.getInventory().getSelectedSlot()) return;
        for (BlockPos cover : covers(p, cart.blockPosition(), cart.position())) {
            if (cover == null) return;
            if (!canShoot(p, cart.getBoundingBox(), cover)) continue;
            if (!place(p, swap, cover)) return; // still turning
            if (how.is(SlotSwap.SILENT)) swap.back(p);
            wait = PAUSE;
            return;
        }
    }

    @Override void step(LocalPlayer p) {}

    private MinecartTNT worst(LocalPlayer p) {
        MinecartTNT worst = null;
        double most = minDamage.dbl();
        for (MinecartTNT cart : mc.level.getEntitiesOfClass(MinecartTNT.class, p.getBoundingBox().inflate(SCAN))) {
            if (ownRails.remove(cart.blockPosition().asLong())) ownCarts.add(cart.getId());
            if (onlyOwn.on() && !ownCarts.contains(cart.getId()) || SafeAnchor.isBelow(p, cart.blockPosition())) continue;
            List<Vec3> open = new ArrayList<>();
            int rays = SafeAnchor.castRays(p, cart.position(), null, open);
            double damage = damage(p, cart.position(), open.size(), rays);
            if (damage < most) continue;
            most = damage;
            worst = cart;
        }
        return worst;
    }

    /** Past a block at {@code cover} the player still sees some of the cart. */
    private static boolean canShoot(LocalPlayer p, AABB cart, BlockPos cover) {
        Vec3 from = p.getEyePosition().subtract(0, 0.1, 0);
        for (double x : new double[] {0.5, 0.1, 0.9}) for (double z : new double[] {0.5, 0.1, 0.9}) {
            Vec3 to = new Vec3(cart.minX + x * cart.getXsize(), cart.maxY - 0.05, cart.minZ + z * cart.getZsize());
            if (!blocks(cover, from, to)) return true;
        }
        return false;
    }
}
