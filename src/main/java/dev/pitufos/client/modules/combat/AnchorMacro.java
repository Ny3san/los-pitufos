package dev.pitufos.client.modules.combat;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.mixin.MinecraftAccessor;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.*;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Hold the use button on a respawn anchor: charges it and detonates it, once per press. Only Place Bind places one. The cover block of {@link SafeAnchor} counts as its anchor. Based on Horizon Client's AnchorMacro (MIT, see NOTICE.md).
 */
public final class AnchorMacro extends Module {
    private static final int HOTBAR_SIZE = 9;
    static final int NO_SLOT = -1;
    static final int NO_ANCHOR = -1;
    private static final double BLAST_RANGE = 10;
    /** Half the side of the box around the anchor that Protect Loot checks. */
    private static final double LOOT_RANGE = 10;

    /** Anchors the player placed; {@link SafeAnchor} reads it. */
    static final LongSet OWN_ANCHORS = new LongOpenHashSet();

    /** Of these, the ones Place Bind placed. */
    private static final LongSet BOUND = new LongOpenHashSet();
    private static AnchorMacro instance;

    { addBindMode(); }

    private final BoolSetting onlyOwn = add(new BoolSetting("Only Own Anchors", false).desc("Leaves anchors alone that you did not place."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 30, 50, 1000).desc("Random time between two actions."));
    private final BoolSetting place = add(new BoolSetting("Place", true).desc("Place Bind places an anchor at your crosshair."));
    private final KeybindSetting placeBind = add(new KeybindSetting("Place Bind", -1, this, () -> placeWanted = isEnabled()));
    private final ModeSetting placeSwap = add(SlotSwap.mode("Place Swap", "Swap"));
    private final BoolSetting placeBack = add(new BoolSetting("Place Swap Back", true));
    private final BoolSetting glowstone = add(new BoolSetting("Glowstone", true).desc("Charges anchors with glowstone."));
    private final ModeSetting glowstoneSwap = add(SlotSwap.mode("Glowstone Swap", "Swap"));
    private final BoolSetting glowstoneBack = add(new BoolSetting("Glowstone Swap Back", true));
    private final BoolSetting onlyBound = add(new BoolSetting("Only On Place Bind", false).desc("Charges only anchors placed with Place Bind."));
    private final BoolSetting explode = add(new BoolSetting("Explode", true).desc("Detonates charged anchors."));
    private final ModeSetting explodeSwap = add(SlotSwap.mode("Explode Swap", "Swap"));
    private final NumberSetting explosionSlot = add(new NumberSetting("Explode Slot", 1, 1, 9, 1).whole()
        .desc("Slot for the detonating click. If it holds a block, another slot is used."));
    private final BoolSetting explodeBack = add(new BoolSetting("Explode Swap Back", true));

    { addExtras(); }

    private final BoolSetting protectLoot = add(new BoolSetting("Protect Loot", true)
        .desc("Does not detonate near dropped armor, swords or totems."));
    private final BoolSetting perfectTiming = add(new BoolSetting("Perfect Timing", false)
        .desc("Detonates when players near the anchor can take damage again."));
    private final BoolSetting antiSuicide = add(new BoolSetting("Anti Suicide", true)
        .desc("Does not detonate an anchor that would kill you, unless a totem is in your offhand."));
    private final BoolSetting pauseOnKill = add(new BoolSetting("Pause On Kill", false)
        .desc("Pauses when another loaded player dies, at any distance."));
    private final NumberSetting pauseDelay = add(new NumberSetting("Pause Delay", 2, 0.5, 10, 0.5).suffix(" s")
        .desc("How long Pause On Kill lasts."));

    private final Set<UUID> dead = new HashSet<>();
    /** This press reached an anchor: vanilla gets no clicks until the button is released. */
    private boolean engaged;
    private boolean charged, exploded;
    private boolean placeWanted;
    private int tick, nextAt, pausedFor;
    private final SlotSwap swap = new SlotSwap();
    /** The slot goes back in the tick after the click. */
    private boolean goesBack;
    /** The silent rotation around a cover block is ours. */
    private boolean aimed;

