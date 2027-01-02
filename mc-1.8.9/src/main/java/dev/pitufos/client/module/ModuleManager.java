package dev.pitufos.client.module;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.ConfigManager;
import dev.pitufos.client.config.Lang;
import dev.pitufos.client.gui.BlockNotice;
import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.modules.DrDonut.AirStuck;
import dev.pitufos.client.modules.DrDonut.AntiTrap;
import dev.pitufos.client.modules.DrDonut.AutoRelog;
import dev.pitufos.client.modules.DrDonut.BaseFinder;
import dev.pitufos.client.modules.DrDonut.ChunkChanges;
import dev.pitufos.client.modules.DrDonut.FakeStats;
import dev.pitufos.client.modules.DrDonut.NoFall;
import dev.pitufos.client.modules.DrDonut.PlayerAlert;
import dev.pitufos.client.modules.DrDonut.RenderToggle;
import dev.pitufos.client.modules.DrDonut.SpawnerFinder;
import dev.pitufos.client.modules.DrDonut.SpeedMine;
import dev.pitufos.client.modules.DrDonut.StaffAlert;
import dev.pitufos.client.modules.combat.AimAssist;
import dev.pitufos.client.modules.combat.AntiMisclick;
import dev.pitufos.client.modules.combat.AutoArmor;
import dev.pitufos.client.modules.combat.AutoBlockIn;
import dev.pitufos.client.modules.combat.AutoClick;
import dev.pitufos.client.modules.combat.AutoCobweb;
import dev.pitufos.client.modules.combat.AutoDrain;
import dev.pitufos.client.modules.combat.AutoPot;
import dev.pitufos.client.modules.combat.AutoPotRefill;
import dev.pitufos.client.modules.combat.AutoRecraft;
import dev.pitufos.client.modules.combat.AutoSoup;
import dev.pitufos.client.modules.combat.AutoTool;
import dev.pitufos.client.modules.combat.BlockHit;
import dev.pitufos.client.modules.combat.Eagle;
import dev.pitufos.client.modules.combat.HitSelect;
import dev.pitufos.client.modules.combat.HitSwap;
import dev.pitufos.client.modules.combat.JumpReset;
import dev.pitufos.client.modules.combat.KbDisplacement;
import dev.pitufos.client.modules.combat.PearlGrappling;
import dev.pitufos.client.modules.combat.QuickThrow;
import dev.pitufos.client.modules.combat.RodMacro;
import dev.pitufos.client.modules.combat.STap;
import dev.pitufos.client.modules.combat.Scaffold;
import dev.pitufos.client.modules.combat.SilentAura;
import dev.pitufos.client.modules.combat.SlotSwap;
import dev.pitufos.client.modules.combat.Triggerbot;
import dev.pitufos.client.modules.combat.WTap;
import dev.pitufos.client.modules.misc.AntiBot;
import dev.pitufos.client.modules.misc.CommandMacro;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.FastUse;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.movement.Fly;
import dev.pitufos.client.modules.movement.NoJumpDelay;
import dev.pitufos.client.modules.movement.ToggleSprint;
import dev.pitufos.client.modules.visual.BedESP;
import dev.pitufos.client.modules.visual.Cosmetics;
import dev.pitufos.client.modules.visual.CsKnife;
import dev.pitufos.client.modules.visual.CustomCrosshair;
import dev.pitufos.client.modules.visual.CustomFov;
import dev.pitufos.client.modules.visual.Disguise;
import dev.pitufos.client.modules.visual.DurabilityNumbers;
import dev.pitufos.client.modules.visual.FreeLook;
import dev.pitufos.client.modules.visual.Freecam;
import dev.pitufos.client.modules.visual.Fullbright;
import dev.pitufos.client.modules.visual.HitParticles;
import dev.pitufos.client.modules.visual.ItemESP;
import dev.pitufos.client.modules.visual.ItemHighlight;
import dev.pitufos.client.modules.visual.ModuleList;
import dev.pitufos.client.modules.visual.Nametags;
import dev.pitufos.client.modules.visual.Online;
import dev.pitufos.client.modules.visual.NoBlindness;
import dev.pitufos.client.modules.visual.Performance;
import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.modules.visual.StorageESP;
import dev.pitufos.client.modules.visual.Tracers;
import dev.pitufos.client.modules.visual.Trajectories;
import dev.pitufos.client.modules.visual.Zoom;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerHandActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerUseC2SPacket;
import net.minecraft.world.HitResult;

