package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Swaps to a better weapon for the player's own click and hits in the same tick. The server updates the attack values
 * after the hit, so it mixes the charge of the old weapon with the enchantments of the new one.
 */
public final class HitSwap extends Combo {
    { addBindMode(); }

    private final BoolSetting breach = add(new BoolSetting("Breach Swap", true).desc("Hits with a mace with Breach, which goes through armor."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of your clicks make a Breach Swap."));

    private final HeaderSetting hSword = add(new HeaderSetting("Swap Hit"));
    private final BoolSetting sword = add(new BoolSetting("Sword Swap", false).desc("Without a weapon in your hand, hits with your sword."));
    private final BoolSetting totemOnly = add(new BoolSetting("Totem Only", false).desc("Only while you hold a totem."));
    private final RangeSetting swordDelay = add(CombatRules.ms("Swap Delay", 50, 500).desc("Random time between the swap to the sword and its hit. 0 keeps your attack charge, so it deals more."));

    { addSwapBack(50, 50); }

    private final BoolSetting aware = add(new BoolSetting("Shield Aware", true).desc("Makes none of the other swaps on a raised shield that faces you."));
    private final BoolSetting axe = add(new BoolSetting("Prefer Axe", true).desc("Hits a shield that faces you with an axe, which breaks it."));

    { addExtras(); }

    private final BoolSetting smash = add(new BoolSetting("Mace Smash", true)
        .desc("While you fall more than 1.5 blocks, hits with the mace that deals the most to that player."));
    private final BoolSetting stunSlam = add(new BoolSetting("Stun Slam", false)
        .desc("After an axe hit on a shield, smashes with a mace in the next tick if you fall."));

    private Player target;
    /** Ticks until the hit of a Sword Swap; -1 during a Stun Slam. */
    private int wait = -1;

    public HitSwap() {
        super("HitSwap", "Your click hits with the best weapon in your hotbar for that moment.", "Spear x Mace", false);
        stunSlam.visibleWhen(axe::on);
        totemOnly.visibleWhen(sword::on);
        swordDelay.visibleWhen(sword::on);
    }

    @Override
    void watch(LocalPlayer p) {
        if (p.getMainHandItem().has(DataComponents.PIERCING_WEAPON)) return;
        Player other = AutoShieldBreaker.crosshairPlayer(p);
        if (other == null) return;
        boolean shield = AutoShieldBreaker.shielded(p, other);
        int slot = shield && axe.on() ? AutoShieldBreaker.findAxe(p) : AnchorMacro.NO_SLOT;
        boolean slam = stunSlam.on() && slot != AnchorMacro.NO_SLOT, draw = false;
        if (slot == AnchorMacro.NO_SLOT && !(shield && aware.on())) {
            if (AutoMace.canSmash(p)) slot = smash.on() ? bestMace(p, other, p.fallDistance) : AnchorMacro.NO_SLOT;
            else if (breach.on() && CombatRules.roll(chance)) slot = mace(p, Enchantments.BREACH, true);
            draw = slot == AnchorMacro.NO_SLOT && sword.on() && !CombatRules.weapon(p.getMainHandItem()) && (!totemOnly.on() || p.getMainHandItem().is(Items.TOTEM_OF_UNDYING));
            if (draw) slot = CombatRules.find(p, 0, 9, stack -> stack.is(ItemTags.SWORDS));
        }
        if (slot == AnchorMacro.NO_SLOT || slot == p.getInventory().getSelectedSlot() && !slam || !mc.options.keyAttack.consumeClick()) return;
        swap.to(p, slot);
        target = other;
        wait = draw ? CombatRules.ticks(swordDelay) : -1;
        if (wait > 0) {
            begin(wait + 1);
            return;
        }
        AutoShieldBreaker.hit(p, other);
        if (!slam) return;
        begin(1);
    }

    /** Sword Swap: the sword is out. Stun Slam: the shield is down now. */
    @Override
    void step(LocalPlayer p) {
        if (wait >= 0) {
            if (--wait > 0) return;
            if (AutoShieldBreaker.crosshairPlayer(p) == target) AutoShieldBreaker.hit(p, target);
            end("sword hit over");
            return;
        }
        int mace = bestMace(p, target, p.fallDistance);
        if (mace == AnchorMacro.NO_SLOT || !AutoMace.canSmash(p) || AutoShieldBreaker.crosshairPlayer(p) != target) {
            end("no smash possible");
            return;
        }
        swap.to(p, mace);
        AutoShieldBreaker.hit(p, target);
        end("smash sent");
    }

    @Override void stopped() { target = null; }

    /** The mace that hurts {@code target} most after {@code fallen} blocks, the held one among equals: Breach against armor, Density from high up. */
    static int bestMace(LocalPlayer p, Player target, double fallen) {
        int best = AnchorMacro.NO_SLOT, held = p.getInventory().getSelectedSlot();
        double most = -1;
        for (int n = 0; n < 9; n++) {
            int i = (held + n) % 9;
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.is(Items.MACE)) continue;
            double damage = CombatRules.hitDamage(target, p, stack, fallen);
            if (damage <= most) continue;
            most = damage;
            best = i;
        }
        return best;
    }

    /** The mace with the highest level of {@code key}, the held one among equals; with {@code needed} it must have it. */
    static int mace(LocalPlayer p, ResourceKey<Enchantment> key, boolean needed) {
        int best = AnchorMacro.NO_SLOT, most = needed ? 0 : -1, held = p.getInventory().getSelectedSlot();
        for (int n = 0; n < 9; n++) {
            int i = (held + n) % 9;
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.is(Items.MACE)) continue;
            int level = CombatRules.enchantment(stack, key);
            if (level <= most) continue;
            most = level;
            best = i;
        }
        return best;
    }
}