    public AnchorMacro() {
        super("AnchorMacro", "Hold right click on an anchor to charge and detonate it.", Category.COMBAT, "Crystal");
        instance = this;
        placeBind.desc("Press to place an anchor at your crosshair. While you hold it, it charges and detonates like the right click.");
        placeBind.visibleWhen(place::on);
        placeSwap.visibleWhen(place::on);
        placeBack.visibleWhen(() -> place.on() && !placeSwap.is(SlotSwap.NONE));
        glowstoneSwap.visibleWhen(glowstone::on);
        glowstoneBack.visibleWhen(() -> glowstone.on() && !glowstoneSwap.is(SlotSwap.NONE));
        onlyBound.visibleWhen(glowstone::on);
        explodeSwap.visibleWhen(explode::on);
        explosionSlot.visibleWhen(() -> explode.on() && !explodeSwap.is(SlotSwap.NONE));
        explodeBack.visibleWhen(() -> explode.on() && !explodeSwap.is(SlotSwap.NONE));
        pauseDelay.visibleWhen(pauseOnKill::on);
        Layers.onRelease(Layers.Layer.WORLD, () -> { OWN_ANCHORS.clear(); BOUND.clear(); });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            BlockPos placed = level.isClientSide() && player == mc.player ? placedAnchor(player, hand, hit) : null;
            if (placed != null) OWN_ANCHORS.add(placed.asLong());
            return InteractionResult.PASS;
        });
    }

    private static boolean gone(long pos) { return !mc.level.getBlockState(BlockPos.of(pos)).is(Blocks.RESPAWN_ANCHOR); }

    /** It works on an anchor right now. */
    static boolean running() { return instance.engaged; }

    @Override
    public void onDisable() {
        release();
        if (mc.player != null) putBack(mc.player); else swap.forget();
        dead.clear();
        pausedFor = 0;
        placeWanted = false;
    }

    private void release() {
        engaged = charged = exploded = false;
        stopAiming();
    }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            onDisable();
            return;
        }
        tick++;
        // A new anchor in the same place is not the old one.
        OWN_ANCHORS.removeIf(AnchorMacro::gone);
        BOUND.removeIf(AnchorMacro::gone);
        if (pausedFor > 0) pausedFor--;
        if (pauseOnKill.on() && someoneDied()) pausedFor = (int) (pauseDelay.dbl() * 20);

        putBack(p);
        if (exploded) stopAiming();
        if (!mc.options.keyUse.isDown() && !placeBind.isDown() && !placeWanted) {
            release();
            return;
        }
        if (engaged) blockVanillaUse();
        if (pausedFor > 0 || !canAct(p) || !CombatRules.canSwitchSlot()) return;
        if (placeWanted) {
            if (tick >= nextAt) place(p);
            return;
        }
        if (SafeAnchor.covering()) { // it aims at the cover spot meanwhile
            engage();
            return;
        }

        BlockHitResult look = CombatRules.look(p);
        if (look.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = SafeAnchor.anchorBehind(look.getBlockPos());
        int charge = chargeAt(pos);
        if (charge == NO_ANCHOR || friendAtAnchor(pos) || !engaged && holdsFoodOrShield(p) || onlyOwn.on() && !OWN_ANCHORS.contains(pos.asLong())) return;
        boolean charges = charge == 0;
        if (charges ? !glowstone.on() || onlyBound.on() && !BOUND.contains(pos.asLong()) : !explode.on()) return;
        ModeSetting how = charges ? glowstoneSwap : explodeSwap;
        // None: until the player holds the right item, the clicks stay theirs.
        if (how.is(SlotSwap.NONE) && p.getMainHandItem().is(Items.GLOWSTONE) != charges) return;
        engage();
        if (SafeAnchor.holds(p, pos, charge)) return;
        BlockHitResult hit = aim(p, pos, !pos.equals(look.getBlockPos()));
        if (hit == null || tick < nextAt) return;

        if (charges && !charged) {
            int slot = findInHotbar(p, Items.GLOWSTONE);
            if (slot == NO_SLOT) {
                mc.player.sendOverlayMessage(Component.literal("Anchor Macro: no glowstone in your hotbar"));
                return;
            }
            swap.to(p, slot, how);
            CombatRules.use(p, hit);
            charged = true;
            clicked(how, glowstoneBack);
        } else if (!charges && !exploded) {
            int slot = how.is(SlotSwap.NONE) ? p.getInventory().getSelectedSlot() : explosionSlot(p, explosionSlot.intValue() - 1);
            if (protectLoot.on() && lootNear(pos)) {
                mc.player.sendOverlayMessage(Component.literal("Protect Loot: not detonating near dropped gear"));
                return;
            }
            if (antiSuicide.on() && SafeAnchor.deadly(p, pos)) {
                mc.player.sendOverlayMessage(Component.literal("Anti Suicide: this anchor would kill you"));
                return;
            }
            if (perfectTiming.on() && AutoHitCrystal.playerNear(Vec3.atCenterOf(pos), other -> !CombatRules.vulnerable(p, other))) return;
            // Vanilla does not detonate while the other hand could still charge the anchor.
            if (slot == NO_SLOT || p.getOffhandItem().is(Items.GLOWSTONE)) return;
            swap.to(p, slot, how);
            CombatRules.use(p, hit);
            exploded = true;
            clicked(how, explodeBack);
        }
    }

    /** Place Bind: an anchor where the crosshair points. */
    private void place(LocalPlayer p) {
        placeWanted = false;
        int slot = findInHotbar(p, Items.RESPAWN_ANCHOR);
        if (!place.on() || placeSwap.is(SlotSwap.NONE) && !p.getMainHandItem().is(Items.RESPAWN_ANCHOR)) return;
        if (slot == NO_SLOT) {
            mc.player.sendOverlayMessage(Component.literal("Anchor Macro: no anchor in your hotbar"));
            return;
        }
        CombatRules.pick();
        BlockPos pos = CombatRules.spot(p, slot, mc.hitResult);
        if (pos == null) return;
        swap.to(p, slot, placeSwap);
        if (CombatRules.use(p, (BlockHitResult) mc.hitResult)) BOUND.add(pos.asLong());
        clicked(placeSwap, placeBack);
    }

    private void clicked(ModeSetting how, BoolSetting back) {
        nextAt = tick + Math.max(1, CombatRules.ticks(delay));
        goesBack = back.on() || how.is(SlotSwap.SILENT); // in putBack, the next tick
    }

    private void putBack(LocalPlayer p) {
        if (goesBack) swap.back(p); else swap.forget();
    }

    private void engage() {
        engaged = true;
        blockVanillaUse();
    }

    /** The held button must not click with the slots this module selects. */
    private static void blockVanillaUse() {
        while (mc.options.keyUse.consumeClick()) {}
        MinecraftAccessor client = (MinecraftAccessor) mc;
        client.pitufos$rightClickDelay(Math.max(client.pitufos$rightClickDelay(), 2));
    }

    /** The crosshair's hit on {@code anchor}, or null. Turns silently only when the cover block hides it from the camera. */
    private BlockHitResult aim(LocalPlayer p, BlockPos anchor, boolean covered) {
        if (covered) {
            Vec3 point = CombatRules.visiblePoint(p, anchor, null);
            if (point == null) return null;
            Rotations.silent(p, point);
            aimed = true;
        }
        CombatRules.pick();
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(anchor) ? hit : null;
    }

    private void stopAiming() {
        if (aimed && !SafeAnchor.covering()) Rotations.clear();
        aimed = false;
    }

    /** Another player died since the last call. */
    private boolean someoneDied() {
        boolean found = false;
        for (Player other : mc.level.players()) {
            if (other == mc.player) continue;
            if (other.isDeadOrDying()) found |= dead.add(other.getUUID());
            else dead.remove(other.getUUID());
        }
        return found;
    }

    private static boolean holdsFoodOrShield(LocalPlayer p) {
        return foodOrShield(p.getMainHandItem()) || foodOrShield(p.getOffhandItem());
    }

    private static boolean foodOrShield(ItemStack stack) { return stack.has(DataComponents.FOOD) || stack.is(Items.SHIELD); }

    private static boolean lootNear(BlockPos pos) {
        return !mc.level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(LOOT_RANGE), drop -> {
            ItemStack stack = drop.getItem();
            return stack.is(ItemTags.ARMOR_ENCHANTABLE) || stack.is(ItemTags.SWORDS) || stack.is(Items.TOTEM_OF_UNDYING);
        }).isEmpty();
    }

    // ---- Shared with Safe Anchor ----

    static BlockPos placedAnchor(Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(Items.RESPAWN_ANCHOR)) return null;
        if (player.level().getBlockState(hit.getBlockPos()).is(Blocks.RESPAWN_ANCHOR) && !player.isShiftKeyDown()) return null;
        BlockPlaceContext placement = new BlockPlaceContext(player, hand, held, hit);
        return placement.canPlace() ? placement.getClickedPos() : null;
    }

    static boolean canAct(LocalPlayer p) { return playing(p) && !p.isUsingItem() && !Combo.busy(); }

    static boolean playing(LocalPlayer p) {
        return p != null && mc.level != null && mc.gameMode != null && mc.gui.screen() == null
            && mc.mouseHandler.isMouseGrabbed() && p.isAlive() && !p.isSpectator() && !p.isHandsBusy();
    }

    static int chargeAt(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return state.is(Blocks.RESPAWN_ANCHOR) ? state.getValue(RespawnAnchorBlock.CHARGE) : NO_ANCHOR;
    }

    static boolean friendAtAnchor(BlockPos pos) {
        return Friends.inBlastRange(mc.level, Vec3.atCenterOf(pos), BLAST_RANGE);
    }

    /** {@code preferred}, unless it holds a block and another slot does not; never glowstone, which would charge the anchor. */
    static int explosionSlot(LocalPlayer p, int preferred) {
        if (!isBlock(p, preferred)) return preferred;
        for (int i = 0; i < HOTBAR_SIZE; i++) if (!isBlock(p, i)) return i;
        if (!p.getInventory().getItem(preferred).is(Items.GLOWSTONE)) return preferred;
        for (int i = 0; i < HOTBAR_SIZE; i++) if (!p.getInventory().getItem(i).is(Items.GLOWSTONE)) return i;
        return NO_SLOT;
    }

    private static boolean isBlock(LocalPlayer p, int slot) { return p.getInventory().getItem(slot).getItem() instanceof BlockItem; }

    static int findInHotbar(LocalPlayer p, Item item) {
        if (p.getMainHandItem().is(item)) return p.getInventory().getSelectedSlot();
        for (int i = 0; i < HOTBAR_SIZE; i++) if (p.getInventory().getItem(i).is(item)) return i;
        return NO_SLOT;
    }
}