/** All modules, in the order they run. */
public final class ModuleManager {
    private final List<Module> modules = new ArrayList<>();
    /** Modules that threw. They stay out of every loop until the next tick switches them off. */
    private final List<Module> broken = new ArrayList<>();
    /** From this ping on (ms) the combat modules are paused. */
    private static final int LAG_PING = 300;
    private boolean lagging, blocked;
    /** How many times a module threw since the start. */
    public int crashes;

    public ModuleManager() {
        modules.add(new AutoClick()); // its clicks go through HitSelect as well
        modules.add(new HitSelect()); // before the modules that take the player's clicks
        modules.add(new AutoCobweb());
        modules.add(new AutoDrain());
        modules.add(new AutoPot());
        modules.add(new AutoPotRefill());
        modules.add(new PearlGrappling());
        modules.add(new QuickThrow());
        modules.add(new JumpReset());
        modules.add(new KbDisplacement());
        modules.add(new WTap());
        modules.add(new STap());
        modules.add(new BlockHit());
        modules.add(new RodMacro());
        modules.add(new HitSwap());
        modules.add(new AimAssist());
        modules.add(new Triggerbot());
        modules.add(new SilentAura());
        modules.add(new Scaffold());
        modules.add(new Eagle());
        modules.add(new AutoBlockIn());
        modules.add(new AutoTool());
        modules.add(new AutoArmor());
        modules.add(new AutoSoup());
        modules.add(new AutoRecraft());
        modules.add(new AntiMisclick()); // after the modules that take a click for a better hit
        modules.add(new ToggleSprint());
        modules.add(new Fly());
        modules.add(new NoJumpDelay());
        modules.add(new AntiBot());
        modules.add(new NameProtect());
        modules.add(new FakeRole());
        modules.add(new FastUse());
        modules.add(new CommandMacro());
        modules.add(new PlayerESP());
        modules.add(new Tracers());
        modules.add(new Nametags());
        modules.add(new StorageESP());
        modules.add(new BedESP());
        modules.add(new ItemESP());
        modules.add(new Fullbright());
        modules.add(new Zoom());
        modules.add(new CustomFov());
        modules.add(new HitParticles());
        modules.add(new Freecam());
        modules.add(new FreeLook());
        modules.add(new Trajectories());
        modules.add(new ItemHighlight());
        modules.add(new DurabilityNumbers());
        modules.add(new CsKnife());
        modules.add(new Disguise());
        modules.add(new Cosmetics());
        modules.add(new CustomCrosshair());
        modules.add(new ModuleList());
        modules.add(new NoBlindness());
        modules.add(new Performance());
        modules.add(new RenderOptimizer());
        modules.add(new BaseFinder());
        modules.add(new SpawnerFinder());
        modules.add(new StaffAlert());
        modules.add(new PlayerAlert());
        modules.add(new FakeStats());
        modules.add(new AirStuck());
        modules.add(new NoFall());
        modules.add(new SpeedMine());
        modules.add(new AntiTrap());
        modules.add(new AutoRelog());
        modules.add(new ChunkChanges());
        modules.add(new RenderToggle());
    }

    public List<Module> all() { return modules; }

    public static List<Module> filter(List<Module> modules, Category current, String query) {
        if (query.isBlank()) return modules.stream().filter(m -> m.category == current).toList();
        String[] words = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        List<Module> out = matching(modules, words, ModuleManager::searchableName);
        // Without such a name: the game mode, the category or the description.
        if (out.isEmpty()) out = matching(modules, words, m -> searchableName(m) + " " + m.category.label + " " + Section.of(m).label + " " + m.group + " " + Lang.tr(m.description));
        return out;
    }

    private static List<Module> matching(List<Module> modules, String[] words, Function<Module, String> text) {
        return modules.stream().filter(m -> matches(text.apply(m), words)).sorted(Comparator.comparing(m -> m.category)).toList();
    }

    private static String searchableName(Module m) { return m.displayName + " " + m.name.replace(" ", ""); }

