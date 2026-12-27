package dev.pitufos.client.modules.combat;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.player.PlayerEntity;

/** Hits what is under the crosshair. The player aims. The rows and their order are the ones players know from Prestige. */
public final class Triggerbot extends Module {
    private static final int NOBODY = -1;

    { addBindMode(); } // first: a heading in the first row would turn the headings into pages
    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final BoolSetting players = add(new BoolSetting("Players", true).desc("Hits players."));
    private final BoolSetting anything = add(new BoolSetting("Anything", false).desc("Hits everything that can be hit, also animals and boats."));
    private final BoolSetting sticky = add(new BoolSetting("Sticky Target", false)
        .desc("Stays with the first player it hit until they die or leave Sticky Range."));
    private final NumberSetting stickyRange = add(new NumberSetting("Sticky Range", 5, 1, 12, 0.5).suffix(" blocks"));
    private final HeaderSetting hSword = add(new HeaderSetting("Sword Settings"));
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", true).desc("Only with a sword or axe in hand."));
    private final BoolSetting critTiming = add(new BoolSetting("Criticals Timing", false).desc("In a jump, waits until you fall."));
    private final BoolSetting invisibles = add(new BoolSetting("Attack Invisibles", false).desc("Also hits invisible players."));
    private final BoolSetting critOnly = add(new BoolSetting("Crit Only", false).desc("Never hits without a critical hit, so not from the ground."));
    private final HeaderSetting hAttack = add(new HeaderSetting("Attack"));
    private final BoolSetting leftClick = add(new BoolSetting("Require Left Click", false).desc("Only while you hold the attack key."));
    private final BoolSetting pauseInScreen = add(new BoolSetting("Pause In Screen", true).desc("Pauses while a screen is open."));
    private final BoolSetting ignoreFriends = add(new BoolSetting("Ignore Friends", true).desc("Skips players on your friend list."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 0, 0, 500).desc("Random time after your crosshair reaches the target."));
    private final NumberSetting missChance = add(new NumberSetting("Miss Chance", 0, 0, 100, 1).suffix("%")
        .desc("Chance to leave a player alone until your crosshair comes back to them."));
    private final BoolSetting customDelay = add(new BoolSetting("Custom Delay", false)
        .desc("Hits again after Custom Cooldown, also when the hit does no damage. Off: waits until a hit counts again, half a second."));
    private final RangeSetting customCooldown = add(new RangeSetting("Custom Cooldown", 100, 200, 0, 1000).suffix(" ms").desc("Random time between two hits."));

    /** Counts the ticks of this module. */
    private int tick;
    /** Ids, because a player keeps its whole world in memory. */
    private int seen = NOBODY, struck = NOBODY, locked = NOBODY;
    private int reactAt, struckAt, customAt;
    private boolean missed;

    public Triggerbot() {
        super("Triggerbot", "Hits the player under your crosshair.", Category.COMBAT, "Sword");
        stickyRange.visibleWhen(sticky::on);
        customCooldown.visibleWhen(customDelay::on);
    }

    @Override public void onDisable() { seen = struck = locked = NOBODY; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        Entity target = mayAct(p) ? target(p) : null;
        if (target == null) {
            seen = NOBODY;
            return;
        }
        int id = target.getNetworkId();
        if (id != seen) {
            seen = id;
            reactAt = tick + CombatRules.ticks(delay);
            missed = target instanceof PlayerEntity && CombatRules.roll(missChance);
        }
        if (tick < reactAt || missed || !worth(p, target)) return;
        struck = id;
        struckAt = tick;
        customAt = tick + CombatRules.ticks(customCooldown);
        if (sticky.on() && target instanceof PlayerEntity) locked = id;
        CombatRules.hit(p, target);
    }

    private boolean mayAct(LocalClientPlayerEntity p) {
        if (leftClick.on() && !mc.options.attackKey.isPressed()) return false;
        return CombatRules.canAct(p) || !pauseInScreen.on() && p != null && mc.world != null && mc.screen != null
            && p.isAlive() && !p.isSpectator() && !p.hasItemInUse() && !Combo.busy();
    }

    /** What is under the crosshair, if the settings allow to hit it. */
    private Entity target(LocalClientPlayerEntity p) {
        Entity entity = weaponOnly.on() && !CombatRules.weapon(p.getItemInHand()) ? null : CombatRules.crosshairEntity();
        if (!(entity instanceof PlayerEntity other)) return entity != null && anything.on() && entity.isAlive() && entity.canBePunched() ? entity : null;
        boolean friend = !ignoreFriends.on() && Friends.has(other) && other.isAlive() && !other.isSpectator();
        if (!players.on() && !anything.on() || !friend && !CombatRules.enemy(p, other) || !invisibles.on() && other.isInvisible()) return null;
        return sticky.on() && lockedOnOther(p, other) ? null : other;
    }

    private boolean lockedOnOther(LocalClientPlayerEntity p, PlayerEntity other) {
        Entity first = locked == NOBODY ? null : mc.world.getEntity(locked);
        if (first == null || !first.isAlive() || first.squaredDistanceTo(p) > stickyRange.dbl() * stickyRange.dbl()) locked = NOBODY;
        return locked != NOBODY && locked != other.getNetworkId();
    }

    private boolean worth(LocalClientPlayerEntity p, Entity target) {
        if (customDelay.on()) {
            if (tick < customAt) return false;
        } else if (target.getNetworkId() == struck && tick - struckAt < CombatRules.IMMUNE // the client shows a hit only later
            || target instanceof LivingEntity living && !CombatRules.vulnerable(p, living)) return false;
        return !(critOnly.on() && !CombatRules.critPossible(p)) && (!critTiming.on() && !critOnly.on() || CombatRules.critOrGround(p));
    }
}
