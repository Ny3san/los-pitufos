package dev.pitufos.client.modules.combat;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

/** Hits what is under the crosshair. The player aims. The rows and their order are the ones players know from Prestige. */
public final class Triggerbot extends Module {
    private static final int NOBODY = -1;

    { addBindMode(); } // first: a heading in the first row would turn the headings into pages

    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final BoolSetting players = add(new BoolSetting("Players", true).desc("Hits players."));
    private final BoolSetting crystals = add(new BoolSetting("Crystals", true).desc("Hits end crystals, by the rules under Crystal Settings."));
    private final BoolSetting anything = add(new BoolSetting("Anything", false).desc("Hits everything that can be hit, also animals and boats."));
    private final BoolSetting sticky = add(new BoolSetting("Sticky Target", false)
        .desc("Stays with the first player it hit until they die or leave Sticky Range."));
    private final NumberSetting stickyRange = add(new NumberSetting("Sticky Range", 5, 1, 12, 0.5).suffix(" blocks"));

    private final HeaderSetting hSword = add(new HeaderSetting("Sword Settings"));
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", true).desc("Only with a sword, axe, mace or trident in hand. Not for crystals."));
    private final BoolSetting critTiming = add(new BoolSetting("Criticals Timing", false)
        .desc("In a jump, waits until you fall with a charged weapon."));
    private final BoolSetting invisibles = add(new BoolSetting("Attack Invisibles", false).desc("Also hits invisible players."));
    private final BoolSetting critOnly = add(new BoolSetting("Crit Only", false).desc("Never hits without a critical hit, so not from the ground."));
    private final BoolSetting stopSprint = add(new BoolSetting("Stop Sprint", true)
        .desc("Lets go of W for a tick before a hit of Criticals Timing or Crit Only: a sprint hit is no crit."));

    private final HeaderSetting hCrystal = add(new HeaderSetting("Crystal Settings"));
    private final BoolSetting crystalOnly = add(new BoolSetting("Crystal Only", true).desc("Hits crystals only while you hold one."));
    private final BoolSetting onGround = add(new BoolSetting("On Ground", true).desc("Hits crystals only while you stand on the ground."));
    private final BoolSetting pauseOnKill = add(new BoolSetting("Pause On Kill", false).desc("Hits no crystal while a killed player still lies there."));

    private final HeaderSetting hAttack = add(new HeaderSetting("Attack"));
    private final BoolSetting leftClick = add(new BoolSetting("Require Left Click", false).desc("Only while you hold the attack key."));
    private final BoolSetting pauseInScreen = add(new BoolSetting("Pause In Screen", true).desc("Pauses while a screen is open."));
    private final BoolSetting ignoreFriends = add(new BoolSetting("Ignore Friends", true).desc("Skips players on your friend list."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 0, 500).desc("Random time after your crosshair reaches the target."));
    private final RangeSetting cooldown = add(new RangeSetting("Cooldown", 80, 85, 0, 100).suffix("%")
        .desc("Random attack charge each hit waits for. 100 hits with full damage. A mace smash never waits."));
    private final BoolSetting tpsSync = add(new BoolSetting("TPS Sync", true)
        .desc("Waits longer on a lagging server, where your attack charges slower than your client shows."));
    private final NumberSetting missChance = add(new NumberSetting("Miss Chance", 0, 0, 100, 1).suffix("%")
        .desc("Chance to leave a player alone until your crosshair comes back to them."));
    private final BoolSetting customDelay = add(new BoolSetting("Custom Delay", false).desc("Waits for Custom Cooldown instead of the attack charge."));
    private final RangeSetting customCooldown = add(new RangeSetting("Custom Cooldown", 100, 200, 0, 1000).suffix(" ms").desc("Random time between two hits."));

    /** Counts the ticks of this module. */
    private int tick;
    /** Ids, because a player keeps its whole world in memory. */
    private int seen = NOBODY, struck = NOBODY, locked = NOBODY;
    private int reactAt, struckAt, customAt, charge;
    private boolean missed;

    public Triggerbot() {
        super("Triggerbot", "Hits the player or crystal under your crosshair.", Category.COMBAT, "Sword");
        stickyRange.visibleWhen(sticky::on);
        customCooldown.visibleWhen(customDelay::on);
        charge = cooldown.roll();
    }