    private static boolean matches(String text, String[] words) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String word : words) if (!lower.contains(word)) return false;
        return true;
    }

    private boolean runs(Module m) { return m.isEnabled() && !broken.contains(m); }

    private void crashed(Module m, Throwable e) {
        crashes++;
        if (!broken.contains(m)) broken.add(m);
        PitufosClient.LOGGER.error("{} threw and is switched off", m.name, e);
    }

    /** Runs {@code action} for every module that is on; one that throws is switched off. */
    private void each(Consumer<Module> action) {
        for (Module m : modules) if (runs(m)) {
            try {
                action.accept(m);
            } catch (RuntimeException | LinkageError e) {
                crashed(m, e);
            }
        }
    }

    private void switchOffBroken() {
        for (Module m : broken) {
            try {
                m.setEnabled(false);
            } catch (RuntimeException | LinkageError e) {
                PitufosClient.LOGGER.error("{} could not clean up", m.name, e);
            }
            Minecraft.getInstance().gui.setOverlayMessage(m.displayName + " had an error and was switched off (see the log)", false);
        }
        broken.clear();
    }

    public void preTick() {
        switchOffBroken();
        SlotSwap.tick(Minecraft.getInstance().player);
        Rotations.tick();
        each(m -> { if (m.released()) m.setEnabled(false); else m.onPreTick(); });
    }

    public void tick() {
        guard(Minecraft.getInstance());
        Cosmetics.sync();
        each(Module::onTick);
    }

    /** Pauses the combat modules while the server's ping of your own player is high, and every module while the staff blocks you. */
    private void guard(Minecraft mc) {
        var info = mc.player == null || mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getOnlinePlayer(mc.player.getUuid());
        boolean high = info != null && info.getPing() >= LAG_PING, block = Online.sanction() != null;
        if (high == lagging && block == blocked) return;
        boolean pinged = high != lagging;
        lagging = high;
        blocked = block;
        for (Module m : modules) {
            try {
                m.pause(block || high && m.category == Category.COMBAT);
            } catch (RuntimeException | LinkageError e) {
                crashed(m, e);
            }
        }
        if (mc.player != null && pinged && !block) mc.gui.setOverlayMessage(high ? "Ping " + info.getPing() + " ms: combat modules off" : "Ping under " + LAG_PING + " ms: combat modules back", false);
    }

    public void attacks(Entity target) { each(m -> m.onAttack(target)); }

    public void render3d() {
        long start = System.nanoTime();
        each(Module::onRender3d);
        Performance.measured(System.nanoTime() - start);
    }

    public void renderHud() {
        Canvas.hud(c -> {
            each(m -> m.onRenderHud(c));
            BlockNotice.draw(c);
        });
    }

    /** True when a module keeps the click from the block. */
    public boolean usesBlock(ItemStack held, HitResult hit) {
        boolean[] swallowed = {false};
        each(m -> swallowed[0] |= m.onUseBlock(held, hit));
        return swallowed[0];
    }

    /** True when a module keeps the packet from the game. */
    public boolean arrives(Packet<?> packet) {
        boolean[] swallowed = {false};
        each(m -> swallowed[0] |= m.onPacket(packet));
        return swallowed[0];
    }

    public void applied(Packet<?> packet) { each(m -> m.onPacketApplied(packet)); }

    /** What goes out in place of {@code packet}, null for nothing. */
    public Packet<?> sends(Packet<?> packet) {
        if (!Minecraft.getInstance().isOnSameThread()) return packet; // the answer to a ping comes from the network thread
        if (packet instanceof PlayerInteractEntityC2SPacket || packet instanceof PlayerUseC2SPacket || packet instanceof PlayerHandActionC2SPacket) Rotations.clicks();
        Packet<?>[] out = {packet};
        each(m -> { if (out[0] != null) out[0] = m.onSend(out[0]); });
        return out[0];
    }

    /** A key went down in the game: the binds of the modules and their extra keys. */
    public void pressed(int key) {
        boolean changed = false;
        for (Module m : modules) {
            boolean was = m.isEnabled();
            try {
                if (m.paused()) continue;
                if (m.bind.get() == key) m.onKeybind();
                for (Setting<?> s : m.settings) if (s instanceof KeybindSetting k && k.action != null && k.get() == key) k.action.run();
            } catch (RuntimeException | LinkageError e) {
                crashed(m, e);
            }
            changed |= was != m.isEnabled();
        }
        if (changed) ConfigManager.save();
    }

    public int activeCount() {
        int n = 0;
        for (Module m : modules) if (m.isEnabled()) n++;
        return n;
    }
}
