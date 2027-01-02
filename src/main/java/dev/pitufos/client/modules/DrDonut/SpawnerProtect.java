package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.*;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Waits for someone to dig close to your spawners, then puts them into an ender chest and leaves. */
public final class SpawnerProtect extends Macro {
    private static final int REACH = 16, CHEST_REACH = 4, SPAWN = 100;
    private static final double OWN = 6, KNOWN = 8;
    private static final float TURN = 30;
    private static SpawnerProtect self;

    private final HeaderSetting hTrigger = add(new HeaderSetting("Trigger"));
    private final NumberSetting range = add(new NumberSetting("Trigger Range", 64, 16, 128, 4).suffix("m").desc("Counts blocks that others break this close, at any height."));
    private final NumberSetting breaks = add(new NumberSetting("Broken Blocks", 5, 1, 50, 1).whole().desc("Starts after this many."));
    private final NumberSetting window = add(new NumberSetting("Within", 60, 5, 300, 5).whole().suffix("s"));
    private final TextSetting ignored = add(new TextSetting("Ignored Names", 500).desc("Blocks broken next to these players and to friends do not count"));
    private final HeaderSetting hAction = add(new HeaderSetting("Actions"));
    private final BoolSetting buy = add(new BoolSetting("Buy Ender Chest", true).desc("Buys one in /shop when none is near and you have none."));
    private final BoolSetting leave = add(new BoolSetting("Disconnect", true).desc("Leaves the server at the end."));
    private final TextSetting webhook = add(Donut.webhookSetting());

    private final Deque<Long> broken = new ArrayDeque<>();
    private volatile boolean mining;

    public SpawnerProtect() {
        super("SpawnerProtect", "When someone digs near your base it mines your spawners, stores them in an ender chest and leaves. Hold a silk touch pickaxe ready.");
        self = this;
    }

    public static boolean mining() { return self != null && self.mining; }

    @Override public void onEnable() { broken.clear(); super.onEnable(); }

    @Override public void onDisable() {
        super.onDisable();
        stop();
        if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
    }

