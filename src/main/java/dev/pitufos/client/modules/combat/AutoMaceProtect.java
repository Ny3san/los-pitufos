package dev.pitufos.client.modules.combat;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Raises a shield against a player who falls at you, as for a mace hit. A shield blocks from five ticks after the click
 * on, and only what comes from in front, so the click does not wait for the head.
 */
public final class AutoMaceProtect extends Combo {
    /** A hit reaches 3 blocks; the rest is for what the client cannot know of both moves. */
    private static final double REACH = 4;
    /** Ticks without danger before the shield goes down: Wind Burst throws the attacker up again. */
    private static final int CALM = 8;
    /** Longer than any fall. */
    private static final int LONGEST = 200;

    private static boolean holds;

    { addBindMode(); }

    private final NumberSetting minFall = add(new NumberSetting("Min Fall", 2, AutoMace.SMASH_FALL, 20, 0.5).suffix(" blocks")
        .desc("Only players who have fallen this far. A mace hits harder from 1.5 on, a normal jump stays below."));
    private final NumberSetting early = add(new NumberSetting("Raise Before", 500, 250, 1500, 50).whole().suffix(" ms")
        .desc("How long before they can hit you the shield goes up. It needs 250 by itself."));
    private final BoolSetting onlyMace = add(new BoolSetting("Only Mace", false).desc("Only against players with a mace in hand. Off: also those who may switch to it at the last moment."));

    { addSwapBack(); }

    private Player attacker;
    private InteractionHand hand;
    private int calm;

    public AutoMaceProtect() {
        super("AutoMaceProtect", "Raises your shield when a player falls at you: takes it from the hotbar or the offhand and turns to them. Waits while you eat or draw a bow.", "Spear x Mace", false);
    }

    /** Mixin hook: the shield stays up although the player does not hold the key. */
    public static boolean holds() { return holds; }

    @Override boolean ready(LocalPlayer p) { return AnchorMacro.playing(p) && (holds || !p.isUsingItem()); }

    @Override
    void watch(LocalPlayer p) {
        attacker = falling(p);
        if (attacker == null || !raise(p)) return;
        calm = 0;
        begin(LONGEST);
    }

    @Override
    void step(LocalPlayer p) {
        Player next = falling(p);
        if (next != null) {
            attacker = next;
            calm = 0;
        } else if (++calm > CALM || !attacker.isAlive()) {
            end("the danger is over");
            return;
        }
        if (p.isUsingItem()) face(p);
        else if (!raise(p)) end("no shield left"); // an axe disabled it
    }

    private void face(LocalPlayer p) {
        Rotations.silent(p, attacker.getBoundingBox().getCenter());
        Rotations.turning = false; // the shield does not wait for it
    }

    private boolean raise(LocalPlayer p) {
        int slot = CombatRules.find(p, 0, 9, stack -> usable(p, stack));
        hand = usable(p, p.getOffhandItem()) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (hand == InteractionHand.MAIN_HAND && slot == AnchorMacro.NO_SLOT) return false;
        face(p);
        if (hand == InteractionHand.MAIN_HAND) swap.to(p, slot);
        CombatRules.useHeld(p, hand);
        return holds = p.isUsingItem();
    }

    private static boolean usable(LocalPlayer p, ItemStack stack) { return stack.is(Items.SHIELD) && !p.getCooldowns().isOnCooldown(stack); }

    /** The player who can hit you first, out of those who fall at you; null without one. */
    private Player falling(LocalPlayer p) {
        int ahead = CombatRules.late(p) + CombatRules.ticks(early), soonest = ahead + 1;
        Player first = null;
        for (Player other : mc.level.players()) {
            if (Track.fallen(other) < minFall.dbl() || onlyMace.on() && !other.getMainHandItem().is(Items.MACE) || !CombatRules.enemy(p, other) || !p.hasLineOfSight(other)) continue;
            var way = Track.of(other);
            for (int tick = 0; tick < soonest; tick++) {
                AABB box = other.getBoundingBox().move(way.apply(tick));
                Vec3 eye = p.getEyePosition();
                if (box.distanceToSqr(eye) > REACH * REACH) continue;
                soonest = tick;
                first = other;
            }
        }
        return first;
    }

    @Override
    void stopped() {
        boolean mine = holds;
        holds = false;
        attacker = null;
        LocalPlayer p = mc.player;
        if (!mine || p == null || !p.isUsingItem() || mc.options.keyUse.isDown() && hand == InteractionHand.OFF_HAND) return;
        mc.gameMode.releaseUsingItem(p);
        CombatRules.clicked = true; // the slot goes back in the next tick
        PitufosClient.LOGGER.debug("{}: shield down", name);
    }
}