    @Override public void onDisable() { seen = struck = locked = NOBODY; }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        tick++;
        Entity target = mayAct(p) ? target(p) : null;
        if (target == null) {
            seen = NOBODY;
            return;
        }
        if (target.getId() != seen) {
            seen = target.getId();
            reactAt = tick + CombatRules.ticks(delay);
            missed = target instanceof Player && CombatRules.roll(missChance);
        }
        if (tick < reactAt || missed) return;
        if (target instanceof Player && AutoShieldBreaker.breakFor(p)) return;
        // The client shows a hit only later: no second one on the same target meanwhile.
        boolean fresh = target.getId() != struck || tick - struckAt >= CombatRules.IMMUNE;
        if (target instanceof EndCrystal ? !fresh : !worth(p, target, fresh)) return;
        struck = target.getId();
        struckAt = tick;
        if (!(target instanceof EndCrystal)) {
            charge = cooldown.roll();
            customAt = tick + CombatRules.ticks(customCooldown);
            if (sticky.on() && target instanceof Player) locked = struck;
        }
        AutoShieldBreaker.hit(p, target);
    }

    private boolean mayAct(LocalPlayer p) {
        if (leftClick.on() && !mc.options.keyAttack.isDown()) return false;
        return AnchorMacro.canAct(p) || !pauseInScreen.on() && p != null && mc.level != null && mc.gameMode != null && mc.gui.screen() != null
            && p.isAlive() && !p.isSpectator() && !p.isUsingItem() && !Combo.busy();
    }

    /** What is under the crosshair, if the settings allow to hit it. */
    private Entity target(LocalPlayer p) {
        CombatRules.pick();
        // A spear stabs with a packet of its own.
        if (!(mc.hitResult instanceof EntityHitResult hit) || p.getMainHandItem().has(DataComponents.PIERCING_WEAPON)) return null;
        Entity entity = hit.getEntity();
        if (entity instanceof EndCrystal) return (crystals.on() || anything.on()) && crystal(p) ? entity : null;
        if (weaponOnly.on() && !CombatRules.weapon(p.getMainHandItem())) return null;
        if (!(entity instanceof Player other)) return anything.on() && entity.isAlive() && entity.isAttackable() ? entity : null;
        boolean friend = !ignoreFriends.on() && Friends.has(other) && other.isAlive() && !other.isSpectator();
        if (!players.on() && !anything.on() || !friend && !CombatRules.enemy(p, other) || !invisibles.on() && other.isInvisible()) return null;
        return sticky.on() && lockedOnOther(p, other) ? null : other;
    }

    private boolean crystal(LocalPlayer p) {
        if (AutoHitCrystal.running()) return false;
        if (crystalOnly.on() && !p.isHolding(Items.END_CRYSTAL) || onGround.on() && !p.onGround()) return false;
        if (pauseOnKill.on()) for (Player other : mc.level.players()) if (other != p && other.isDeadOrDying()) return false;
        return true;
    }

    private boolean lockedOnOther(LocalPlayer p, Player other) {
        Entity first = locked == NOBODY ? null : mc.level.getEntity(locked);
        if (first == null || !first.isAlive() || first.distanceToSqr(p) > stickyRange.dbl() * stickyRange.dbl()) locked = NOBODY;
        return locked != NOBODY && locked != other.getId();
    }

    private boolean worth(LocalPlayer p, Entity target, boolean fresh) {
        boolean smash = p.getMainHandItem().is(Items.MACE) && AutoMace.canSmash(p);
        if (customDelay.on()) {
            if (tick < customAt) return false;
        } else if (!smash && !charged(p) || !fresh || target instanceof LivingEntity living && !CombatRules.vulnerable(p, living)) return false;
        if (target instanceof Player other && AutoShieldBreaker.shielded(p, other)) return false;
        if (smash) return true;
        if (critOnly.on() && (!CombatRules.critPossible(p) || p.isSprinting() && !stopSprint.on())) return false;
        return !critTiming.on() && !critOnly.on() || CombatRules.critNow(p, stopSprint.on()); // last: it lets go of W
    }

    private boolean charged(LocalPlayer p) {
        int need = Math.clamp(charge, cooldown.get().low(), cooldown.get().high());
        // The server counts fewer ticks than the client while it lags.
        double behind = tpsSync.on() ? p.getCurrentItemAttackStrengthDelay() * need / 100 * (slowdown(Math.max(second, Util.getMillis() - timeAt)) - 1) : 0;
        return p.getAttackStrengthScale((float) (0.5 - behind)) * 100 >= need;
    }

    /** Real length of the server's last 20 ticks, and when the client heard of them. */
    private static long second = 1000, timeAt = Util.getMillis();

    /** The server sends the time every 20 ticks, and now and then in between. */
    public static void serverTime() {
        long now = Util.getMillis();
        if (now - timeAt < 900) return;
        second = now - timeAt;
        timeAt = now;
    }

    /** How many times longer than normal 20 ticks took. Up to 100 ms more is only the network. */
    static double slowdown(long millis) { return millis <= 1100 ? 1 : Math.min(millis / 1000.0, 4); }
}