    private void stop() {
        mining = false;
        mc.options.keyUp.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    @Override public boolean onPacket(Packet<?> packet) {
        if (mc.level != null && mc.player != null) {
            if (packet instanceof ClientboundBlockUpdatePacket one) changed(one.getPos(), one.getBlockState());
            else if (packet instanceof ClientboundSectionBlocksUpdatePacket many) many.runUpdates(this::changed);
        }
        return super.onPacket(packet);
    }

    private void changed(BlockPos pos, BlockState now) {
        BlockState before = mc.level.getBlockState(pos);
        if (!now.isAir() || before.isAir() || before.getBlock() instanceof ShulkerBoxBlock) return;
        Vec3 at = Vec3.atCenterOf(pos);
        double dx = at.x - mc.player.getX(), dz = at.z - mc.player.getZ();
        if (mc.player.getEyePosition().distanceTo(at) < OWN || dx * dx + dz * dz > range.dbl() * range.dbl()
            || Math.abs(mc.player.getX()) < SPAWN && Math.abs(mc.player.getZ()) < SPAWN) return;
        Set<String> skip = Donut.names(ignored);
        for (Player other : mc.level.players()) {
            if (other != mc.player && other.getEyePosition().distanceTo(at) < KNOWN
                && (!Donut.stranger(other) || skip.contains(other.getGameProfile().name().toLowerCase(Locale.ROOT)))) return;
        }
        broken.add(System.currentTimeMillis());
    }

    private boolean triggered() {
        long from = System.currentTimeMillis() - window.intValue() * 1000L;
        while (!broken.isEmpty() && broken.peek() < from) broken.poll();
        return broken.size() >= breaks.intValue();
    }

    @Override void run() {
        while (!triggered()) ticks(1);
        tell("§cSomeone digs near you! §fStoring the spawners.");
        Donut.webhook(webhook, "Spawner Protect: someone digs near the base, storing the spawners.");
        close();
        String problem = null;
        try {
            collect();
            while (spawners() > 0 && store()) if (nearest(Blocks.SPAWNER, REACH) != null) collect(); else break;
        } catch (Problem e) {
            problem = e.getMessage();
        }
        stop();
        int left = spawners();
        String text = problem != null ? problem : left > 0 ? left + " spawners are still in your inventory." : "All spawners are stored.";
        Donut.webhook(webhook, "Spawner Protect: " + text);
        tell(text);
        if (leave.on()) game(() -> Donut.leave("Spawner Protect: " + text));
    }

    private static int count(net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).is(item)) n += mc.player.getInventory().getItem(i).getCount();
        return n;
    }

    private static int spawners() { return count(Items.SPAWNER); }

    private void collect() {
        pickaxe();
        for (int idle = 0; idle < 40 && (freeSlots() > 0 || spawners() == 0); ) {
            mc.options.keyShift.setDown(true); // DonutSMP then breaks the whole stack
            ItemEntity drop = drop();
            BlockPos block = drop != null ? null : nearest(Blocks.SPAWNER, REACH);
            if (drop != null) walk(drop.position(), () -> !drop.isAlive(), 5000);
            else if (block != null) {
                Vec3 center = Vec3.atCenterOf(block);
                if (!walk(center, () -> aimed(block) != null, 10_000)) throw new Problem("Could not get to a spawner.");
                mine(block, center);
            } else {
                idle++;
                ticks(1);
                continue;
            }
            idle = 0;
        }
        mc.options.keyShift.setDown(false);
    }

    private void mine(BlockPos block, Vec3 center) {
        mining = true;
        for (int left = 600; left > 0 && mc.level.getBlockState(block).is(Blocks.SPAWNER); left--) {
            turn(center);
            BlockHitResult hit = aimed(block);
            if (hit != null) game(() -> {
                if (mc.gameMode.continueDestroyBlock(block, hit.getDirection())) mc.player.swing(InteractionHand.MAIN_HAND);
            });
            ticks(1);
        }
        mining = false;
        game(() -> mc.gameMode.stopDestroyBlock());
    }

    /** What the crosshair hits with the rotation the server knows, if that is {@code block}. */
    private static BlockHitResult aimed(BlockPos block) {
        return mc.player.pick(mc.player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit && hit.getBlockPos().equals(block) ? hit : null;
    }

    /** Degrees of the last step of {@link #turn}. */
    private static float spun;

    /** Turns the camera a step. True once it points there. */
    private static boolean turn(Vec3 to) {
        Vec3 way = to.subtract(mc.player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        float dYaw = Mth.wrapDegrees(yaw - mc.player.getYRot()), dPitch = pitch - mc.player.getXRot();
        float left = (float) Math.hypot(dYaw, dPitch);
        spun = Rotations.step(left, spun);
        float part = left == 0 ? 1 : spun / left;
        mc.player.setYRot(mc.player.getYRot() + dYaw * part);
        mc.player.setXRot(Math.clamp(mc.player.getXRot() + dPitch * part, -90, 90));
        return Math.abs(dYaw) < 1 && Math.abs(dPitch) < 1;
    }

    private boolean walk(Vec3 to, BooleanSupplier there, long ms) {
        boolean done = until(() -> {
            if (there.getAsBoolean()) return true;
            // walks only while it looks there, so it does not run in circles
            mc.options.keyUp.setDown(turn(to) || Math.abs(Mth.wrapDegrees(angle(to) - mc.player.getYRot())) < TURN);
            return false;
        }, ms);
        mc.options.keyUp.setDown(false);
        return done;
    }

    private static float angle(Vec3 to) { return (float) Math.toDegrees(Math.atan2(-(to.x - mc.player.getX()), to.z - mc.player.getZ())); }

    private static ItemEntity drop() {
        ItemEntity best = null;
        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(REACH), item -> item.getItem().is(Items.SPAWNER)))
            if (best == null || item.distanceToSqr(mc.player) < best.distanceToSqr(mc.player)) best = item;
        return best;
    }

    private static BlockPos nearest(Block block, int reach) {
        return BlockPos.findClosestMatch(mc.player.blockPosition(), reach, reach, pos -> mc.level.getBlockState(pos).is(block)).orElse(null);
    }

    private void pickaxe() {
        int best = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!id(stack).endsWith("_pickaxe")) continue;
            boolean silk = false;
            for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet())
                silk |= entry.getKey().unwrapKey().map(key -> key.identifier().getPath().equals("silk_touch")).orElse(false);
            if (silk || best < 0) best = i;
            if (silk) break;
        }
        if (best < 0) throw new Problem("No pickaxe in the hotbar.");
        hold(best);
    }

    private void hold(int slot) {
        game(() -> mc.player.getInventory().setSelectedSlot(slot));
        ticks(1);
    }

    /** True when at least one spawner went into the ender chest. */
    private boolean store() {
        BlockPos chest = nearest(Blocks.ENDER_CHEST, CHEST_REACH);
        if (chest == null) chest = place();
        BlockPos at = chest;
        if (!walk(Vec3.atCenterOf(at), () -> aimed(at) != null, 5000)) throw new Problem("Could not get to the ender chest.");
        for (int i = 0; i < 5 && !menuOpen(); i++) {
            BlockHitResult hit = aimed(at);
            if (hit != null) game(() -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit));
            until(Macro::menuOpen, 1000);
        }
        if (!menuOpen()) throw new Problem("The ender chest does not open.");
        sleep(500);
        int before = spawners(), size = size();
        for (int i = size; i < size + 36 && menuOpen(); i++)
            if (mc.player.containerMenu.getSlot(i).getItem().is(Items.SPAWNER)) click(i, 0, ContainerInput.QUICK_MOVE);
        sleep(250);
        close();
        return spawners() < before;
    }

    private BlockPos place() {
        if (count(Items.ENDER_CHEST) == 0) buy();
        int slot = -1;
        for (int i = 0; i < 36 && slot < 0; i++) if (mc.player.getInventory().getItem(i).is(Items.ENDER_CHEST)) slot = i;
        if (slot >= 9) {
            if (!until(Macro::still, 5000)) throw new Problem("Could not take the ender chest into the hotbar.");
            click(slot, 8, ContainerInput.SWAP);
            game(() -> mc.player.closeContainer());
            ticks(2);
            slot = 8;
        }
        hold(slot);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos spot = mc.player.blockPosition().relative(side), ground = spot.below();
            if (!mc.level.getBlockState(spot).canBeReplaced() || !mc.level.getBlockState(ground).isFaceSturdy(mc.level, ground, Direction.UP)
                || new AABB(spot).intersects(mc.player.getBoundingBox())) continue;
            Vec3 top = Vec3.atBottomCenterOf(spot);
            until(() -> turn(top), 1000);
            ticks(1); // the server must know the rotation first
            BlockHitResult hit = aimed(ground);
            if (hit == null || hit.getDirection() != Direction.UP) continue;
            game(() -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit));
            if (until(() -> mc.level.getBlockState(spot).is(Blocks.ENDER_CHEST), 1000)) {
                sleep(250);
                return spot;
            }
        }
        throw new Problem("No place for the ender chest.");
    }

    private void buy() {
        if (!buy.on()) throw new Problem("There is no ender chest.");
        close();
        command("shop");
        shop("shop", 11);
        shop("end", 9);
        shop("ender chest", 25);
        if (!until(() -> count(Items.ENDER_CHEST) > 0, 5000)) throw new Problem("Could not buy an ender chest.");
        close();
    }

    private void shop(String title, int slot) {
        if (!until(() -> menuOpen() && title().contains(title) && !item(slot).isEmpty(), OPEN)) throw new Problem("/shop looks different than expected.");
        sleep(250);
        click(slot);
    }
}
