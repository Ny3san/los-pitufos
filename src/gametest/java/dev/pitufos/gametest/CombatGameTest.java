package dev.pitufos.gametest;

import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.misc.FastUse;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.ConfigManager;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.config.Lang;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ItemListSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import dev.pitufos.client.setting.Setting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Plays every combat technique against {@link Opponent} and checks what the server saw. Lines with RESULT are measurements. */
public final class CombatGameTest implements FabricClientGameTest {
    private static final int FLOOR = -60;
    private static final Vec3 START = new Vec3(0.5, FLOOR, 0.5);

    private final List<String> failures = new ArrayList<>();
    private final List<Integer> cartsLoaded = new ArrayList<>(), cartsGone = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private Opponent opponent;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv("DRAY_DIR") != null) return; // that run plays DrayicGameTest
        if (System.getenv().getOrDefault("PITUFOS_ONLY", "").startsWith("Donut")) return; // that one DonutGameTest
        this.context = context;
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> { if (entity instanceof MinecartTNT) cartsLoaded.add(level.getServer().getTickCount()); });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> { if (entity instanceof MinecartTNT) cartsGone.add(level.getServer().getTickCount()); });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            server = world.getServer();
            context.waitTicks(40);
            opponent = server.computeOnServer(s -> Opponent.join(s, "Opponent"));
            context.waitTicks(70); // players take no damage before their client has loaded
            String only = System.getenv().getOrDefault("PITUFOS_ONLY", "");
            run(only, "Core", this::core);
            run(only, "WTap", this::wTap);
            run(only, "STap", this::sTap);
            run(only, "JumpReset", this::jumpReset);
            run(only, "KbDisplacement", this::kbDisplacement);
            run(only, "AutoCobweb", this::autoCobweb);
            run(only, "InstaCart", this::instaCart);
            run(only, "XbowCart", this::xbowCart);
            run(only, "SafeCart", this::safeCart);
            run(only, "PearlAir", this::pearlAir);
            run(only, "SafeAnchor", this::safeAnchor);
            run(only, "DTap", this::dTap);
            run(only, "LungeSwap", this::lungeSwap);
            run(only, "PearlGrappling", this::pearlGrappling);
            run(only, "PearlCatch", this::pearlCatch);
            run(only, "QuickThrow", this::quickThrow);
            run(only, "AutoDrain", this::autoDrain);
            run(only, "AutoPot", this::autoPot);
            run(only, "AimAssist", this::aimAssist);
            run(only, "Triggerbot", this::triggerbot);
            run(only, "SilentAura", this::silentAura);
            run(only, "HitSelect", this::hitSelect);
            run(only, "HitSwap", this::hitSwap);
            run(only, "AutoMace", this::autoMace);
            run(only, "SpearReach", this::spearReach);
            run(only, "DoubleHand", this::doubleHand);
            run(only, "TotemPredict", this::totemPredict);
            run(only, "InstantCrossbow", this::instantCrossbow);
            run(only, "Potions", this::potions);
            run(only, "AntiFallDamage", this::antiFallDamage);
            run(only, "InventoryAxe", this::inventoryAxe);
            run(only, "Predictions", this::predictions);
            run(only, "AntiMisclick", this::antiMisclick);
            run(only, "OverTotem", this::overTotem);
            run(only, "OverTotemInventory", this::totemFromInventory);
            run(only, "AnchorMacro", this::anchorMacro);
            run(only, "AntiSuicide", this::antiSuicide);
            run(only, "Friends", this::friends);
            run(only, "FakeRole", this::fakeRole);
            run(only, "RoleSwitch", this::roleSwitch);
            run(only, "Profiles", this::profiles);
            run(only, "Account", this::account);
            run(only, "Visuals", this::visuals);
            run(only, "Views", this::views);
            run(only, "OwnHead", this::ownHead);
            run(only, "AutoMaceProtect", this::autoMaceProtect);
            run(only, "HighPing", this::highPing);
            run(only, "Looks", this::looks);
            run(only, "Knife", this::knife);
            run(only, "Cosmetics", this::cosmetics);
            run(only, "SkullCape", this::skullCape);
            run(only, "SantaHat", this::santaHat);
            run(only, "PixelSet", this::pixelSet);
            run(only, "HatSizes", this::hatSizes);
            run(only, "SharedCosmetics", this::sharedCosmetics);
            run(only, "OwnLooks", this::ownLooks);
            run(only, "Online", this::online);
            run(only, "ItemShader", this::itemShader);
            run(only, "Moves", this::moves);
            run(only, "Fly", this::fly);
            run(only, "Overlays", this::overlays);
            run(only, "Screen", this::screen);
            run(only, "Optimizer", this::optimizer);
            run(only, "AntiBot", this::antiBot);
            run(only, "Macros", this::macros);
            run(only, "Privacy", this::privacy);
            run(only, "Interruptions", this::interruptions);
            run(only, "Menu", this::menu);
            run(only, "MenuV2", this::menuV2);
            run(only, "MenuCosmetics", this::menuCosmetics);
            run(only, "EspWall", this::espWall);
            run(only, "Language", this::language);
            run(only, "RoleTab", this::roleTab);
            // <26.2 only>
            if (only.contains("Frames")) run(only, "Frames", this::frames); // measures, checks nothing
            if (only.contains("Crowd")) run(only, "Crowd", this::crowd); // measures, checks nothing
            // </26.2 only>
        }
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " failed:\n" + String.join("\n", failures));
        System.out.println("RESULT all passed");
    }

    private void run(String only, String name, Runnable test) {
        if (!only.isEmpty() && !List.of(only.split(",")).contains(name)) return;
        PacketOrder order = new PacketOrder();
        boolean menus = name.startsWith("Menu") || List.of("Language", "Profiles").contains(name); // they go through every module of the list
        try {
            if (!menus) client(mc -> { PitufosClient.modules().all().add(order); return null; });
            test.run();
            expect(order.late == 0, name + ": " + order.late + " slot changes after a click of the same tick (PacketOrderE)");
            expect(PitufosClient.modules().crashes == 0, name + ": a module threw, see the log");
            PitufosClient.modules().crashes = 0;
        } catch (Throwable t) {
            t.printStackTrace();
            expect(false, name + " threw " + t);
        } finally {
            client(mc -> { PitufosClient.modules().all().remove(order); return null; });
        }
    }

    /** Grim's PacketOrderE: counts slot changes between a click and the end of its tick. */
    private static final class PacketOrder extends Module {
        private boolean clicked;
        volatile int late;

        PacketOrder() { super("PacketOrder", "", dev.pitufos.client.module.Category.MISC, ""); }

        @Override public boolean isEnabled() { return true; } // reset() switches every module off

        @Override public net.minecraft.network.protocol.Packet<?> onSend(net.minecraft.network.protocol.Packet<?> packet) {
            String type = packet.getClass().getSimpleName();
            switch (type) {
                case "ServerboundUseItemPacket", "ServerboundUseItemOnPacket", "ServerboundInteractPacket", "ServerboundAttackPacket" -> clicked = true;
                case "ServerboundClientTickEndPacket" -> clicked = false;
                case "ServerboundSetCarriedItemPacket" -> { if (clicked) late++; }
                default -> { }
            }
            return packet;
        }
    }

    // ---- scenarios

    /** What every module relies on: an error in one stays there, and a key counts even if it is up again before the next tick. */
    private void core() {
        reset(START, 0, 0);
        var modules = PitufosClient.modules();
        for (int phase = 0; phase < 3; phase++) {
            int at = phase;
            Module broken = client(mc -> new Module("Broken", "", dev.pitufos.client.module.Category.MISC, "") {
                @Override public void onPreTick() { if (at == 0) throw new IllegalStateException("test: tick start"); }
                @Override public void onTick() { if (at == 1) throw new IllegalStateException("test: tick end"); }
                @Override public void onRender3d(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext ctx) {
                    if (at == 2) throw new IllegalStateException("test: frame");
                }
            });
            client(mc -> { modules.all().add(0, broken); broken.setEnabled(true); module("WTap").setEnabled(true); return null; });
            context.waitTicks(5);
            expect(!broken.isEnabled() && modules.crashes > 0, "Core: a module that throws stays on, phase " + phase);
            expect(module("WTap").isEnabled(), "Core: the other modules went off, phase " + phase);
            client(mc -> modules.all().remove(broken));
            modules.crashes = 0;
        }

        Module sprint = module("Toggle Sprint");
        client(mc -> { sprint.bind.set(GLFW.GLFW_KEY_G); return null; });
        context.waitTicks(2);
        for (int i = 1; i <= 2; i++) {
            context.getInput().holdKey(GLFW.GLFW_KEY_G);
            context.getInput().releaseKey(GLFW.GLFW_KEY_G);
            context.waitTicks(3);
            expect(sprint.isEnabled() == (i == 1), "Core: tap " + i + " of a bind, between two ticks, was lost");
        }
        context.getInput().holdKey(GLFW.GLFW_KEY_G);
        context.waitTicks(5);
        expect(sprint.isEnabled(), "Core: a held bind toggled more than once");
        context.getInput().releaseKey(GLFW.GLFW_KEY_G);
        client(mc -> { sprint.bind.set(-1); sprint.setEnabled(false); return null; });

        // Freecam flies with the player's keys; what the modules do to them is for the player only.
        client(mc -> { sprint.setEnabled(true); module("Freecam").setEnabled(true); return null; });
        context.getInput().holdKey(o -> o.keyUp);
        context.waitTicks(3);
        boolean boosted = client(mc -> ((net.minecraft.client.player.KeyboardInput) read(module("Freecam"), "controls")).keyPresses.sprint());
        expect(!boosted, "Core: ToggleSprint also boosts Freecam");
        context.getInput().releaseKey(o -> o.keyUp);
        client(mc -> { module("Freecam").setEnabled(false); sprint.setEnabled(false); return null; });
        for (boolean stop : new boolean[] {true, false}) {
            set("Freecam", "Stop When Hit", stop);
            client(mc -> { module("Freecam").setEnabled(true); return null; });
            context.waitTicks(3);
            server.runCommand("damage @a[name=!Opponent,limit=1] 1");
            context.waitTicks(4);
            expect(module("Freecam").isEnabled() != stop, "Core: Freecam after a hit, Stop When Hit " + stop);
            client(mc -> { module("Freecam").setEnabled(false); return null; });
            context.waitTicks(15);
        }
        set("Freecam", "Stop When Hit", true);

        Module held = module("Triggerbot");
        set("Triggerbot", "Bind Mode", "Hold");
        client(mc -> { held.bind.set(GLFW.GLFW_KEY_G); return null; });
        context.waitTicks(2);
        context.getInput().holdKey(GLFW.GLFW_KEY_G);
        context.waitTicks(3);
        var saved = client(mc -> { var json = new com.google.gson.JsonObject(); held.save(json); return json; });
        expect(held.isEnabled() && !saved.get("enabled").getAsBoolean(), "Core: Bind Mode Hold, on " + held.isEnabled() + ", saved as " + saved.get("enabled"));
        context.getInput().releaseKey(GLFW.GLFW_KEY_G);
        context.waitTicks(3);
        expect(!held.isEnabled(), "Core: Bind Mode Hold stays on after the key");
        client(mc -> { held.bind.set(-1); return null; });
    }

    /** Runs at the opponent, hits, and hits again 12 ticks later. Returns how many hits had the sprint knockback. */
    private long sprintHits(String module, StringBuilder keys, String... on) {
        reset(START.add(0, 0, -5), 0, 0);
        opponentAt(0.5, FLOOR, 2.5);
        if (module != null) {
            set(module, "Reaction", 0);
            set(module, "Hold Length", 100);
            for (String setting : on) set(module, setting, true);
            module(module).setEnabled(true);
        }
        context.getInput().holdKey(o -> o.keyUp);
        context.getInput().holdKey(o -> o.keySprint);
        approach();
        for (int hit = 0; hit < 2; hit++) {
            aim(new Vec3(0.5, FLOOR + 1.2, 2.5));
            context.getInput().holdKey(o -> o.keyAttack); // pressKey takes a tick of its own
            for (int i = 0; i < 12; i++) {
                context.waitTick();
                if (i == 0) context.getInput().releaseKey(o -> o.keyAttack);
                keys.append(this.<String>client(mc -> (mc.player.input.keyPresses.forward() ? "W" : "-") + (mc.player.input.keyPresses.backward() ? "S" : "-")
                    + (mc.player.isSprinting() ? "s " : "- ")));
            }
            keys.append("| ");
        }
        return server.computeOnServer(s -> opponent.pushes.stream().filter(p -> Math.abs(p.length() - 0.5) < 0.01).count());
    }

    private void wTap() {
        StringBuilder off = new StringBuilder(), on = new StringBuilder();
        long without = sprintHits(null, off), with = sprintHits("WTap", on);
        result("WTap off: sprint hits " + without + " of 2, keys " + off);
        result("WTap on:  sprint hits " + with + " of 2, keys " + on);
        expect(with == 2, "WTap: the second hit was no sprint hit");
        expect(on.toString().startsWith("--- --- W-"), "WTap: forward not released for exactly two ticks: " + on);
        // Nobody hits back here, and the hand is empty: with either setting W stays down.
        for (String setting : new String[] {"Only In Trades", "Weapon Only"}) {
            StringBuilder keys = new StringBuilder();
            sprintHits("WTap", keys, setting);
            result("WTap, " + setting + ": keys " + keys);
            expect(!keys.toString().contains("---"), "WTap, " + setting + ": forward released: " + keys);
        }
        StringBuilder charged = new StringBuilder();
        long hits = sprintHits("WTap", charged, "Only Charged");
        result("WTap, Only Charged: sprint hits " + hits + " of 2, keys " + charged);
        expect(hits == 2, "WTap, Only Charged: " + hits + " sprint hits of 2");
    }

    private void sTap() {
        StringBuilder off = new StringBuilder(), on = new StringBuilder();
        sprintHits(null, off);
        double without = client(mc -> mc.player.getZ());
        sprintHits("STap", on);
        result("STap on: keys " + on + " final z on " + client(mc -> mc.player.getZ()) + " off " + without);
        expect(on.toString().startsWith("-S") && on.toString().startsWith("-S", 4) && on.toString().startsWith("W-", 8), "STap: back not pressed for exactly two ticks: " + on);
    }

    private void jumpReset() {
        double[][] moved = new double[2][5];
        for (int running = 0; running < 2; running++) for (int delay = -1; delay < 4; delay++) {
            reset(START.add(0, 0, -6), 0, 0);
            opponentAt(0.5, FLOOR, 8.5);
            if (delay >= 0) {
                set("JumpReset", "Chance", 100);
                set("JumpReset", "Accuracy", 100);
                set("JumpReset", "Delay", delay * 50);
                module("JumpReset").setEnabled(true);
            }
            if (running == 1) {
                context.getInput().holdKey(o -> o.keyUp);
                context.getInput().holdKey(o -> o.keySprint);
            }
            context.waitTicks(10);
            double from = client(mc -> mc.player.getZ()), back = from, top = FLOOR;
            onServer(me -> opponent.attack(me));
            for (int i = 0; i < 14; i++) {
                context.waitTick();
                back = Math.min(back, client(mc -> mc.player.getZ()));
                top = Math.max(top, client(mc -> mc.player.getY()));
            }
            double end = client(mc -> mc.player.getZ());
            moved[running][delay + 1] = end - from;
            result(String.format("JumpReset %s, %s: pushed back %.2f, after 14 ticks at %+.2f, height %.2f", running == 1 ? "sprinting" : "standing",
                delay < 0 ? "off" : "delay " + delay * 50 + " ms", from - back, end - from, top - FLOOR));
        }
        expect(moved[1][1] > moved[1][0] + 0.2, "JumpReset: delay 0 did not reduce the knockback while sprinting");
    }

    private void kbDisplacement() {
        for (String side : new String[] {null, "Right", "Left", "Pull", "Smart", "Smart, hole left", "Smart, hole right"}) {
            reset(START.add(0, 0, -5), 0, 0);
            // Down into the void. The left one comes first, since without a choice the last side stays.
            boolean left = side != null && side.endsWith("hole left"), hole = left || side != null && side.endsWith("hole right");
            if (hole) server.runCommand(left ? "fill 2 -64 3 5 -61 7 air" : "fill -5 -64 3 -2 -61 7 air");
            opponentAt(0.5, FLOOR, 2.5);
            if (side != null) {
                set("KbDisplacement", "Direction", side.equals("Pull") ? "Right" : hole ? "Smart" : side);
                for (String end : new String[] {"Min Angle", "Max Angle"}) set("KbDisplacement", end, side.equals("Pull") ? 150 : 45);
                module("KbDisplacement").setEnabled(true);
            }
            context.getInput().holdKey(o -> o.keyUp);
            context.getInput().holdKey(o -> o.keySprint);
            approach();
            context.getInput().pressKey(o -> o.keyAttack);
            context.waitTicks(10); // the head turns first
            List<Vec3> pushes = server.computeOnServer(s -> List.copyOf(opponent.pushes));
            double yaw = pushes.stream().filter(p -> Math.abs(p.length() - 0.5) < 0.01).mapToDouble(p -> Math.toDegrees(Math.atan2(-p.x, p.z))).findFirst().orElse(Double.NaN);
            result("KbDisplacement " + side + ": sprint knockback yaw " + yaw + ", all " + pushes);
            // Smart on flat ground finds no ledge, so it keeps the default side (Right).
            double wanted = side == null ? 0 : side.equals("Pull") ? 150 : side.equals("Left") || left ? -45 : 45;
            expect(Math.abs(yaw - wanted) < 3, "KbDisplacement " + side + ": sprint knockback went to yaw " + yaw);
        }
    }

    private void autoCobweb() {
        for (double height : new double[] {0, 0.6, 1, 1.25}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            give(3, Items.COBWEB);
            opponentAt(0.5, FLOOR + height, 3.5);
            aim(new Vec3(0.5, FLOOR + height + 1, 3.5));
            set("AutoCobweb", "Mode", "At Feet");
            bind("AutoCobweb");
            context.waitTicks(8); // the head turns first
            result("AutoCobweb, opponent " + height + " above the ground: web " + isWeb(0, FLOOR, 3) + ", slot " + slot());
            expect(isWeb(0, FLOOR, 3), "AutoCobweb: no web, height " + height);
            expect(slot() == 0, "AutoCobweb: slot not restored");
        }
        // Runs past: the web has to be where the opponent is by then.
        for (int ticks = 6; ticks <= 9; ticks++) { // the server sends a position every second tick
            reset(START, 0, 0);
            give(3, Items.COBWEB);
            opponentAt(-2, FLOOR, 3.5);
            server.runOnServer(s -> opponent.walk = new Vec3(0.28, 0, 0));
            context.waitTicks(ticks);
            aim(shown());
            set("AutoCobweb", "Mode", "At Feet");
            bind("AutoCobweb");
            boolean caught = false;
            for (int i = 0; i < 10; i++) {
                context.waitTick();
                caught |= server.computeOnServer(s -> s.overworld().getBlockStates(opponent.getBoundingBox()).anyMatch(b -> b.is(Blocks.COBWEB)));
            }
            String webs = server.computeOnServer(s -> net.minecraft.core.BlockPos.betweenClosedStream(-6, -61, -1, 8, -58, 7)
                .filter(at -> s.overworld().getBlockState(at).is(Blocks.COBWEB)).map(at -> at.toShortString()).toList() + ", opponent at " + opponent.position());
            result("AutoCobweb, running opponent for " + ticks + " ticks, caught " + caught + ", webs " + webs + ", latency "
                + client(mc -> mc.player.connection.getPlayerInfo(mc.player.getUUID()).getLatency()) + ", shown at " + shown());
            expect(caught, "AutoCobweb: missed a running opponent");
        }

        reset(START, 0, 0);
        give(3, Items.COBWEB);
        opponentAt(0.5, FLOOR, 12.5);
        set("AutoCobweb", "Mode", "At Feet");
        bind("AutoCobweb");
        context.waitTicks(4);
        expect(server.computeOnServer(s -> me(s).getInventory().getItem(3).getCount()) == 1 && slot() == 0, "AutoCobweb: acted out of range");

        for (String run : new String[] {"Slot", "Original", "Off", "Silent"}) { // Manual: where the player looks
            reset(START, 0, 0);
            give(1, Items.DIAMOND_SWORD);
            give(3, Items.COBWEB);
            client(mc -> { mc.player.getInventory().setSelectedSlot(1); return null; });
            aim(new Vec3(0.5, FLOOR, 2.5));
            if (run.equals("Silent")) set("AutoCobweb", "Silent", true); else set("AutoCobweb", "Switch Back", run);
            set("AutoCobweb", "Switch Slot", 6);
            bind("AutoCobweb");
            context.waitTicks(5);
            int wanted = run.equals("Slot") ? 5 : run.equals("Off") ? 3 : 1;
            result("AutoCobweb, manual, " + run + ": web " + isWeb(0, FLOOR, 2) + ", slot " + slot());
            expect(isWeb(0, FLOOR, 2) && slot() == wanted, "AutoCobweb, manual, " + run + ": web " + isWeb(0, FLOOR, 2) + ", slot " + slot());
        }
        for (String run : new String[] {"standing", "only falling, standing", "only falling", "head trap"}) {
            reset(START, 0, 0);
            give(3, new ItemStack(Items.COBWEB, 16));
            opponentAt(0.5, run.equals("only falling") ? FLOOR + 6 : FLOOR, 2.5);
            set("AutoCobweb", "Mode", "Auto");
            set("AutoCobweb", "Only When Falling", run.startsWith("only"));
            set("AutoCobweb", "Head Trap", run.startsWith("head"));
            enable("AutoCobweb");
            if (run.equals("only falling")) server.runOnServer(s -> opponent.setNoGravity(false));
            context.waitTicks(25);
            int used = 16 - count(3);
            boolean feet = isWeb(0, FLOOR, 2), above = isWeb(0, FLOOR + 1, 2);
            result("AutoCobweb, auto, " + run + ": " + used + " webs, at the feet " + feet + ", at the head " + above + ", slot " + slot());
            expect(used == (run.endsWith(", standing") ? 0 : run.startsWith("head") ? 2 : 1) && feet == used > 0 && above == (used == 2) && slot() == 0, "AutoCobweb, auto, " + run + ": " + used + " webs");
        }
    }

    private void instaCart() {
        // draw, pitch
        int[][] flat = {{5, 25}, {8, 20}, {12, 15}, {20, 10}}, down = {{5, 60}, {8, 60}, {10, 65}}, up = {{6, 5}, {8, 5}, {10, 5}};
        cart("flat", flat, START, () -> opponentAt(0.5, FLOOR, 4.5));
        cart("downhill", down, START.add(0, 2, 0), () -> {
            server.runCommand("fill -2 -60 -2 2 -59 0 stone");
            opponentAt(0.5, FLOOR, 4.5);
        });
        cart("uphill", up, START, () -> {
            server.runCommand("fill -2 -60 2 2 -60 8 stone"); // one step up, then another
            server.runCommand("fill -2 -59 5 2 -59 8 stone");
            opponentAt(0.5, FLOOR + 2, 5.5);
        });
        // Aimed at the player, not at a spot for the cart: the module has to turn the shot.
        int[][] below = {{5, 32}, {10, 27}}, above = {{5, -5}, {10, -15}};
        cart("two blocks above", below, START.add(0, 2, 0), () -> {
            server.runCommand("fill -2 -60 -2 2 -59 0 stone");
            opponentAt(0.5, FLOOR, 5.5);
        });
        cart("two blocks below", above, START, () -> {
            server.runCommand("fill -2 -60 4 2 -59 9 stone");
            opponentAt(0.5, FLOOR + 2, 5.5);
        });
    }

    private void cart(String terrain, int[][] shots, Vec3 at, Runnable build) {
        int exploded = 0;
        for (int[] shot : shots) {
            reset(START, 0, 0);
            build.run();
            teleport(at, 0, shot[1]);
            give(0, enchanted(Items.BOW, Enchantments.FLAME, 1));
            give(1, Items.RAIL);
            give(2, Items.TNT_MINECART);
            give(9, Items.ARROW);
            module("InstaCart").setEnabled(true);
            context.waitTicks(5);
            server.runOnServer(s -> { cartsLoaded.clear(); cartsGone.clear(); });
            context.getInput().holdKeyFor(o -> o.keyUse, shot[0]);
            context.waitTicks(15);
            boolean blast = server.computeOnServer(s -> opponent.hits.stream().anyMatch(h -> h.source().contains("explosion")));
            String carts = server.computeOnServer(s -> cartsLoaded + " -> " + cartsGone);
            result("InstaCart " + terrain + ", draw " + shot[0] + ", pitch " + shot[1] + ": cart ticks " + carts + ", opponent hit by explosion " + blast
                + ", slot " + slot());
            if (blast) exploded++;
            expect(slot() == 0, "InstaCart: slot not restored");
        }
        expect(exploded > 0, "InstaCart " + terrain + ": no cart exploded");
    }

    private ItemStack loadedCrossbow() {
        ItemStack bow = new ItemStack(Items.CROSSBOW);
        bow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
            net.minecraft.world.item.component.ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        return bow;
    }

    private void xbowCart() {
        for (String run : new String[] {"flat, far", "flat, near", "beside a wall", "from above", "from below", "walking opponent", "no flint and steel"}) {
            reset(START, 0, 0);
            boolean above = run.equals("from above"), below = run.equals("from below"), lighter = !run.startsWith("no ");
            if (above) server.runCommand("fill -2 -60 -2 2 -59 0 stone");
            if (below) server.runCommand("fill -4 -60 3 4 -60 9 stone");
            if (run.equals("beside a wall")) server.runCommand("fill 1 -60 1 1 -58 8 stone");
            give(0, Items.DIAMOND_SWORD);
            give(1, loadedCrossbow());
            give(2, Items.RAIL);
            give(3, Items.TNT_MINECART);
            if (lighter) give(4, Items.FLINT_AND_STEEL);
            opponentAt(0.5, FLOOR + (below ? 1 : 0), run.equals("flat, near") ? 3 : 4.5);
            if (above) teleport(START.add(0, 2, 0), 0, 0);
            if (run.startsWith("walking")) {
                opponentAt(-1, FLOOR, 4.5);
                server.runOnServer(s -> opponent.walk = new Vec3(0.2, 0, 0));
                context.waitTicks(4);
            }
            aim(shown());
            context.waitTicks(2);
            bind("XbowCart");
            context.waitTicks(15);
            boolean blast = hits().stream().anyMatch(h -> h.source().contains("explosion"));
            boolean kept = server.computeOnServer(s -> me(s).getInventory().getItem(3).is(Items.TNT_MINECART));
            result("XbowCart, " + run + ": opponent hit by explosion " + blast + " " + hits() + ", cart kept " + kept + ", slot " + slot());
            expect(blast == lighter && kept != lighter, "XbowCart, " + run + ": explosion " + blast + ", cart kept " + kept);
            expect(slot() == 0, "XbowCart: slot not restored");
        }
    }

    /** The same carts with Safe Cart off and on: what the blast costs the player, and that it still hits the opponent. */
    private void safeCart() {
        // Bow: draw, pitch and distance of the opponent. The player aims at the opponent, Turn Shot does the rest.
        int covered = 0, shots = 0;
        for (int[] shot : new int[][] {{5, 25, 4}, {8, 20, 4}, {8, 5, 5}, {5, 60, 3}}) for (boolean on : new boolean[] {false, true}) {
            reset(START, 0, 0);
            server.runCommand("difficulty normal");
            opponentAt(0.5, FLOOR, shot[2] + 0.5);
            teleport(START, 0, shot[1]);
            give(0, enchanted(Items.BOW, Enchantments.FLAME, 1));
            give(1, Items.RAIL);
            give(2, Items.TNT_MINECART);
            give(3, new ItemStack(Items.OBSIDIAN, 8));
            give(9, Items.ARROW);
            module("SafeCart").setEnabled(on);
            module("InstaCart").setEnabled(true);
            context.waitTicks(5);
            context.getInput().holdKeyFor(o -> o.keyUse, shot[0]);
            context.waitTicks(20);
            boolean blast = hits().stream().anyMatch(h -> h.source().contains("explosion"));
            float lost = server.computeOnServer(s -> 1000 - me(s).getHealth());
            int used = 8 - count(3);
            result("SafeCart " + on + ", bow, draw " + shot[0] + ", pitch " + shot[1] + ": blast on the opponent " + blast + ", lost " + lost + ", blocks " + used + ", slot " + slot());
            if (on) {
                shots++;
                if (blast && used == 1) covered++;
                expect(lost <= 5 && slot() == 0, "SafeCart, bow, draw " + shot[0] + ": lost " + lost + ", slot " + slot());
            }
        }
        expect(covered >= shots - 1, "SafeCart, bow: only " + covered + " of " + shots + " covered carts exploded");

        for (String run : new String[] {"flat, far", "flat, near", "from above", "from below", "no block", "in the air"}) for (boolean on : new boolean[] {false, true}) {
            // From above and from below every block that covers the player also stops the arrow or stands in the fire.
            boolean refuses = on && !run.startsWith("flat");
            reset(START, 0, 0);
            server.runCommand("difficulty normal");
            if (run.equals("from above")) server.runCommand("fill -2 -60 -2 2 -59 0 stone");
            if (run.equals("from below")) server.runCommand("fill -4 -60 3 4 -60 9 stone");
            give(0, Items.DIAMOND_SWORD);
            give(1, loadedCrossbow());
            give(2, Items.RAIL);
            give(3, Items.TNT_MINECART);
            give(4, Items.FLINT_AND_STEEL);
            if (!run.startsWith("no")) give(5, new ItemStack(Items.COBBLESTONE, 8));
            opponentAt(0.5, FLOOR + (run.equals("from below") ? 1 : 0), run.equals("flat, near") ? 3 : 4.5);
            if (run.equals("from above")) teleport(START.add(0, 2, 0), 0, 0);
            aim(shown());
            context.waitTicks(2);
            module("SafeCart").setEnabled(on);
            if (run.equals("in the air")) {
                context.getInput().pressKey(o -> o.keyJump);
                context.getInput().holdKeyFor(o -> o.keyJump, 2);
            }
            long before = System.nanoTime();
            bind("XbowCart");
            context.waitTick();
            long took = (System.nanoTime() - before) / 1_000_000;
            context.waitTicks(25);
            boolean blast = hits().stream().anyMatch(h -> h.source().contains("explosion"));
            boolean kept = server.computeOnServer(s -> me(s).getInventory().getItem(3).is(Items.TNT_MINECART));
            float lost = server.computeOnServer(s -> 1000 - me(s).getHealth());
            int used = 8 - count(5);
            result("SafeCart " + on + ", crossbow, " + run + ": blast on the opponent " + blast + ", lost " + lost + ", blocks " + used + ", cart kept " + kept + ", slot " + slot() + ", first tick " + took + " ms");
            // Not the number of blocks: the blast breaks cobblestone and the player picks it up again.
            if (on) expect(refuses ? kept && !blast : blast && lost <= 5, "SafeCart, crossbow, " + run + ": blast " + blast + ", lost " + lost + ", blocks " + used);
            expect(slot() == 0, "SafeCart, crossbow, " + run + ": slot " + slot());
        }

        // By hand: the player's own cart gets a block, somebody else's only with Only Own off.
        for (String run : new String[] {"own", "own, off", "own, silent", "other", "other, only own off"}) {
            boolean on = !run.equals("own, off"), covers = on && !run.equals("other");
            reset(START, 0, 0);
            server.runCommand("difficulty normal");
            give(0, Items.DIAMOND_SWORD);
            give(2, Items.TNT_MINECART);
            give(5, new ItemStack(Items.OBSIDIAN, 8));
            opponentAt(12, FLOOR, 12);
            server.runCommand("setblock 0 -60 3 rail");
            aim(new Vec3(0.5, FLOOR + 0.05, 3.5));
            context.waitTicks(3);
            if (run.contains("off")) set("SafeCart", "Only Own", !run.startsWith("other"));
            if (run.endsWith("silent")) set("SafeCart", "Swap", "Silent");
            module("SafeCart").setEnabled(on);
            if (run.startsWith("own")) {
                client(mc -> { mc.player.getInventory().setSelectedSlot(2); return null; });
                context.waitTicks(2);
                context.getInput().pressKey(o -> o.keyUse);
                context.waitTick();
                client(mc -> { mc.player.getInventory().setSelectedSlot(0); return null; });
            } else server.runCommand("summon tnt_minecart 0.5 -59.9375 3.5");
            context.waitTicks(10);
            int used = 8 - count(5);
            if (run.equals("own")) context.takeScreenshot("safe-cart");
            server.runCommand("data merge entity @e[type=tnt_minecart,limit=1] {fuse:0}"); // damage only lights a fuse of random length
            context.waitTicks(5);
            float lost = server.computeOnServer(s -> 1000 - me(s).getHealth());
            result("SafeCart, by hand, " + run + ": blocks " + used + ", lost " + lost + ", slot " + slot());
            expect(used == (covers ? 1 : 0) && (covers ? lost <= 5 : lost > 5) && slot() == 0, "SafeCart, by hand, " + run + ": blocks " + used + ", lost " + lost + ", slot " + slot());
        }
    }

    private void dTap() {
        reset(START, 0, 90);
        give(0, Items.NETHERITE_SPEAR);
        give(1, Items.MACE);
        opponentAt(0.5, FLOOR, 0.5);
        module("DTap").setEnabled(true);
        teleport(START.add(0, 16, 0), 0, 90);
        context.getInput().holdKey(o -> o.keyUse);
        context.waitTicks(45);
        List<Opponent.Hit> hits = server.computeOnServer(s -> List.copyOf(opponent.hits));
        result("DTap: " + hits + ", slot " + slot());
        expect(hits.stream().anyMatch(h -> h.weapon().endsWith("spear")), "DTap: the spear did not hit");
        expect(hits.stream().anyMatch(h -> h.weapon().endsWith("mace") && h.hurt()), "DTap: no mace hit");
        expect(slot() == 0, "DTap: slot not restored");
    }

    private void lungeSwap() {
        // A charged sword: at once. Then the key is hammered, and the slot still goes back to the sword.
        reset(START, 0, 0);
        opponentAt(10.5, FLOOR, 0.5);
        give(0, Items.NETHERITE_SWORD);
        give(1, enchanted(Items.NETHERITE_SPEAR, Enchantments.LUNGE, 3));
        context.waitTicks(30);
        int first = -1, lunges = 0;
        double speed = 0;
        for (int i = 1; i <= 72; i++) {
            if (i % 3 == 1 && i <= 60) bind("LungeSwap");
            onServer(me -> me.getFoodData().setFoodLevel(20)); // a lunge costs its level in food
            context.waitTick();
            double now = client(mc -> mc.player.getDeltaMovement().z);
            if (now > speed + 0.2) {
                lunges++;
                if (first < 0) first = i;
            }
            speed = now;
        }
        result("LungeSwap, hammered for 60 ticks: first after " + first + " ticks, " + lunges + " lunges, slot " + slot());
        expect(first <= 3 && lunges >= 7 && slot() == 0, "LungeSwap: first after " + first + " ticks, " + lunges + " lunges");

        for (int lungeDelay : new int[] {-1, 0, 200, 800}) { // -1: without Fast Charge
            reset(START, 0, 0);
            opponentAt(10.5, FLOOR, 0.5);
            give(0, Items.NETHERITE_AXE);
            give(1, enchanted(Items.NETHERITE_SPEAR, Enchantments.LUNGE, 3));
            give(2, Items.STICK);
            context.waitTicks(30);
            set("LungeSwap", "Fast Charge", lungeDelay >= 0);
            set("LungeSwap", "Lunge Delay", Math.max(0, lungeDelay));
            aim(START.add(0, 1.62, 5));
            context.getInput().pressKey(o -> o.keyAttack); // an axe swing, so the charge starts over
            context.waitTick();
            bind("LungeSwap");
            int at = -1;
            for (int i = 1; i <= 40 && at < 0; i++) {
                context.waitTick();
                if (client(mc -> mc.player.getDeltaMovement().z > 0.3)) at = i;
            }
            context.waitTicks(3);
            result("LungeSwap, delay " + lungeDelay + ": lunge after " + at + " ticks, moved " + client(mc -> mc.player.getZ() - START.z) + ", slot " + slot());
            expect(at > 0, "LungeSwap: no lunge, delay " + lungeDelay);
            expect(slot() == 0, "LungeSwap: slot not restored");
            if (lungeDelay == 800) expect(at >= 16 && at <= 19, "LungeSwap: 800 ms took " + at + " ticks");
        }
    }

    private void pearlGrappling() {
        pearlFov();
        for (double height : new double[] {0, 0.01, 6, 12, 12.01}) { // 0.01 walks sideways, 6 stands on a pole too thin to land on, 12 falls, on even and odd ticks
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            give(1, Items.ENDER_PEARL);
            give(2, Items.MACE);
            if (height == 6) server.runCommand("setblock 0 -55 12 end_rod");
            opponentAt(0.5, FLOOR + height, 12.5);
            server.runOnServer(s -> {
                opponent.setNoGravity(false);
                if (height == 0.01) opponent.walk = new Vec3(0.2, 0, 0);
            });
            set("PearlGrappling", "Mace Hit", true);
            context.waitTicks(height == 12.01 ? 9 : 8);
            aim(shown());
            bind("PearlGrappling");
            String arrival = "none";
            for (int i = 1; i <= 50; i++) {
                Vec3 was = client(mc -> mc.player.position());
                context.waitTick();
                Vec3 now = client(mc -> mc.player.position());
                if (arrival.equals("none") && now.distanceTo(was) > 3) arrival = "tick " + i + ", relative to the opponent " + now.subtract(server.computeOnServer(s -> opponent.position()));
                aim(shown());
            }
            List<Opponent.Hit> hits = server.computeOnServer(s -> List.copyOf(opponent.hits));
            result("PearlGrappling, opponent " + height + " above the ground: arrival " + arrival + ", hits " + hits + ", slot " + slot());
            expect(!arrival.equals("none"), "PearlGrappling: no teleport, height " + height);
            expect(hits.stream().anyMatch(h -> h.source().equals("thrown")), "PearlGrappling: the pearl missed the opponent, height " + height);
            if (height == 6) expect(hits.stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt()), "PearlGrappling: no smash after the arrival");
            expect(slot() == 0, "PearlGrappling: slot not restored");
        }
    }

    private void throwables() {
        give(0, Items.DIAMOND_SWORD);
        give(1, new ItemStack(Items.ENDER_PEARL, 16));
        give(2, new ItemStack(Items.WIND_CHARGE, 16));
        give(3, Items.SPLASH_POTION);
    }

    private void pearlCatch() {
        int caught = 0, thrown = 0;
        for (int[] way : new int[][] {{90, 0, 0}, {90, 0, 0}, {90, 150, 0}, {90, 150, 0}, {90, 0, 1}, {70, 0, 0}, {60, 100, 0}, {60, 0, 1}, {45, 0, 0}, {45, 100, 0}}) { // angle, delay, walks
            double top = 0;
            int at = 0, tries = 0;
            // Minecraft spreads every throw at random: about 1 in 10 misses the pearl.
            while (top <= 5 && tries++ < 3) {
                top = 0;
                reset(START, 0, 20);
                throwables();
                set("PearlCatch", "Angle", way[0]);
                set("PearlCatch", "Wind Charge Delay", way[1]);
                set("PearlCatch", "Moving Delay", way[1]);
                if (way[2] == 1) context.getInput().holdKey(o -> o.keyUp);
                context.waitTicks(5);
                bind("PearlCatch");
                for (int i = 1; i <= 40; i++) {
                    context.waitTick();
                    double height = client(mc -> mc.player.getY()) - FLOOR;
                    if (height > top + 3) at = i;
                    top = Math.max(top, height);
                }
                context.getInput().releaseKey(o -> o.keyUp);
            }
            thrown++;
            if (top > 5) caught++;
            result("PearlCatch, angle " + way[0] + ", delay " + way[1] + ", walking " + way[2] + ": " + String.format(Locale.ROOT, "%.1f", top) + " blocks up after " + at + " ticks, try " + tries + ", slot " + slot());
            expect(slot() == 0, "PearlCatch: slot not restored");
        }
        expect(caught == thrown, "PearlCatch: caught " + caught + " of " + thrown);

        reset(START, 0, 0);
        throwables();
        server.runCommand("fill -3 -55 -3 3 -55 3 stone");
        context.waitTicks(5);
        bind("PearlCatch");
        context.waitTicks(10);
        expect(count(1) == 16 && count(2) == 16, "PearlCatch: threw under a ceiling");
    }

    private void quickThrow() {
        for (boolean on : new boolean[] {true, false}) {
            reset(START, 0, 0);
            throwables();
            client(mc -> { module("QuickThrow").setEnabled(on); return null; });
            for (String key : new String[] {"Pearl Key", "Wind Charge Key", "Potion Key"}) {
                client(mc -> {
                    ((dev.pitufos.client.setting.KeybindSetting) module("QuickThrow").settings.stream().filter(s -> s.name.equals(key)).findFirst().orElseThrow()).action.run();
                    return null;
                });
                context.waitTicks(5);
                expect(slot() == 0, "QuickThrow: slot not restored after " + key);
            }
            result("QuickThrow, on " + on + ": left " + count(1) + ", " + count(2) + ", " + count(3));
            expect(count(1) == (on ? 15 : 16) && count(2) == (on ? 15 : 16) && count(3) == (on ? 0 : 1), "QuickThrow, on " + on);
        }
    }

    private void autoDrain() {
        for (String run : new String[] {"water", "lava", "own water", "lava off", "water, empty hand", "water, silent aim", "water, silent swap", "water, no bucket"}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            give(1, run.endsWith("no bucket") ? Items.COBWEB : Items.BUCKET);
            if (run.endsWith("off")) set("AutoDrain", "Lava", false);
            set("AutoDrain", "Swap", run.endsWith("empty hand") ? "None" : run.endsWith("silent swap") ? "Silent" : "Normal");
            if (run.endsWith("silent aim")) set("AutoDrain", "Mode", "Silent Aim");
            aim(run.endsWith("silent aim") ? new Vec3(2.5, FLOOR + 1, -2.5) : new Vec3(0.5, FLOOR + 0.2, 2.5));
            enable("AutoDrain");
            if (run.equals("own water")) {
                give(2, Items.WATER_BUCKET);
                client(mc -> { mc.player.getInventory().setSelectedSlot(2); return null; });
                context.waitTicks(2);
                context.getInput().pressKey(o -> o.keyUse);
            } else server.runCommand("setblock 0 -60 2 " + (run.startsWith("lava") ? "lava" : "water"));
            context.waitTicks(12);
            boolean source = server.computeOnServer(s -> s.overworld().getFluidState(new BlockPos(0, FLOOR, 2)).isSource());
            String slots = server.computeOnServer(s -> me(s).getInventory().getItem(1) + ", " + me(s).getInventory().getItem(2));
            result("AutoDrain, " + run + ": source left " + source + ", buckets " + slots + ", slot " + slot());
            boolean drains = !run.startsWith("own") && !run.endsWith("off") && !run.endsWith("empty hand");
            if (run.endsWith("no bucket")) expect(isWeb(0, FLOOR, 2), "AutoDrain: no cobweb in the source");
            expect(source != drains && slot() == (run.startsWith("own") ? 2 : 0), "AutoDrain, " + run + ": source left " + source + ", slot " + slot());
        }
    }

    private void autoPot() {
        for (String run : new String[] {"standing", "running", "healthy", "one is not enough", "harming only"}) {
            reset(START, 0, -30);
            give(0, Items.DIAMOND_SWORD);
            boolean harming = run.startsWith("harming");
            for (int i = 1; i <= 3; i++) give(i, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.SPLASH_POTION,
                harming ? net.minecraft.world.item.alchemy.Potions.HARMING : net.minecraft.world.item.alchemy.Potions.STRONG_HEALING));
            float health = run.equals("healthy") ? 12 : run.startsWith("one") ? 1 : 6;
            onServer(me -> {
                me.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
                me.setHealth(20);
                me.getFoodData().setFoodLevel(10); // no regeneration
            });
            if (run.equals("running")) context.getInput().holdKey(o -> o.keyUp);
            context.waitTicks(5);
            enable("AutoPot");
            onServer(me -> me.setHealth(health));
            context.waitTicks(35);
            context.getInput().releaseKey(o -> o.keyUp);
            int left = count(1) + count(2) + count(3);
            float now = server.computeOnServer(s -> me(s).getHealth());
            result("AutoPot, " + run + ": from " + health + " to " + now + " health, " + left + " of 3 left, slot " + slot());
            int used = run.equals("healthy") || harming ? 0 : run.startsWith("one") ? 2 : 1;
            expect(left == 3 - used && (used == 0 || now > 10) && slot() == 0, "AutoPot, " + run + ": " + left + " left, health " + now);
        }
    }

    private void aimAssist() {
        for (String run : new String[] {"mouse still", "mouse moves", "module off", "no weapon", "outside FOV", "to the middle", "smooth", "wandering", "no mouse needed", "crystal", "pulled away"}) {
            reset(START, 0, 0);
            give(0, run.equals("no weapon") ? Items.STICK : Items.DIAMOND_SWORD);
            boolean crystal = run.equals("crystal");
            opponentAt(0.5, FLOOR, crystal ? 14 : 3.2);
            if (crystal) server.runCommand("summon end_crystal 0.5 -60 3.2");
            aim(crystal ? new Vec3(0.5, FLOOR + 1, 3.2) : shown());
            float off = run.equals("outside FOV") ? 80 : run.equals("pulled away") ? 0 : 30;
            client(mc -> { mc.player.setYRot(mc.player.getYRot() + off); return null; });
            if (run.equals("to the middle")) set("AimAssist", "Stop On Hitbox", false);
            if (run.equals("no weapon")) set("AimAssist", "Weapon Only", true);
            if (run.equals("smooth")) set("AimAssist", "Smoothen", true);
            if (run.equals("wandering")) set("AimAssist", "Aim Drift", 100);
            if (run.startsWith("no mouse")) set("AimAssist", "Only On Rotate", false);
            if (crystal) set("AimAssist", "Mode", "Crystals");
            if (!run.equals("module off")) enable("AimAssist");
            context.waitTicks(3);
            for (int i = 0; i < (run.equals("to the middle") ? 80 : 40); i++) { // towards the target, but too slow to reach it alone; then to and fro
                double at = client(mc -> (double) net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()));
                int by = run.equals("pulled away") ? 3 : at > 3 ? -3 : i % 2 == 0 ? 1 : -1;
                if (!run.equals("mouse still") && !run.startsWith("no mouse")) context.getInput().moveCursor(by, 0);
                context.waitTick();
            }
            double angle = client(mc -> (double) Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()))); // the opponent stands at yaw 0
            boolean on = client(mc -> mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult);
            result("AimAssist, " + run + ": " + String.format(Locale.ROOT, "%.1f", angle) + " degrees off the middle, crosshair on the player " + on);
            boolean helps = run.equals("mouse moves") || run.equals("to the middle") || run.equals("smooth") || run.equals("wandering") || run.startsWith("no mouse") || crystal;
            expect(on == helps && (helps || angle > (run.equals("pulled away") ? 15 : off - 20)) && (!run.equals("to the middle") || angle < 2), "AimAssist, " + run + ": " + angle);
        }
    }

    private int count(int slot) { return server.computeOnServer(s -> me(s).getInventory().getItem(slot).getCount()); }

    /** Many throws at a player who was launched and flies around above, some of them while running. The same throws every time. */
    private void pearlAir() {
        reset(START, 0, 0);
        set("PearlGrappling", "FOV", 180);
        Random random = new Random(7);
        int[] hit = new int[3], thrown = new int[3];
        for (int i = 0; i < 18; i++) {
            int kind = i % 3; // 0 flies freely, 1 also holds a movement key, 2 and the shooter runs
            double side = random.nextDouble(-6, 6), ahead = random.nextDouble(5, 13), up = random.nextDouble(0, 6);
            Vec3 launch = new Vec3(random.nextDouble(-0.5, 0.5), random.nextDouble(0.5, 1.4), random.nextDouble(-0.5, 0.5));
            double keys = random.nextDouble(Math.TAU);
            int wait = random.nextInt(7, 14); // right after a launch the client cannot know the way yet
            teleport(START, 0, 0);
            server.runOnServer(s -> {
                me(s).getInventory().setItem(1, new ItemStack(Items.ENDER_PEARL, 8));
                me(s).getCooldowns().removeCooldown(me(s).getCooldowns().getCooldownGroup(new ItemStack(Items.ENDER_PEARL)));
            });
            opponentAt(0.5 + side, FLOOR + up, 0.5 + ahead);
            server.runOnServer(s -> {
                opponent.hits.clear();
                opponent.setNoGravity(false);
                opponent.setDeltaMovement(launch);
                if (kind > 0) opponent.strafe = new Vec3(Math.cos(keys), 0, Math.sin(keys)).scale(0.0255);
            });
            if (kind == 2) context.getInput().holdKey(o -> o.keyRight);
            context.waitTicks(wait);
            aim(shown());
            bind("PearlGrappling");
            context.waitTicks(20);
            context.getInput().releaseKey(o -> o.keyRight);
            boolean ok = server.computeOnServer(s -> opponent.hits.stream().anyMatch(h -> h.source().equals("thrown")));
            thrown[kind]++;
            if (ok) hit[kind]++;
            else result(String.format(Locale.ROOT, "PearlAir %d kind %d missed: launch %s, wait %d, start (%.1f %.1f %.1f)", i, kind, launch, wait, side, up, ahead));
            server.runCommand("kill @e[type=ender_pearl]");
        }
        result("PearlAir: hits " + Arrays.toString(hit) + " of " + Arrays.toString(thrown));
        expect(Arrays.stream(hit).sum() >= 17, "PearlAir: hits " + Arrays.toString(hit));
    }

    /** Presses the bind while looking {@code off} degrees beside the opponent; true if a pearl left the hotbar. */
    private boolean pearlThrown(double off, int fov) {
        reset(START, 0, 0);
        give(1, Items.ENDER_PEARL);
        opponentAt(0.5, FLOOR, 15.5);
        set("PearlGrappling", "FOV", fov);
        aim(shown());
        client(mc -> { mc.player.setYRot(mc.player.getYRot() + (float) off); return null; });
        bind("PearlGrappling");
        context.waitTicks(20);
        return server.computeOnServer(s -> me(s).getInventory().getItem(1).isEmpty());
    }

    private void pearlFov() {
        boolean inside = pearlThrown(30, 45);
        boolean hit = server.computeOnServer(s -> opponent.hits.stream().anyMatch(h -> h.source().equals("thrown")));
        boolean outside = pearlThrown(30, 15);
        result("PearlGrappling, looking 30 degrees off: FOV 45 threw " + inside + " and hit " + hit + ", FOV 15 threw " + outside);
        expect(inside && hit && !outside, "PearlGrappling: FOV not respected");

        // Two players in the FOV: the one next to the crosshair, although the other one is nearer.
        reset(START, 0, 0);
        give(1, Items.ENDER_PEARL);
        opponentAt(0.5, FLOOR, 15.5);
        Opponent other = server.computeOnServer(s -> Opponent.join(s, "Other"));
        server.runOnServer(s -> { other.snapTo(5.5, FLOOR, 8.5, 180, 0); other.setNoGravity(true); });
        context.waitTicks(70);
        aim(new Vec3(1, FLOOR + 1, 15.5));
        bind("PearlGrappling");
        context.waitTicks(20);
        boolean right = server.computeOnServer(s -> opponent.hits.size() == 1 && other.hits.isEmpty());
        server.runOnServer(s -> s.getPlayerList().remove(other));
        context.waitTicks(3);
        result("PearlGrappling, two players: hit the one at the crosshair " + right);
        expect(right, "PearlGrappling: wrong player of two");
    }

    /** Covers used from a stack of 8 while a charged anchor stands three blocks away. */
    private int covers(int feet) {
        reset(START, 0, 0);
        opponentAt(10.5, FLOOR, 10.5);
        server.runCommand("difficulty normal");
        server.runCommand("setblock 0 " + feet + " 0 air");
        teleport(new Vec3(0.5, feet, 0.5), 0, 20);
        give(3, new ItemStack(Items.GLOWSTONE, 8));
        set("Safe Anchor", "Only Own", false);
        set("Safe Anchor", "Min Damage", 0);
        set("Safe Anchor", "Max Damage", 30);
        module("Safe Anchor").setEnabled(true);
        server.runCommand("setblock 0 -60 3 respawn_anchor[charges=1]");
        context.waitTicks(25);
        return 8 - server.computeOnServer(s -> me(s).getInventory().getItem(3).getCount());
    }

    private void safeAnchor() {
        int level = covers(FLOOR), below = covers(FLOOR - 1);
        result("SafeAnchor: covers on the anchor's level " + level + ", one layer below " + below);
        expect(level > 0 && below == 0, "SafeAnchor: covers on the level " + level + ", below " + below);
    }

    /** A Lunge spear, an axe that has just been swung, and a bind that waits. */
    private void waitingLunge() {
        reset(START, 0, 0);
        give(0, Items.NETHERITE_AXE);
        give(1, enchanted(Items.NETHERITE_SPEAR, Enchantments.LUNGE, 3));
        give(2, Items.STICK);
        set("LungeSwap", "Lunge Delay", 500);
        context.getInput().pressKey(o -> o.keyAttack);
        bind("LungeSwap");
        context.waitTicks(3);
    }

    private List<Opponent.Hit> hits() { return server.computeOnServer(s -> List.copyOf(opponent.hits)); }

    private void shieldUp() {
        server.runOnServer(s -> opponent.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD)));
        context.waitTicks(3); // the client has to know the item before its use, as with a real player
        server.runOnServer(s -> opponent.startUsingItem(InteractionHand.OFF_HAND));
        context.waitTicks(10);
    }

    private void triggerbot() {
        for (boolean shield : new boolean[] {false, true}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            opponentAt(0.5, FLOOR, 2.9);
            if (shield) shieldUp();
            aim(shown());
            context.waitTicks(20);
            triggerbotOn();
            context.waitTicks(45);
            List<Opponent.Hit> hits = hits();
            result("Triggerbot, shield " + shield + ": " + hits);
            if (shield) expect(hits.isEmpty(), "Triggerbot: hit a shield");
            else expect(hits.size() >= 3 && hits.stream().allMatch(Opponent.Hit::hurt), "Triggerbot: hits " + hits);
        }
        // A swing just emptied the charge, and the crosshair comes onto the opponent.
        reset(START, 0, 0);
        give(0, Items.DIAMOND_SWORD);
        opponentAt(0.5, FLOOR, 2.9);
        aim(shown().add(0, 6, 0));
        context.waitTicks(20);
        triggerbotOn();
        context.getInput().pressKey(o -> o.keyAttack);
        context.waitTicks(2);
        set("Triggerbot", "Cooldown", 0);
        aim(shown());
        int from = server.computeOnServer(s -> s.getTickCount());
        context.waitTicks(15);
        List<Opponent.Hit> first = hits();
        result("Triggerbot, empty charge: aimed at tick " + from + ", " + first);
        expect(!first.isEmpty() && first.getFirst().tick() - from <= 2, "Triggerbot: waited before the first hit");
        set("Triggerbot", "Cooldown", 100);
        server.runOnServer(s -> opponent.hits.clear());
        context.waitTicks(40);
        expect(hits().size() >= 2 && hits().stream().allMatch(h -> h.damage() > 6.9), "Triggerbot: Cooldown at 100 hit too early " + hits());
        // Together with the shield breaker, whichever way that is triggered.
        for (String mode : new String[] {"Automatic", "On Attack"}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            give(1, Items.DIAMOND_AXE);
            opponentAt(0.5, FLOOR, 1.7); // the blocked hit pushes them back, and they have to stay in reach
            server.runOnServer(s -> opponent.setNoGravity(false)); // comes back down after a hit
            shieldUp();
            aim(shown());
            context.waitTicks(20);
            set("AutoShieldBreaker", "Mode", mode);
            set("AutoShieldBreaker", "Hit Delay", 0);
            set("AutoShieldBreaker", "Swap Back Delay", 0);
            client(mc -> { module("AutoShieldBreaker").setEnabled(true); return null; });
            triggerbotOn();
            context.waitTicks(30);
            List<Opponent.Hit> hits = hits();
            result("Triggerbot with shield breaker, " + mode + ": " + hits + ", slot " + slot() + ", opponent " + server.computeOnServer(s -> opponent.position())
                + ", seen " + shown() + ", player " + client(mc -> mc.player.position() + " looks at " + mc.hitResult.getLocation() + " " + mc.hitResult.getType()));
            expect(!hits.isEmpty() && hits.getFirst().weapon().endsWith("axe"), "Triggerbot: the shield was not broken, " + mode);
            List<Opponent.Hit> after = hits.stream().filter(h -> h.weapon().endsWith("sword")).toList();
            expect(after.size() >= 2 && after.stream().allMatch(Opponent.Hit::hurt), "Triggerbot: hits after the shield " + after + ", " + mode);
            expect(slot() == 0, "Triggerbot: slot not restored, " + mode);
        }
        // Sprint jumps: only a hit that falls, is charged and does not sprint deals 1.5 times the 7 of the sword.
        for (int delay : new int[] {0, 100}) {
            reset(START.add(0, 0, -4), 0, 0);
            give(0, Items.DIAMOND_SWORD);
            opponentAt(0.5, FLOOR, 2.9);
            aim(shown());
            context.waitTicks(20);
            set("Triggerbot", "Delay", delay);
            set("Triggerbot", "Criticals Timing", true);
            triggerbotOn();
            for (var key : List.<java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping>>of(o -> o.keySprint, o -> o.keyUp, o -> o.keyJump))
                context.getInput().holdKey(key);
            for (int i = 0; i < 60; i++) {
                aim(shown());
                context.waitTick();
            }
            context.getInput().releaseKey(o -> o.keyJump);
            List<Opponent.Hit> hits = hits();
            long crits = hits.stream().filter(h -> h.damage() > 10).count();
            result("Triggerbot, crits, delay " + delay + ": " + crits + " of " + hits.size() + " hits, " + hits.stream().map(Opponent.Hit::damage).toList());
            expect(crits >= 2, "Triggerbot: " + crits + " crits with delay " + delay);
        }
        // The settings one by one: how many hits the opponent gets in 40 ticks.
        for (String run : new String[] {"Miss Chance", "Crit Only", "Players", "Weapon Only", "Weapon Only off", "Attack Invisibles", "Attack Invisibles off", "Require Left Click", "Pause In Screen",
                "Pause In Screen off", "Ignore Friends", "Ignore Friends off", "Custom Delay", "Sticky Target"}) {
            reset(START, 0, 0);
            boolean off = run.endsWith(" off");
            String name = off ? run.substring(0, run.length() - 4) : run;
            give(0, run.startsWith("Weapon") ? Items.STICK : Items.DIAMOND_SWORD);
            opponentAt(0.5, FLOOR, 2.9);
            if (run.startsWith("Attack")) server.runOnServer(s -> opponent.setInvisible(true));
            if (run.startsWith("Ignore")) client(mc -> Friends.addAndSave("Opponent"));
            aim(shown());
            context.waitTicks(20);
            if (name.equals("Miss Chance")) set("Triggerbot", name, 100);
            else set("Triggerbot", name, !off && !name.equals("Players"));
            if (name.equals("Custom Delay")) set("Triggerbot", "Custom Cooldown", 150);
            if (name.equals("Pause In Screen")) context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
            triggerbotOn();
            context.waitTicks(40);
            int hits = hits().size();
            client(mc -> { module("Triggerbot").setEnabled(false); if (mc.gui.screen() != null) mc.player.closeContainer(); return null; });
            if (run.startsWith("Ignore")) client(mc -> Friends.removeAndSave("Opponent"));
            server.runOnServer(s -> opponent.setInvisible(false));
            result("Triggerbot, " + run + ": " + hits + " hits");
            boolean some = run.equals("Attack Invisibles") || off && !run.startsWith("Attack") || run.equals("Sticky Target");
            expect(name.equals("Custom Delay") ? hits >= 12 && hits <= 14 : some ? hits >= 3 : hits == 0, "Triggerbot, " + run + ": " + hits + " hits");
        }
        // Crystals under the crosshair.
        for (String run : new String[] {"held", "sword", "Crystal Only off", "Crystals off", "in the air"}) {
            reset(START, 0, 0);
            give(0, run.equals("held") || run.startsWith("Crystals") || run.startsWith("in") ? Items.END_CRYSTAL : Items.DIAMOND_SWORD);
            if (run.startsWith("in")) server.runCommand("setblock 0 -60 0 cobweb");
            opponentAt(12, FLOOR, 12);
            server.runCommand("summon end_crystal 0.5 -60 3.0");
            aim(new Vec3(0.5, FLOOR + 1, 3));
            if (run.endsWith(" off")) set("Triggerbot", run.substring(0, run.length() - 4), false);
            if (run.startsWith("in")) teleport(START.add(0, 0.5, 0), 0, 20);
            context.waitTicks(5);
            boolean ground = client(mc -> mc.player.onGround());
            triggerbotOn();
            context.waitTicks(5);
            boolean broken = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.boss.enderdragon.EndCrystal.class,
                me(s).getBoundingBox().inflate(8)).isEmpty());
            result("Triggerbot, crystal, " + run + ": broken " + broken + ", on ground " + ground);
            expect(broken == (run.equals("held") || run.equals("Crystal Only off")), "Triggerbot, crystal, " + run + ": broken " + broken);
        }
    }

    /** The test runs server and client tick by tick, slower than real time: no lag to make up for. */
    private void triggerbotOn() {
        set("Triggerbot", "TPS Sync", false);
        client(mc -> { module("Triggerbot").setEnabled(true); return null; });
    }

    private void silentAura() {
        for (int fov : new int[] {120, 30}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            opponentAt(2.6, FLOOR, 1.3);
            set("SilentAura", "Target FOV", fov * 2);
            context.waitTicks(10);
            module("SilentAura").setEnabled(true);
            context.waitTicks(45);
            List<Opponent.Hit> hits = hits();
            float yaw = client(mc -> mc.player.getYRot());
            result("SilentAura, 70 degrees off, FOV " + fov + ": " + hits.size() + " hits, camera yaw " + yaw);
            expect(fov == 30 ? hits.isEmpty() : hits.size() >= 3, "SilentAura: " + hits.size() + " hits with FOV " + fov);
            expect(yaw == 0, "SilentAura: the camera moved");
        }
    }

    private void friends() {
        reset(START, 0, 0);
        give(0, Items.DIAMOND_SWORD);
        opponentAt(0.5, FLOOR, 2.9);
        aim(shown());
        context.waitTicks(5);
        middleClick();
        expect(client(mc -> Friends.has("Opponent")), "Friends: the shortcut did not add the player");
        client(mc -> { Friends.aliasAndSave(Friends.find("Opponent"), "Boss"); return null; });
        server.runCommand("say Opponent is here");
        client(mc -> { module("SilentAura").setEnabled(true); return null; });
        context.waitTicks(30);
        context.takeScreenshot("friend-nametag");
        expect(hits().isEmpty(), "Friends: SilentAura hit a friend");
        client(mc -> { module("PlayerESP").setEnabled(true); return null; });
        context.waitTicks(15);
        context.takeScreenshot("friend-esp");
        client(mc -> { module("PlayerESP").setEnabled(false); module("SilentAura").setEnabled(false); return null; });

        // The same shot that hits the opponent in the InstaCart scenario.
        teleport(START, 0, 25);
        opponentAt(0.5, FLOOR, 4.5);
        give(0, enchanted(Items.BOW, Enchantments.FLAME, 1));
        give(1, Items.RAIL);
        give(2, Items.TNT_MINECART);
        give(9, Items.ARROW);
        module("InstaCart").setEnabled(true);
        context.waitTicks(5);
        server.runOnServer(s -> cartsLoaded.clear());
        context.getInput().holdKeyFor(o -> o.keyUse, 5);
        context.waitTicks(15);
        expect(server.computeOnServer(s -> cartsLoaded.isEmpty()), "Friends: InstaCart placed a cart near a friend");
        client(mc -> { module("InstaCart").setEnabled(false); return null; });

        give(0, Items.DIAMOND_SWORD);
        opponentAt(0.5, FLOOR, 2.9);
        teleport(START, 0, 0);
        aim(shown());
        server.runOnServer(s -> opponent.hits.clear());
        client(mc -> { Friends.find("Opponent").on = false; module("SilentAura").setEnabled(true); return null; });
        context.waitTicks(30);
        int duel = hits().size();
        result("Friends: " + duel + " hits after switching the friend off");
        expect(duel > 0, "Friends: a friend switched off was still spared");
        client(mc -> { module("SilentAura").setEnabled(false); return null; });

        context.setScreen(ClickGuiScreen::new);
        context.getInput().setCursorPos(85, 374);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(15);
        context.takeScreenshot("menu-friends");
        context.setScreen(() -> null);
        aim(shown());
        context.waitTicks(5);
        middleClick();
        expect(client(mc -> Friends.find("Opponent") == null), "Friends: the shortcut did not remove the friend");
    }

    /** A server with ranks: the list, a click in both menus, every place that shows the name, the modules that change names too, and no packet. */
    private void roleTab() {
        reset(START, 0, 0);
        health(20, 20);
        String me = client(mc -> mc.getUser().getName());
        int scale = client(mc -> {
            int old = mc.options.guiScale().get();
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2);
            mc.resizeGui();
            return old;
        });
        String[][] teams = {
            {"AWARDS", "yellow", "Atlas", "Rubi"},
            {"MIDIA", "aqua", "Luna", "Nilo", "Solar"},
            {"2026", "white", "Frost", "Kira"},
            {"NATAL", "red", "Blaze", "Breno", "Caju", "Duna", "Flora", "Gelo", "Koda", "Nina", "Zeus"},
            {"BLACK", "dark_gray", "Ash", "Cairo", "Dark", "Obsidian", "Shade"},
            {"ELITE", "red", "Ares", "Bia", "Cobra", "Delta", "Eros", "Fenix", "Gaia", "Hydra", "Icaro", "Jade"},
            {"PLUS", "aqua", "Lago", "Mar", "Neon", "Onda"},
            {"VIP", "green", "Aloe", "Bambu", "Cacto", "Eco", "Folha", "Limo", "Menta", "Pinho", "Rana", "Sapo", "Trevo", "Zeca"},
            {"LITE", "yellow", "Aurora", "Brisa", "Cometa", "Dourado", "Estrela", "Flash", "Leo", "Raio", "Sol"},
            {"", "gray", "Opponent", "Theo", me, "Aiko", "Bela", "Caio", "Dan", "Emma", "Finn", "Gui", "Hugo", "Iris", "Joao",
                "Kai", "Lia", "Milo", "Noah", "Otto", "Pietro", "Ravi", "Sofia", "Tina", "Vini", "Yuri"}
        };
        var bots = new ArrayList<Opponent>();
        for (int i = 0; i < teams.length; i++) {
            String[] group = teams[i];
            String team = "tab" + i;
            server.runCommand("team add " + team);
            server.runCommand("team modify " + team + " color " + group[1]);
            if (!group[0].isEmpty()) server.runCommand("team modify " + team + " prefix {text:\"" + group[0] + " \",color:\"" + group[1] + "\",bold:true}");
            server.runOnServer(s -> {
                var board = s.getScoreboard();
                for (int j = 2; j < group.length; j++) {
                    String name = group[j];
                    if (!name.equals(me) && !name.equals("Opponent")) {
                        var bot = Opponent.join(s, name);
                        bots.add(bot);
                        bot.setPos(12 + j * 3, FLOOR, -12 - bots.size());
                    }
                    board.addPlayerToTeam(name, board.getPlayerTeam(team));
                }
            });
        }
        context.waitTicks(30);
        client(mc -> {
            mc.gui.hud.getChat().clearMessages(false);
            var tab = mc.gui.hud.getTabList();
            tab.setHeader(net.minecraft.network.chat.Component.literal("§b§lBauMC§r\n§cSEMI-ANARQUIA 2"));
            tab.setFooter(net.minecraft.network.chat.Component.literal("§6LOJA.BAUMC.NET\n§3DISCORD.BAUMC"));
            return null;
        });
        context.getInput().holdKey(o -> o.keyPlayerList);
        context.waitTicks(10);
        shot("role-tab-before");
        expect(tabName(me).equals(me), "initial tab name: " + tabName(me));
        text("FakeRole", "CustomRole", "");
        text("FakeRole", "SelectedRole", "MIDIA");
        set("FakeRole", "ApplyToTab", true);
        on("FakeRole", true);
        context.waitTicks(30);
        shot("role-tab-midia");
        client(mc -> {
            var tab = mc.gui.hud.getTabList();
            try {
                var method = tab.getClass().getDeclaredMethod("getPlayerInfos");
                method.setAccessible(true);
                var rows = (List<?>) method.invoke(tab);
                var names = rows.stream().map(row -> tab.getNameForDisplay((net.minecraft.client.multiplayer.PlayerInfo) row).getString()).toList();
                result("RoleTab " + names);
                expect(names.indexOf("MIDIA " + me) == names.indexOf("MIDIA Solar") + 1 && names.size() == 80 && names.indexOf("MIDIA " + me) == 5, "wrong group " + names);
                var mine = tab.getNameForDisplay(mc.getConnection().getPlayerInfo(me)).toFlatList();
                var sample = tab.getNameForDisplay(mc.getConnection().getPlayerInfo("Solar")).toFlatList();
                for (int pos : new int[]{0, -1}) {
                    var a = (pos == 0 ? mine.getFirst() : mine.getLast()).getStyle();
                    var b = (pos == 0 ? sample.getFirst() : sample.getLast()).getStyle();
                    result("RoleTab " + a + " reference " + b);
                    expect(a.getColor() != null && a.getColor().equals(b.getColor()) && a.getFont().equals(b.getFont())
                        && a.isBold() == b.isBold() && a.isItalic() == b.isItalic(), "role style mismatch");
                }
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            return null;
        });
        context.getInput().releaseKey(o -> o.keyPlayerList);
        on("FakeRole", false);
        text("FakeRole", "SelectedRole", "");
        server.runOnServer(s -> bots.forEach(bot -> s.getPlayerList().remove(bot)));
        for (int i = 0; i < teams.length; i++) server.runCommand("team remove tab" + i);
        client(mc -> {
            mc.gui.hud.getTabList().setHeader(null);
            mc.gui.hud.getTabList().setFooter(null);
            mc.options.guiScale().set(scale);
            mc.getWindow().setWindowed(854, 480);
            mc.resizeGui();
            return null;
        });
    }

    private void fakeRole() {
        reset(START, 0, 0);
        health(20, 20); // a thousand hearts cover the view
        String me = client(mc -> mc.getUser().getName());
        for (String command : new String[] {"team add t_vip", "team modify t_vip prefix {text:\"[VIP] \",color:\"green\"}", "team join t_vip " + me,
            "team add t_admin", "team modify t_admin prefix {text:\"[Admin] \",color:\"red\"}", "team join t_admin Opponent",
            "scoreboard objectives add info dummy \"Server\"", "scoreboard objectives setdisplay sidebar info",
            "scoreboard players set rank info 9", "scoreboard players display name rank info [{text:\"Rank: \"},{text:\"VIP\",color:\"green\"}]",
            "scoreboard players set coins info 8", "scoreboard players display name coins info \"Coins: 50\"", "scoreboard players set " + me + " info 7"})
            server.runCommand(command);
        server.runCommand("tellraw @a \"[Helper] Opponent: hello " + me + "\"");
        server.runCommand("tellraw @a \"[VIP] " + me + ": good evening\"");
        context.waitTicks(30);
        Module role = module("FakeRole");
        var sent = new java.util.TreeSet<String>();
        Module spy = client(mc -> new Module("Spy", "", dev.pitufos.client.module.Category.MISC, "") {
            @Override public net.minecraft.network.protocol.Packet<?> onSend(net.minecraft.network.protocol.Packet<?> packet) {
                sent.add(packet.getClass().getSimpleName());
                return packet;
            }
        });
        client(mc -> { PitufosClient.modules().all().add(spy); spy.setEnabled(true); return null; });
        context.waitTicks(60);
        var before = new java.util.TreeSet<>(sent);
        sent.clear();

        // off: the list is there already, a click on a role switches the module on
        for (boolean v2 : new boolean[] {false, true}) {
            client(mc -> { role.setEnabled(false); dev.pitufos.client.config.GuiSettings.V2.set(v2); return null; });
            context.setScreen(ClickGuiScreen::open);
            context.waitTicks(15);
            select("FakeRole");
            context.waitTicks(30);
            String list = roles();
            expect(list.equals("[Admin, Helper, VIP]") && picked().equals("Admin"), "FakeRole: listed " + list + ", took " + picked());
            clickRole(1);
            expect(role.isEnabled() && picked().equals("Helper"), "FakeRole: the click on Helper gave " + picked() + ", on " + role.isEnabled() + ", v2 " + v2);
            clickRole(0);
            expect(picked().equals("Admin"), "FakeRole: the click on Admin gave " + picked() + ", v2 " + v2);
            shot("fakerole-menu-" + (v2 ? "v2" : "classic"));
            context.setScreen(() -> null);
        }
        client(mc -> { dev.pitufos.client.config.GuiSettings.V2.set(false); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return null; });
        context.getInput().holdKey(o -> o.keyPlayerList);
        context.waitTicks(10);
        shot("fakerole-f5");
        expectRole("Admin", me, "[Admin] " + me);
        expect(sidebar().contains("Coins: 50"), "FakeRole: changed another line, " + sidebar());
        expect(chat().contains("[Helper] Opponent: hello [Admin] " + me), "FakeRole: chat " + chat());

        // the modules that change names as well
        on("Name Protect", true);
        context.waitTicks(3);
        shot("fakerole-nameprotect");
        expectRole("with Name Protect", me, "[Admin] You");
        set("Name Protect", "Others", "Same Label");
        context.waitTicks(3);
        String stranger = client(mc -> NameProtect.censor("Opponent"));
        set("Name Protect", "Exclude Friends", true);
        client(mc -> Friends.addAndSave("Opponent"));
        context.waitTicks(3);
        String friend = client(mc -> NameProtect.censor("Opponent"));
        client(mc -> { Friends.removeAndSave("Opponent"); return null; });
        context.waitTicks(3);
        String after = client(mc -> NameProtect.censor("Opponent"));
        expect(stranger.equals("Player") && friend.equals("Opponent") && after.equals("Player"),
            "Name Protect: Exclude Friends shows " + stranger + ", " + friend + ", " + after);
        set("Name Protect", "Exclude Friends", false);
        set("Name Protect", "Others", "Keep");
        on("Name Protect", false);
        client(mc -> { ((dev.pitufos.client.modules.visual.Disguise) module("Disguise")).alias.set("Fake Nick"); return null; });
        on("Disguise", true);
        client(mc -> { Friends.addAndSave("Opponent"); Friends.aliasAndSave(Friends.find("Opponent"), "Boss"); return null; });
        context.waitTicks(3);
        server.runCommand("tellraw @a \"[VIP] " + me + ": with another name\"");
        context.waitTicks(3);
        shot("fakerole-disguise");
        expect(chat().contains("[Admin] Fake Nick: with another name"), "FakeRole: chat with Disguise " + chat());
        expect(chat().contains("[Helper] Boss: hello"), "FakeRole: chat with a nickname " + chat());
        expect(tabName(me).equals("[Admin] Fake Nick") && tabName("Opponent").equals("[Admin] Boss"), "FakeRole: tab with Disguise " + tabName(me) + ", " + tabName("Opponent"));
        expect(tag().equals("[Admin] Fake Nick"), "FakeRole: name tag with Disguise " + tag());
        expect(sidebar().contains("[Admin] Fake Nick"), "FakeRole: sidebar with Disguise " + sidebar());
        // a head in the line: every part keeps its own click
        server.runCommand("tellraw @a [\"Winner: \",{object:\"player\",player:\"" + me + "\",click_event:{action:\"run_command\",command:\"/head\"}},{text:\"" + me
            + "\",click_event:{action:\"run_command\",command:\"/name\"}},{text:\" (Inventory)\",click_event:{action:\"run_command\",command:\"/inventory\"}}]");
        context.waitTicks(3);
        shot("disguise-head");
        String clicks = client(mc -> {
            var parts = new java.util.LinkedHashMap<String, StringBuilder>();
            ((net.minecraft.util.FormattedCharSequence) read(((List<?>) read(mc.gui.hud.getChat(), "trimmedMessages")).getFirst(), "content")).accept((at, style, letter) -> {
                String click = style.getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.RunCommand(String command) ? command : "none";
                parts.computeIfAbsent(click, c -> new StringBuilder()).appendCodePoint(letter);
                return true;
            });
            return parts.toString();
        });
        expect(clicks.equals("{none=Winner: , /head=\uFFFC, /name=[Admin] Fake Nick, /inventory= (Inventory)}"), "Disguise: clicks beside a head " + clicks);
        on("Disguise", false);
        client(mc -> { ((dev.pitufos.client.modules.visual.Disguise) module("Disguise")).alias.reset(); Friends.removeAndSave("Opponent"); return null; });

        // own text, new roles while it runs, single places, and off again
        text("FakeRole", "CustomRole", "King");
        server.runCommand("team modify t_admin prefix {text:\"[Moderador] \",color:\"blue\"}");
        context.waitTicks(40);
        shot("fakerole-custom");
        expectRole("custom", me, "King " + me);
        expect(roles().equals("[King, Moderador, Helper, VIP]"), "FakeRole: after the server changed " + roles());
        text("FakeRole", "CustomRole", "");
        for (String place : new String[] {"Chat", "Tab", "Scoreboard", "Nametag"}) set("FakeRole", "ApplyTo" + place, false);
        context.waitTicks(3);
        expect(tabName(me).equals("[VIP] " + me) && chat().contains("[VIP] " + me + ": good evening") && sidebar().isEmpty() && tag().equals("none"),
            "FakeRole: every place off, " + tabName(me) + ", " + tag() + ", " + sidebar() + ", " + chat());
        for (String place : new String[] {"Chat", "Tab", "Scoreboard", "Nametag"}) set("FakeRole", "ApplyTo" + place, true);
        context.waitTicks(3);
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
        expect(tag().equals("none"), "FakeRole: a name tag in first person, " + tag());
        on("FakeRole", false);
        context.waitTicks(3);
        expect(tabName(me).equals("[VIP] " + me) && chat().contains("[VIP] " + me + ": good evening"), "FakeRole: off, " + tabName(me) + ", " + chat());
        context.getInput().releaseKey(o -> o.keyPlayerList);
        context.waitTicks(20);

        client(mc -> PitufosClient.modules().all().remove(spy));
        result("FakeRole: packets before " + before + ", with it " + sent);
        sent.removeAll(before);
        expect(sent.isEmpty(), "FakeRole: sent " + sent);
        client(mc -> { role.resetSettings(); return null; });
        for (String command : new String[] {"scoreboard objectives remove info", "team remove t_vip", "team remove t_admin"}) server.runCommand(command);
        context.waitTicks(30);
        client(mc -> { mc.gui.hud.getChat().clearMessages(true); joinAgainRoles(role); return null; });
        expect(roles().equals("[Owner, Admin, Moderador, Helper, VIP, Membro]"), "FakeRole: without ranks on the server " + roles());
    }

    /** A proxy moves you: Start Configuration, a new login, and a backend that shows the role nowhere. */
    private void roleSwitch() {
        reset(START, 0, 0);
        String me = client(mc -> mc.getUser().getName());
        for (String command : new String[] {"team add t_vip", "team modify t_vip prefix {text:\"[VIP] \",color:\"green\"}", "team modify t_vip suffix \" *\"",
            "team modify t_vip collisionRule pushOwnTeam", "team join t_vip " + me, "team join t_vip Opponent",
            "team add t_midia", "team modify t_midia prefix {text:\"[MIDIA] \",color:\"light_purple\",bold:true}"}) server.runCommand(command);
        text("FakeRole", "SelectedRole", "MIDIA");
        on("FakeRole", true);
        context.waitTicks(40);
        expectSwitched("lobby", me, "[MIDIA] " + me + " *", "t_vip");
        expect(client(mc -> mc.player.isAlliedTo(mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElseThrow())), "RoleSwitch: the local team broke the allies");
        expect(client(mc -> mc.getConnection().getPlayerInfo("Opponent").getTeam().getName()).equals("t_vip"), "RoleSwitch: moved another player");

        // the server moves you between its teams, also inside a bundle: the game throws when it finds you in another one
        server.runOnServer(s -> {
            var board = s.getScoreboard();
            var leave = net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.createPlayerPacket(board.getPlayerTeam("t_vip"), me,
                net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.Action.REMOVE);
            player(s, me).connection.send(new net.minecraft.network.protocol.game.ClientboundBundlePacket(List.of(leave)));
        });
        context.waitTicks(5);
        expectSwitched("out of the team", me, "[MIDIA] " + me, "none");

        for (String command : new String[] {"team remove t_vip", "team remove t_midia"}) server.runCommand(command);
        context.waitTicks(5);
        for (int i = 0; i < 2; i++) {
            server.runOnServer(s -> player(s, me).connection.switchToConfig());
            context.waitFor(mc -> mc.level == null, 200);
            context.waitTicks(30); // the proxy takes its time
            server.runOnServer(s -> s.getConnection().getConnections().stream().map(net.minecraft.network.Connection::getPacketListener)
                .filter(net.minecraft.server.network.ServerConfigurationPacketListenerImpl.class::isInstance)
                .forEach(l -> ((net.minecraft.server.network.ServerConfigurationPacketListenerImpl) l).returnToWorld()));
            context.waitFor(mc -> mc.level != null && mc.player != null && mc.getConnection().getPlayerInfo(me) != null, 400);
            expectSwitched("first look at backend " + i, me, "[MIDIA] " + me, "none");
            context.waitTicks(80);
            expectSwitched("backend " + i, me, "[MIDIA] " + me, "none");
            expect(client(mc -> look(mc.gui.hud.getTabList().getNameForDisplay(mc.getConnection().getPlayerInfo(me)))).equals("FF55FF bold"),
                "RoleSwitch: the role lost its colour");
        }
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return null; });
        context.getInput().holdKey(o -> o.keyPlayerList);
        context.waitTicks(20);
        shot("roleswitch-f5");
        expect(tag().equals("[MIDIA] " + me), "RoleSwitch: name tag " + tag());
        context.getInput().releaseKey(o -> o.keyPlayerList);
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });

        // a display name of the server for your row, and off again
        server.runCommand("team add t_vip");
        server.runCommand("team join t_vip " + me);
        context.waitTicks(5);
        client(mc -> { mc.getConnection().getPlayerInfo(me).setTabListDisplayName(net.minecraft.network.chat.Component.literal("[VIP] " + me)); return null; });
        expectSwitched("display name", me, "[MIDIA] " + me, "t_vip");
        on("FakeRole", false);
        expect(tabName(me).equals("[VIP] " + me) && team(me).equals("t_vip") && client(mc -> mc.level.getScoreboard().getPlayerTeams().size()) == 1,
            "RoleSwitch: off, " + tabName(me) + ", " + team(me));
        server.runCommand("team remove t_vip");
        client(mc -> { mc.getConnection().getPlayerInfo(me).setTabListDisplayName(null); module("FakeRole").resetSettings(); return null; });
    }

    private static ServerPlayer player(MinecraftServer s, String name) {
        return s.getPlayerList().getPlayers().stream().filter(p -> p.getGameProfile().name().equals(name)).findFirst().orElseThrow();
    }

    /** The name in the tab list, the team of this client behind it, and the team of the server for everything else. */
    private void expectSwitched(String when, String me, String name, String given) {
        String shown = tabName(me) + ", local " + team(me) + ", server " + client(mc -> mc.player.getTeam() == null ? "none" : mc.player.getTeam().getName());
        result("RoleSwitch " + when + ": " + shown);
        expect(shown.equals(name + ", local " + (given.equals("none") ? "" : given) + " fake_role_" + me + ", server " + given), "RoleSwitch " + when + ": " + shown);
    }

    private String team(String player) {
        return client(mc -> { var team = mc.level.getScoreboard().getPlayersTeam(player); return team == null ? "none" : team.getName(); });
    }

    /** Colour and weight of the first letter of the role. */
    private static String look(net.minecraft.network.chat.Component name) {
        return name.toFlatList().stream().filter(c -> c.getString().startsWith("MIDIA")).map(c -> String.format("%06X", c.getStyle().getColor().getValue())
            + (c.getStyle().isBold() ? " bold" : "")).findFirst().orElse("none");
    }

    /** Forgets the roles read from the chat, as on another server. */
    private static void joinAgainRoles(Module role) {
        ((Map<?, ?>) read(role, "heard")).clear();
        try {
            var scan = role.getClass().getDeclaredMethod("scan");
            scan.setAccessible(true);
            scan.invoke(role);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void expectRole(String when, String me, String name) {
        String shown = "tab " + tabName(me) + ", tag " + tag() + ", sidebar " + sidebar() + ", chat " + chat();
        result("FakeRole " + when + ": " + shown);
        String only = name.substring(0, name.indexOf(' '));
        expect(tabName(me).equals(name) && tag().equals(name) && sidebar().contains(name) && sidebar().contains("Rank: " + only) && chat().contains(name + ": good evening"),
            "FakeRole " + when + ": " + shown);
    }

    /** What the menu lists. */
    private String roles() {
        return client(mc -> ((List<?>) read(module("FakeRole"), "listed")).stream().map(r -> (String) read(r, "name")).toList().toString());
    }

    private String picked() { return client(mc -> (String) read(read(module("FakeRole"), "role"), "name")); }

    /** Clicks a row of the list: the first thing below the fixed rows of the open module. */
    private void clickRole(int row) {
        int[] at = client(mc -> {
            int top = (int) read(mc.gui.screen(), "dY1"), left = (int) read(mc.gui.screen(), "dX1");
            for (Object hit : (List<?>) read(mc.gui.screen(), "hits")) {
                int y = (int) read(hit, "y1");
                if (y >= top && y <= top + 4 && (int) read(hit, "x1") >= left) return new int[] {(int) read(hit, "x1"), y};
            }
            throw new AssertionError("no list in the menu");
        });
        clickAt(at[0] + 30, at[1] + 24 + 21 * row + 9, 0);
    }

    private void text(String module, String setting, String value) {
        client(mc -> { ((dev.pitufos.client.setting.TextSetting) module(module).settings.stream().filter(s -> s.name.equals(setting)).findFirst().orElseThrow()).set(value); return null; });
    }

    private String tabName(String player) {
        return client(mc -> mc.gui.hud.getTabList().getNameForDisplay(mc.getConnection().getPlayerInfo(player)).getString());
    }

    /** The tag over your own head. */
    private String tag() {
        return client(mc -> {
            var tag = mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1).nameTag;
            return tag == null ? "none" : dev.pitufos.client.modules.misc.NameProtect.censor(tag).getString();
        });
    }

    /** The lines of the sidebar that FakeRole drew since its last change. */
    private String sidebar() {
        return client(mc -> ((Map<?, ?>) ((List<?>) read(module("FakeRole"), "drawn")).get(2)).values().stream()
            .map(line -> dev.pitufos.client.modules.misc.NameProtect.censor(module("Disguise").isEnabled()
                ? dev.pitufos.client.modules.visual.Disguise.rename((net.minecraft.network.chat.Component) line) : (net.minecraft.network.chat.Component) line).getString())
            .sorted().collect(java.util.stream.Collectors.joining(" / ")));
    }

    /** The chat as it is laid out. */
    private String chat() {
        return client(mc -> {
            var all = new StringBuilder();
            for (Object line : (List<?>) read(mc.gui.hud.getChat(), "trimmedMessages")) {
                ((net.minecraft.util.FormattedCharSequence) read(line, "content")).accept((at, style, letter) -> { all.appendCodePoint(letter); return true; });
                all.append(" / ");
            }
            return all.toString();
        });
    }

    private void profiles() {
        reset(START, 0, 0);
        set("SilentAura", "Target FOV", 50);
        client(mc -> { module("Triggerbot").setEnabled(true); return null; });
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(10);
        click(85, 302);
        saveAs("Crystal");
        expect(client(mc -> Profiles.active().equals("Crystal")), "Profiles: the menu did not save one");
        expect(client(mc -> Profiles.preview("Crystal").tags().equals("Crystal") && Profiles.preview("Crystal").description().equals("Test config")), "Profiles: description or tag not saved");
        click(804, 77);
        expect(client(mc -> fov() == 50), "Profiles: reset without asking");
        click(804, 77);
        expect(client(mc -> fov() != 50 && PitufosClient.modules().all().stream().noneMatch(Module::isEnabled)), "Profiles: reset left something");
        set("SilentAura", "Target FOV", 90);
        saveAs("Sword");
        context.takeScreenshot("menu-profiles");
        click(668, 271); // Load of Crystal, first of the list
        expect(client(mc -> Profiles.active().equals("Crystal") && fov() == 50 && module("Triggerbot").isEnabled()), "Profiles: Crystal was changed");
        // a change that is not saved survives a restart, but stays out of the file
        set("SilentAura", "Target FOV", 70);
        client(mc -> { ConfigManager.save(); Profiles.init(); return null; });
        expect(client(mc -> Profiles.active().equals("Crystal") && fov() == 70), "Profiles: lost at the next start");
        client(mc -> { joinAgain(); return null; });
        context.waitTicks(3);
        expect(client(mc -> Profiles.active().equals("Crystal")), "Profiles: joining a server dropped the chosen one");
        expect(client(mc -> Profiles.load("Crystal") && fov() == 50), "Profiles: saved without being asked");
        // the same for a profile the server picked: next start, leaving and coming back, until another one is loaded by hand
        String here = client(mc -> Profiles.address());
        joinWith(here);
        set("SilentAura", "Target FOV", 70);
        client(mc -> { ConfigManager.save(); Profiles.init(); return null; });
        expect(client(mc -> Profiles.active().equals("Default")), "Profiles: the server's profile is active before joining");
        joinWith(here);
        expect(client(mc -> Profiles.active().equals("Crystal") && fov() == 70), "Profiles: the server's profile lost its changes at the next start");
        set("SilentAura", "Target FOV", 80);
        joinWith("elsewhere.example");
        expect(client(mc -> Profiles.active().equals("Default") && fov() != 80), "Profiles: the server's profile stayed on another server");
        joinWith(here);
        expect(client(mc -> Profiles.active().equals("Crystal") && fov() == 80), "Profiles: the server's profile lost its changes after leaving");
        client(mc -> Profiles.load("Default"));
        joinWith(here);
        expect(client(mc -> Profiles.active().equals("Crystal") && fov() == 50), "Profiles: old changes came back after loading another one");
        client(mc -> Profiles.setServer("Crystal", "") && Profiles.load("Crystal"));
        saveAs("Sword"); // the name exists: only its card changes it
        context.takeScreenshot("menu-profiles-create");
        expect(client(mc -> Profiles.active().equals("Crystal")), "Profiles: create overwrote one");
        click(660, 117);
        click(700, 145);
        context.getInput().typeChars("sword");
        context.waitTicks(3);
        click(759, 271);
        click(713, 271);
        context.takeScreenshot("menu-profiles-edit");
        expect(client(mc -> Profiles.active().equals("Crystal")), "Profiles: overwrote without asking");
        click(713, 271);
        expect(client(mc -> Profiles.active().equals("Sword") && fov() == 50), "Profiles: did not overwrite");
        expect(client(mc -> Profiles.preview("Sword").description().equals("Test config")), "Profiles: the update lost the description");
        click(799, 145); // clears the search
        context.waitTicks(3);
        click(759, 271);
        click(774, 271);
        expect(client(mc -> Profiles.exists("Crystal")), "Profiles: deleted without asking");
        click(774, 271);
        expect(client(mc -> !Profiles.exists("Crystal")), "Profiles: not deleted");
        // older versions kept the tag in the index
        client(mc -> {
            Path index = FabricLoader.getInstance().getConfigDir().resolve("pitufosclient/profiles.json");
            try {
                var root = com.google.gson.JsonParser.parseString(Files.readString(index)).getAsJsonObject();
                root.getAsJsonObject("profiles").getAsJsonObject("Sword").addProperty("tag", "PvP");
                Files.writeString(index, root.toString());
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            Profiles.init();
            return null;
        });
        expect(client(mc -> Profiles.preview("Sword").tags().equals("PvP") && Profiles.preview("Sword").description().equals("Test config")), "Profiles: the tag of an older version is gone");
        client(mc -> { Profiles.delete("Sword"); module("Triggerbot").setEnabled(false); return null; });
        context.setScreen(() -> null);
        result("Profiles: saved, reset, loaded, overwritten and deleted");
    }

    /** Each Discord account has its own configs; the first one gets what was there before. */
    private void account() {
        Path accounts = FabricLoader.getInstance().getGameDir().resolve("pitufos-account"), configs = FabricLoader.getInstance().getConfigDir().resolve("pitufosclient");
        try (var old = Files.exists(accounts) ? Files.walk(accounts) : java.util.stream.Stream.<Path>empty()) {
            for (Path f : old.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(f); // an earlier run
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        set("SilentAura", "Target FOV", 50);
        expect(client(mc -> Profiles.save("Mine") && Profiles.link("1", "one") && Profiles.linked()), "Account: not linked");
        expect(client(mc -> Profiles.active().equals("Mine") && fov() == 50), "Account: the first one did not get the configs");
        set("SilentAura", "Target FOV", 60);
        expect(client(mc -> Profiles.link("2", "two") && !Profiles.exists("Mine") && fov() != 60), "Account: the second one sees the configs of the first");
        set("SilentAura", "Target FOV", 90);
        expect(client(mc -> Profiles.link("1", "one") && Profiles.active().equals("Mine") && fov() == 60), "Account: the first one lost its configs");
        expect(client(mc -> Profiles.link("2", "two") && fov() == 90), "Account: the second one lost its settings");
        expect(client(mc -> !Profiles.link("../3", "three") && Profiles.link("1", "one") && Profiles.load("Default") && Profiles.delete("Mine")), "Account: bad id taken");
        // Sync Discord: the Worker (a stand-in) hands over the account of the login in the browser
        var worker = worker();
        worker.createContext("/link", exchange -> {
            byte[] body = "{\"id\":\"2\",\"name\":\"from the browser\",\"avatar\":null}".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        String before = workerUrl("http://127.0.0.1:" + worker.getAddress().getPort());
        client(mc -> {
            try {
                var await = dev.pitufos.client.gui.DiscordAvatar.class.getDeclaredMethod("await", String.class);
                await.setAccessible(true);
                return await.invoke(null, "ab".repeat(32));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        for (int i = 0; i < 20 && !Profiles.discordName().equals("from the browser"); i++) rest(500);
        expect(Profiles.discord().equals("2") && fov() == 90, "Account: the login in the browser gave " + Profiles.discord() + " " + Profiles.discordName());
        workerUrl(before);
        worker.stop(0);
        // the next run starts without a link
        try {
            Files.delete(accounts.resolve("discord.json"));
            Files.delete(configs.resolve("linked"));
            Files.delete(configs.resolve("profiles/Mine.json"));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        result("Account: configs moved in, kept apart and came back");
    }

    private void saveAs(String name) {
        click(765, 117);
        click(700, 157);
        context.getInput().typeChars(name);
        click(700, 201);
        context.getInput().typeChars("Test config");
        click(663, 242); // the tag Crystal
        click(713, 296);
    }

    /** Joins again, with Crystal bound to this address. */
    private void joinWith(String address) {
        client(mc -> { Profiles.setServer("Crystal", address); joinAgain(); return null; });
        context.waitTicks(3);
    }

    /** The profiles take the connection for a new one. */
    private static void joinAgain() {
        try {
            var joined = Profiles.class.getDeclaredField("joined");
            joined.setAccessible(true);
            joined.set(null, null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private int fov() {
        return ((NumberSetting) module("SilentAura").settings.stream().filter(s -> s.name.equals("Target FOV")).findFirst().orElseThrow()).intValue();
    }

    private void click(int x, int y) {
        context.getInput().setCursorPos(x, y);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(10);
    }

    private void middleClick() {
        client(mc -> {
            try { // the test input sends clicks without their modifier keys
                var click = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onButton", long.class, net.minecraft.client.input.MouseButtonInfo.class, int.class);
                click.setAccessible(true);
                var button = new net.minecraft.client.input.MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_MIDDLE, GLFW.GLFW_MOD_SHIFT);
                click.invoke(mc.mouseHandler, mc.getWindow().handle(), button, GLFW.GLFW_PRESS);
                click.invoke(mc.mouseHandler, mc.getWindow().handle(), button, GLFW.GLFW_RELEASE);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            return null;
        });
        context.waitTicks(3);
    }

    private void hitSelect() {
        long[] wasted = new long[2];
        for (int on = 0; on < 2; on++) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            opponentAt(0.5, FLOOR, 2.9);
            aim(shown());
            set("HitSelect", "Only On Ground", false); // the opponent hangs in the air
            module("HitSelect").setEnabled(on == 1);
            for (int i = 0; i < 12; i++) {
                context.getInput().pressKey(o -> o.keyAttack);
                context.waitTicks(2);
            }
            List<Opponent.Hit> hits = hits();
            wasted[on] = hits.stream().filter(h -> !h.hurt()).count();
            result("HitSelect " + (on == 1) + ": " + hits.size() + " hits, " + wasted[on] + " wasted");
            expect(hits.stream().filter(Opponent.Hit::hurt).count() >= 3, "HitSelect: too few hits");
        }
        expect(wasted[0] > 0 && wasted[1] == 0, "HitSelect: wasted " + wasted[0] + " without, " + wasted[1] + " with it");
        // Skip Misses: a click past a near opponent costs no attack charge, one with nobody near stays as it is.
        for (String run : new String[] {"off", "near", "far"}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            opponentAt(0.5, FLOOR, run.equals("far") ? 9.5 : 3.5);
            aim(new Vec3(0.5, FLOOR + 30, 3));
            set("HitSelect", "Skip Misses", !run.equals("off"));
            enable("HitSelect");
            context.waitTicks(20);
            context.getInput().pressKey(o -> o.keyAttack);
            context.waitTicks(1);
            float charge = client(mc -> mc.player.getAttackStrengthScale(0));
            result("HitSelect, Skip Misses, " + run + ": attack charge " + charge);
            expect(charge == 1 == run.equals("near"), "HitSelect, Skip Misses, " + run + ": attack charge " + charge);
        }
        // Only On Ground: the one click waits until the opponent has landed.
        reset(START, 0, 0);
        give(0, Items.DIAMOND_SWORD);
        opponentAt(0.5, FLOOR + 0.4, 2.4);
        server.runOnServer(s -> opponent.setOnGround(false)); // it does not move, so it would keep the old answer
        aim(shown());
        enable("HitSelect");
        context.waitTicks(3);
        result("HitSelect: the client sees the opponent on the ground: " + client(mc -> mc.level.getEntity(opponent.getId()).onGround()));
        context.getInput().pressKey(o -> o.keyAttack);
        context.waitTicks(3);
        int early = hits().size();
        server.runOnServer(s -> opponent.setNoGravity(false));
        context.waitTicks(9);
        result("HitSelect, opponent in the air: " + early + " hits, after the landing " + hits().size());
        expect(early == 0 && hits().size() == 1, "HitSelect: " + early + " hits in the air, " + hits().size() + " after the landing");
    }

    private void hitSwap() {
        reset(START, 0, 0);
        give(0, Items.DIAMOND_SWORD);
        give(1, enchanted(Items.MACE, Enchantments.BREACH, 4));
        opponentAt(0.5, FLOOR, 2.9);
        aim(shown());
        context.waitTicks(20);
        module("HitSwap").setEnabled(true);
        context.getInput().pressKey(o -> o.keyAttack);
        context.waitTicks(4);
        result("HitSwap, breach: " + hits() + ", slot " + slot());
        expect(hits().size() == 1 && hits().getFirst().weapon().endsWith("mace") && slot() == 0, "HitSwap: no breach hit");

        for (boolean on : new boolean[] {true, false}) { // Swap Hit: from a totem to the sword
            reset(START, 0, 0);
            give(0, Items.TOTEM_OF_UNDYING);
            give(4, Items.DIAMOND_SWORD);
            opponentAt(0.5, FLOOR, 2.9);
            aim(shown());
            set("HitSwap", "Sword Swap", on);
            enable("HitSwap");
            context.getInput().pressKey(o -> o.keyAttack);
            context.waitTicks(6);
            result("HitSwap, sword swap " + on + ": " + hits() + ", slot " + slot());
            expect(hits().size() == 1 && hits().getFirst().weapon().endsWith(on ? "sword" : "undying") && slot() == 0, "HitSwap, sword swap " + on + ": " + hits());
        }

        for (boolean slam : new boolean[] {false, true}) {
            reset(START, 0, 90);
            give(0, Items.DIAMOND_SWORD);
            give(1, enchanted(Items.MACE, Enchantments.DENSITY, 5));
            give(2, Items.DIAMOND_AXE);
            opponentAt(0.5, FLOOR, 0.5);
            set("HitSwap", "Stun Slam", slam);
            module("HitSwap").setEnabled(true);
            if (slam) { // beside a shield, falling in front of it
                opponentAt(0.5, FLOOR, 2.4);
                shieldUp();
            }
            teleport(START.add(0, 7, 0), 0, 90);
            for (int i = 0; i < 30 && client(mc -> mc.player.getY()) > FLOOR + 2.9; i++) context.waitTick();
            aim(shown());
            context.getInput().pressKey(o -> o.keyAttack);
            context.waitTicks(5);
            result("HitSwap, falling, stun slam " + slam + ": " + hits() + ", slot " + slot());
            expect(hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt()), "HitSwap: no smash, stun slam " + slam);
            expect(slot() == 0, "HitSwap: slot not restored");
        }
    }

    private void autoMace() {
        reset(START, 0, 0);
        give(1, Items.MACE);
        opponentAt(1.6, FLOOR, 1.6);
        module("AutoMace").setEnabled(true);
        teleport(START.add(0, 12, 0), 0, 0);
        context.waitTicks(45);
        long smashes = hits().stream().filter(h -> h.source().equals("mace_smash") && h.hurt()).count();
        result("AutoMace, silent aim: " + hits() + ", slot " + slot());
        expect(smashes >= 1, "AutoMace: no smash");

        // The Density mace, not the first one: 5 levels add about as much again as the fall itself.
        reset(START, 0, 0);
        give(1, enchanted(Items.MACE, Enchantments.BREACH, 4));
        give(2, enchanted(Items.MACE, Enchantments.DENSITY, 5));
        opponentAt(1.6, FLOOR, 1.6);
        smashFrom(12);
        result("AutoMace, two maces: " + hits() + ", slot " + slot());
        expect(hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.damage() > 45), "AutoMace: not the Density mace " + hits());

        // Breach Check: after a short fall the Breach mace against netherite, the Density one against bare skin.
        for (boolean armored : new boolean[] {true, false}) {
            reset(START, 0, 0);
            give(1, enchanted(Items.MACE, Enchantments.BREACH, 4));
            give(2, enchanted(Items.MACE, Enchantments.DENSITY, 5));
            if (armored) server.runOnServer(s -> {
                opponent.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
                opponent.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
                opponent.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
                opponent.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            });
            opponentAt(1.6, FLOOR, 1.6);
            smashFrom(5);
            int breachUsed = server.computeOnServer(s -> me(s).getInventory().getItem(1).getDamageValue()), densityUsed = server.computeOnServer(s -> me(s).getInventory().getItem(2).getDamageValue());
            result("AutoMace, short fall, armored " + armored + ": Breach mace used " + breachUsed + ", Density mace used " + densityUsed + ", " + hits());
            expect(armored ? breachUsed > 0 && densityUsed == 0 : densityUsed > 0 && breachUsed == 0, "AutoMace: Breach Check used the wrong mace, armored " + armored);
        }

        // Without Stun Slam a raised shield is left alone.
        reset(START, 0, 0);
        give(1, Items.MACE);
        give(2, Items.DIAMOND_AXE);
        opponentAt(0.5, FLOOR, 2.4);
        shieldUp();
        set("AutoMace", "Stun Slam", false);
        smashFrom(8);
        result("AutoMace, shield without Stun Slam: " + hits());
        expect(hits().isEmpty(), "AutoMace: hit a shield without Stun Slam " + hits());

        // A dive with an elytra: the chestplate goes on, then the smash.
        reset(START, 0, 90);
        give(1, Items.MACE);
        give(4, Items.DIAMOND_CHESTPLATE);
        onServer(me -> me.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA)));
        opponentAt(0.5, FLOOR, 1.5);
        teleport(START.add(0, 19, 0), 0, 90);
        enable("AutoMace");
        context.waitTicks(3);
        context.getInput().holdKey(o -> o.keyJump);
        context.waitTicks(2);
        context.getInput().releaseKey(o -> o.keyJump);
        boolean glided = client(mc -> mc.player.isFallFlying());
        for (int i = 0; i < 45; i++) {
            context.waitTick();
            glided |= client(mc -> mc.player.isFallFlying());
        }
        boolean armored = server.computeOnServer(s -> me(s).getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE));
        result("AutoMace, elytra: glided " + glided + ", chestplate on " + armored + ", slot " + slot() + ", " + hits());
        expect(glided && armored && slot() == 0 && hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt()), "AutoMace, elytra: glided " + glided + ", chestplate " + armored + ", " + hits());

        // A raised shield: the axe first, then the smash. The faster the fall, the fewer ticks in reach.
        int broken = 0, smashed = 0;
        for (int height : new int[] {7, 8, 9, 10, 12, 14}) {
            reset(START, 0, 0);
            give(1, Items.MACE);
            give(2, Items.DIAMOND_AXE);
            opponentAt(0.5, FLOOR, 2.4);
            shieldUp();
            smashFrom(height);
            boolean axe = hits().stream().anyMatch(h -> h.weapon().endsWith("axe")), smash = hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt());
            result("AutoMace, shield, from " + height + " blocks: shield broken " + axe + ", smash " + smash + ", slot " + slot());
            expect(slot() == 0, "AutoMace, shield, from " + height + " blocks: slot " + slot());
            if (axe) broken++;
            if (smash) smashed++;
        }
        expect(broken == 6 && smashed >= 3, "AutoMace: broke " + broken + " of 6 shields and smashed " + smashed);

        // Someone nearer, but under a roof: the smash goes to the player in sight.
        reset(START, 0, 0);
        give(1, Items.MACE);
        server.runCommand("fill -1 -60 -1 1 -57 1 stone hollow");
        opponentAt(2.6, FLOOR + 3, 0.5);
        Opponent hidden = server.computeOnServer(s -> Opponent.join(s, "Other"));
        server.runOnServer(s -> hidden.snapTo(0.5, FLOOR + 1, 0.5, 180, 0));
        context.waitTicks(10);
        smashFrom(14);
        server.runOnServer(s -> s.getPlayerList().remove(hidden));
        result("AutoMace, someone under a roof: " + hits());
        expect(hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt()), "AutoMace: aimed at a player behind a wall");
    }

    /** Four blocks to the side: out of reach for a mace, in reach for a spear that is in hand when the tick begins. */
    private void spearReach() {
        for (boolean spear : new boolean[] {false, true}) for (boolean shield : new boolean[] {false, true}) {
            reset(START, 0, 0);
            give(1, Items.MACE);
            give(2, Items.IRON_SPEAR);
            give(3, Items.DIAMOND_AXE);
            opponentAt(0.5, FLOOR, 0.5 + (shield ? 3.8 : 4.3)); // half a body closer
            if (shield) shieldUp();
            set("AutoMace", "Spear Reach", spear);
            smashFrom(10);
            boolean axe = hits().stream().anyMatch(h -> h.weapon().endsWith("axe")), smash = hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt());
            result("AutoMace, 4 blocks away, Spear Reach " + spear + ", shield " + shield + ": axe " + axe + ", smash " + smash + ", slot " + slot() + ", " + hits());
            expect(slot() == 0, "AutoMace, Spear Reach " + spear + ": slot " + slot());
            expect(spear ? smash && axe == shield : hits().isEmpty(), "AutoMace, Spear Reach " + spear + ", shield " + shield + ": " + hits());
        }
        // right below, where the spear itself does not reach
        reset(START, 0, 0);
        give(1, Items.MACE);
        give(2, Items.IRON_SPEAR);
        opponentAt(0.5, FLOOR, 1.5);
        set("AutoMace", "Spear Reach", true);
        smashFrom(12);
        result("AutoMace, Spear Reach, right below: " + hits() + ", slot " + slot());
        expect(slot() == 0 && hits().stream().anyMatch(h -> h.source().equals("mace_smash") && h.hurt()), "AutoMace, Spear Reach: no smash right below");
    }

    private void smashFrom(int height) {
        client(mc -> { module("AutoMace").setEnabled(true); return null; });
        teleport(START.add(0, height, 0), 0, 0);
        context.waitTicks(45);
    }

    private void enable(String name) { client(mc -> { module(name).setEnabled(true); return null; }); }

    private long blasts() { return hits().stream().filter(h -> h.source().contains("explosion") || h.source().contains("espawn")).count(); }

    private void doubleHand() {
        for (String run : new String[] {"crystal", "far crystal", "obsidian, enemy with crystals", "obsidian, enemy without", "charged anchor", "empty anchor", "crystal, right click held"}) {
            reset(START, 0, 0);
            server.runCommand("difficulty normal");
            give(0, Items.DIAMOND_SWORD);
            give(3, Items.TOTEM_OF_UNDYING);
            onServer(me -> {
                me.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
                me.setHealth(20);
                me.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            });
            opponentAt(0.5, FLOOR, 5);
            boolean held = run.endsWith("held");
            enable("DoubleHand");
            if (held) context.getInput().holdKey(o -> o.keyUse);
            if (run.startsWith("obsidian")) server.runCommand("setblock 2 -61 2 obsidian");
            if (run.endsWith("with crystals")) server.runOnServer(s -> opponent.getInventory().setItem(opponent.getInventory().getSelectedSlot(), new ItemStack(Items.END_CRYSTAL)));
            if (run.startsWith("crystal")) server.runCommand("summon end_crystal 2.5 -60 2.5");
            if (run.startsWith("far")) server.runCommand("summon end_crystal 9.5 -60 9.5");
            if (run.endsWith("anchor")) server.runCommand("setblock 2 -60 1 respawn_anchor[charges=" + (run.startsWith("charged") ? 1 : 0) + "]");
            context.waitTicks(5);
            int during = slot();
            context.getInput().releaseKey(o -> o.keyUse);
            server.runCommand("kill @e[type=end_crystal]");
            server.runCommand("fill -3 -60 -3 3 -59 3 air");
            server.runOnServer(s -> opponent.getInventory().clearContent());
            context.waitTicks(6);
            boolean danger = run.equals("crystal") || run.endsWith("with crystals") || run.startsWith("charged");
            result("DoubleHand, " + run + ": slot " + during + ", then " + slot());
            expect(during == (danger ? 3 : 0) && slot() == 0, "DoubleHand, " + run + ": slot " + during + ", then " + slot());
        }
    }

    private boolean inSlot(int slot, Item item) { return server.computeOnServer(s -> me(s).getInventory().getItem(slot).is(item)); }

    private void health(float max, float now) {
        onServer(me -> {
            me.getAttribute(Attributes.MAX_HEALTH).setBaseValue(max);
            me.setHealth(now);
            me.getFoodData().setFoodLevel(10); // no regeneration
        });
    }

    private void totemPredict() {
        for (String run : new String[] {"stock", "stock while walking", "danger only", "falling mace", "falling mace, offhand empty", "deadly fall", "weak hit near", "deadly hit near"}) {
            reset(START, 0, 0);
            health(20, run.equals("deadly hit near") ? 4 : 20);
            boolean stored = run.startsWith("stock") || run.equals("danger only"), mace = run.startsWith("falling"), hit = run.endsWith("near");
            give(0, Items.DIAMOND_SWORD);
            give(8, Items.STICK);
            give(stored ? 20 : 8, Items.TOTEM_OF_UNDYING);
            if (run.equals("falling mace")) onServer(me -> me.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING)));
            opponentAt(0.5, FLOOR, hit ? 2.5 : 12);
            if (hit) server.runOnServer(s -> opponent.getInventory().setItem(opponent.getInventory().getSelectedSlot(), new ItemStack(Items.IRON_SWORD)));
            set("TotemPredict", "Stock Early", !run.equals("danger only"));
            if (run.endsWith("walking")) context.getInput().holdKey(o -> o.keyUp);
            context.waitTicks(3);
            enable("TotemPredict");
            if (mace) {
                opponentAt(0.5, FLOOR + 14, 1.7);
                server.runOnServer(s -> opponent.setNoGravity(false));
            }
            if (run.equals("deadly fall")) teleport(START.add(0, 30, 0), 0, 0);
            boolean held = false;
            for (int i = 0; i < (stored ? 6 : 60); i++) {
                context.waitTick();
                held |= slot() == 8;
            }
            boolean kept = inSlot(8, Items.TOTEM_OF_UNDYING), alive = server.computeOnServer(s -> me(s).isAlive());
            result("TotemPredict, " + run + ": held " + held + ", in slot 9 " + kept + ", now slot " + slot() + ", alive " + alive);
            expect(held == (mace || run.startsWith("deadly")) && alive && (run.equals("deadly hit near") || slot() == 0), "TotemPredict, " + run + ": held " + held + ", slot " + slot() + ", alive " + alive);
            if (stored) expect(kept == run.equals("stock"), "TotemPredict, " + run + ": slot 9 " + kept);
        }
    }

    private void instantCrossbow() {
        for (String run : new String[] {"hotbar", "inventory", "inventory, pressed again", "not loaded"}) {
            reset(START, 0, -80);
            ItemStack bow = run.startsWith("not") ? new ItemStack(Items.CROSSBOW) : loadedCrossbow();
            int at = run.startsWith("inventory") ? 20 : 4;
            give(0, Items.DIAMOND_SWORD);
            give(at, bow);
            context.waitTicks(3);
            bind("InstantCrossbow");
            context.waitTicks(4);
            boolean out = server.computeOnServer(s -> me(s).getMainHandItem().is(Items.CROSSBOW));
            if (run.endsWith("again")) bind("InstantCrossbow"); else context.getInput().pressKey(o -> o.keyUse);
            context.waitTicks(6);
            boolean back = slot() == 0 && inSlot(0, Items.DIAMOND_SWORD) && inSlot(at, Items.CROSSBOW);
            int arrows = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, me(s).getBoundingBox().inflate(60)).size());
            result("InstantCrossbow, " + run + ": out " + out + ", back " + back + ", arrows " + arrows);
            expect(out == !run.startsWith("not") && back && arrows == (run.equals("hotbar") || run.equals("inventory") ? 1 : 0), "InstantCrossbow, " + run + ": out " + out + ", back " + back + ", arrows " + arrows);
        }
    }

    private void potions() {
        for (String run : new String[] {"inventory", "hotbar", "no mace"}) {
            reset(START, 0, 0);
            onServer(me -> me.removeAllEffects());
            int at = run.equals("hotbar") ? 3 : 20;
            give(0, Items.DIAMOND_SWORD);
            if (!run.startsWith("no")) give(1, Items.MACE);
            give(at, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.STRONG_STRENGTH));
            give(at + 1, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.STRONG_SWIFTNESS));
            context.waitTicks(3);
            enable("MacePot");
            context.waitTicks(50);
            boolean both = server.computeOnServer(s -> me(s).hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH) && me(s).hasEffect(net.minecraft.world.effect.MobEffects.SPEED));
            boolean sword = slot() == 0 && inSlot(0, Items.DIAMOND_SWORD);
            result("MacePot, " + run + ": both effects " + both + ", sword back " + sword);
            expect(both == !run.startsWith("no") && sword, "MacePot, " + run + ": both effects " + both + ", sword back " + sword);
        }
        reset(START, 0, 0);
        onServer(me -> me.removeAllEffects());
        give(0, Items.DIAMOND_SWORD);
        for (int i = 9; i < 19; i++) give(i, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.SPLASH_POTION,
            i == 9 ? net.minecraft.world.item.alchemy.Potions.SWIFTNESS : net.minecraft.world.item.alchemy.Potions.STRONG_HEALING));
        enable("AutoPotRefill");
        context.waitTicks(10);
        long closed = potionsInHotbar();
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(24);
        long open = potionsInHotbar();
        client(mc -> { mc.player.closeContainer(); return null; });
        context.waitTicks(3);
        result("AutoPotRefill: " + closed + " potions with the inventory closed, " + open + " after 24 ticks open");
        expect(closed == 0 && open == 8 && inSlot(0, Items.DIAMOND_SWORD) && inSlot(9, Items.SPLASH_POTION), "AutoPotRefill: " + closed + " closed, " + open + " open");
    }

    private long potionsInHotbar() {
        return server.computeOnServer(s -> java.util.stream.IntStream.range(0, 9).filter(i -> me(s).getInventory().getItem(i).is(Items.SPLASH_POTION)).count());
    }

    private void antiFallDamage() {
        for (int height : new int[] {3, 6, 9, 15, 20, 28, 40, 60}) for (boolean on : height == 9 ? new boolean[] {false, true} : new boolean[] {true}) {
            reset(START, 0, -30);
            give(0, Items.DIAMOND_SWORD);
            give(5, new ItemStack(Items.WIND_CHARGE, 16));
            health(1000, 1000);
            if (on) enable("AntiFallDamage");
            teleport(START.add(0, height, 0), 0, -30);
            context.waitTicks(100);
            float lost = server.computeOnServer(s -> 1000 - me(s).getHealth());
            int used = server.computeOnServer(s -> 16 - me(s).getInventory().getItem(5).getCount());
            result("AntiFallDamage, " + height + " blocks, " + (on ? "on" : "off") + ": lost " + lost + ", " + used + " charges, slot " + slot());
            expect((on ? lost == 0 && (height > 3 ? used == 1 || height == 60 && used == 2 : used == 0) : lost > 0) && slot() == 0, "AntiFallDamage, " + height + " blocks, " + (on ? "on" : "off") + ": lost " + lost + ", " + used + " charges");
        }
    }

    /** Pictures only: the flight of a falling enemy with a mace, and the three arrows of a Multishot crossbow. */
    private void predictions() {
        reset(START, 0, -15);
        enable("MacePrediction");
        server.runOnServer(s -> opponent.getInventory().setItem(opponent.getInventory().getSelectedSlot(), new ItemStack(Items.MACE)));
        opponentAt(3, FLOOR + 12, 9);
        server.runOnServer(s -> { opponent.setNoGravity(false); opponent.setDeltaMovement(-0.3, 0, -0.2); });
        context.waitTicks(11);
        context.takeScreenshot("mace-prediction");
        reset(START, 0, -5);
        ItemStack bow = new ItemStack(Items.CROSSBOW);
        bow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.ofNonEmpty(
            List.of(new ItemStack(Items.ARROW), new ItemStack(Items.ARROW), new ItemStack(Items.ARROW))));
        give(0, bow);
        client(mc -> { module("Trajectories").setEnabled(true); return null; });
        context.waitTicks(5);
        context.takeScreenshot("multishot");
    }

    /** Shield Breaker without an axe in the hotbar. */
    private void inventoryAxe() {
        reset(START, 0, 0);
        give(0, Items.DIAMOND_SWORD);
        give(20, Items.DIAMOND_AXE);
        opponentAt(0.5, FLOOR, 2.4);
        shieldUp();
        aim(shown());
        enable("AutoShieldBreaker");
        context.waitTicks(16);
        boolean axe = hits().stream().anyMatch(h -> h.weapon().endsWith("axe")), back = inSlot(0, Items.DIAMOND_SWORD) && inSlot(20, Items.DIAMOND_AXE);
        result("AutoShieldBreaker, axe in the inventory: hit " + axe + ", back " + back);
        expect(axe && back, "AutoShieldBreaker, axe in the inventory: hit " + axe + ", back " + back);

        // The delays, tick by tick, and Silent Aim at a player beside the crosshair.
        for (String run : new String[] {"defaults", "silent aim", "silent aim, narrow"}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            give(1, Items.DIAMOND_AXE);
            opponentAt(run.equals("defaults") ? 0.5 : 2.4, FLOOR, run.equals("defaults") ? 2.4 : 1.2);
            shieldUp();
            if (run.equals("defaults")) aim(shown());
            set("AutoShieldBreaker", "Silent Aim", run.startsWith("silent"));
            set("AutoShieldBreaker", "Facing", false);
            if (run.endsWith("narrow")) set("AutoShieldBreaker", "Max Yaw", 30);
            enable("AutoShieldBreaker");
            int out = -1, hit = -1, home = -1;
            for (int i = 0; i < 16; i++) {
                context.waitTick();
                if (out < 0 && slot() == 1) out = i;
                if (hit < 0 && !hits().isEmpty()) hit = i;
                if (hit >= 0 && home < 0 && slot() == 0) home = i;
            }
            float yaw = client(mc -> mc.player.getYRot());
            result("AutoShieldBreaker, " + run + ": axe out in tick " + out + ", hit in " + hit + ", back in " + home + ", camera yaw " + yaw);
            if (run.endsWith("narrow")) expect(out < 0 && hit < 0, "AutoShieldBreaker: turned farther than Max Yaw");
            else expect(hit - out >= 2 && hit - out <= 4 && home - hit >= 3 && home - hit <= 5 && Math.abs(yaw) < 5, "AutoShieldBreaker, " + run + ": " + out + ", " + hit + ", " + home);
        }
    }

    private void antiMisclick() {
        for (boolean on : new boolean[] {false, true}) {
            reset(START, 0, 0);
            client(mc -> { module("AntiMisclick").setEnabled(on); return null; });
            give(0, Items.DIAMOND_SWORD);
            give(1, new ItemStack(Items.GLOWSTONE, 8));
            give(2, Items.BREAD);
            server.runCommand("setblock 0 -60 2 ender_chest");
            aim(new Vec3(0.5, FLOOR + 0.5, 2.5));
            context.waitTicks(3);
            boolean sword = opens(), bread = false;
            client(mc -> { mc.player.getInventory().setSelectedSlot(2); return null; });
            if (on) bread = opens();
            client(mc -> { mc.player.getInventory().setSelectedSlot(1); return null; });
            server.runCommand("setblock 0 -60 2 respawn_anchor");
            context.waitTicks(3);
            for (int i = 0; i < 3; i++) {
                context.getInput().pressKey(o -> o.keyUse);
                context.waitTicks(6);
            }
            int charges = server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(0, FLOOR, 2)).getValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE));
            server.runCommand("setblock 0 -60 2 air");
            aim(new Vec3(0.5, FLOOR, 2.5));
            context.waitTicks(3);
            context.getInput().pressKey(o -> o.keyUse);
            context.waitTicks(4);
            boolean loose = server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(0, FLOOR, 2)).is(Blocks.GLOWSTONE));
            result("AntiMisclick " + on + ": chest opens with sword " + sword + ", with bread " + bread + ", charges " + charges + ", loose glowstone " + loose);
            expect(on ? !sword && bread && charges == 1 && !loose : sword && charges == 3 && loose, "AntiMisclick " + on);

            reset(START, 0, 0);
            client(mc -> { module("AntiMisclick").setEnabled(on); return null; });
            give(0, Items.DIAMOND_SWORD);
            give(1, new ItemStack(Items.FIREWORK_ROCKET, 8));
            opponentAt(0.5, FLOOR, 2.4);
            shieldUp();
            aim(shown());
            context.getInput().pressKey(o -> o.keyAttack);
            context.waitTicks(3);
            int blocked = hits().size();
            opponentAt(12, FLOOR, 12);
            client(mc -> { mc.player.getInventory().setSelectedSlot(1); return null; });
            aim(new Vec3(0.5, FLOOR, 2.5));
            context.getInput().pressKey(o -> o.keyUse);
            context.waitTicks(5);
            int rockets = count(1);
            result("AntiMisclick " + on + ": sword hits on a shield " + blocked + ", rockets left " + rockets);
            expect(blocked == (on ? 0 : 1) && rockets == (on ? 8 : 7), "AntiMisclick " + on + ": shield hits " + blocked + ", rockets " + rockets);
        }
    }

    /** A right click opens a screen, which is closed again. */
    private boolean opens() {
        context.getInput().pressKey(o -> o.keyUse);
        context.waitTicks(5);
        boolean open = client(mc -> mc.gui.screen() != null);
        client(mc -> { if (open) mc.player.closeContainer(); return null; });
        context.waitTicks(3);
        return open;
    }

    /** The totem breaks: the next one comes from the hotbar, and every slot is the old one again. */
    private void overTotem() {
        for (String run : new String[] {"alone", "single totem", "off"}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            if (!run.startsWith("single")) give(3, Items.TOTEM_OF_UNDYING);
            onServer(me -> me.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING)));
            opponentAt(0.5, FLOOR, 5.5);
            set("Over Totem", "Hotbar Refill", !run.equals("off"));
            client(mc -> { module("Over Totem").setEnabled(true); return null; });
            context.waitTicks(10);
            server.runCommand("damage @a[name=!Opponent,limit=1] 5000 minecraft:generic");
            int took = 0;
            while (took < 40 && !server.computeOnServer(s -> me(s).getOffhandItem().is(Items.TOTEM_OF_UNDYING) && me(s).getInventory().getItem(3).isEmpty())) {
                context.waitTick();
                took++;
            }
            context.waitTicks(5);
            boolean moved = server.computeOnServer(s -> me(s).getOffhandItem().is(Items.TOTEM_OF_UNDYING));
            boolean alive = server.computeOnServer(s -> me(s).isAlive());
            result("OverTotem, " + run + ": moved " + moved + " after " + took + " ticks, slot " + slot() + ", alive " + alive);
            boolean expected = !run.startsWith("single") && !run.equals("off");
            expect(moved == expected && slot() == 0 && alive, "OverTotem, " + run + ": moved " + moved + ", slot " + slot() + ", alive " + alive);
        }
    }

    /** Inventory Refill: with the inventory open the totem goes to the offhand by itself, with it closed it stays. */
    private void totemFromInventory() {
        for (boolean open : new boolean[] {true, false}) {
            reset(START, 0, 0);
            give(20, Items.TOTEM_OF_UNDYING);
            set("Over Totem", "Inventory Refill", true);
            enable("Over Totem");
            if (open) context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
            context.waitTicks(10);
            boolean moved = server.computeOnServer(s -> me(s).getOffhandItem().is(Items.TOTEM_OF_UNDYING) && me(s).getInventory().getItem(20).isEmpty());
            context.setScreen(() -> null);
            result("OverTotem, Inventory Refill, open " + open + ": moved " + moved);
            expect(moved == open, "OverTotem, Inventory Refill, open " + open + ": moved " + moved);
        }
    }

    /** From 300 ms on the combat modules are off, the others stay; the config keeps them, and below it they are back. */
    private void highPing() {
        client(mc -> { module("SilentAura").setEnabled(true); module("AimAssist").setEnabled(false); module("Fullbright").setEnabled(true); return null; });
        for (int ping : new int[] {299, 300, 299}) {
            boolean high = ping >= 300;
            client(mc -> { ping(mc, ping); return null; });
            context.waitTicks(2);
            String state = client(mc -> {
                if (high) { module("SilentAura").toggle(); module("AimAssist").toggle(); }
                var saved = new com.google.gson.JsonObject();
                module("SilentAura").save(saved);
                return module("SilentAura").isEnabled() + " " + module("AimAssist").isEnabled() + " " + module("Fullbright").isEnabled() + " saved " + saved.get("enabled");
            });
            result("HighPing, " + ping + " ms: " + state);
            expect(state.equals(!high + " false true saved true"), "HighPing, " + ping + " ms: " + state);
        }
        client(mc -> { module("SilentAura").setEnabled(false); module("Fullbright").setEnabled(false); return null; });
    }

    private static void ping(Minecraft mc, int ms) {
        try {
            var set = net.minecraft.client.multiplayer.PlayerInfo.class.getDeclaredMethod("setLatency", int.class);
            set.setAccessible(true);
            set.invoke(mc.getConnection().getPlayerInfo(mc.player.getUUID()), ms);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** F5: your own head turns with the modules, while the camera stays, and comes back afterwards. */
    /** Falls at the player from behind and hits with a mace on the way down; the head, the shield and the camera as others see them. */
    private void autoMaceProtect() {
        for (String run : new String[] {"off", "hotbar", "offhand", "no shield", "far away", "a jump"}) {
            reset(START, 0, 0);
            give(0, Items.DIAMOND_SWORD);
            if (run.equals("offhand")) server.runOnServer(s -> me(s).setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD)));
            else if (!run.equals("no shield")) give(4, Items.SHIELD);
            if (!run.equals("off")) enable("AutoMaceProtect");
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); return null; });
            boolean far = run.equals("far away"), jump = run.equals("a jump");
            server.runOnServer(s -> opponent.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MACE)));
            opponentAt(far ? 20.5 : 0.5, FLOOR + (jump ? 1.2 : 14), -2);
            context.waitTicks(3);
            float before = server.computeOnServer(s -> me(s).getHealth());
            server.runOnServer(s -> { opponent.setNoGravity(false); opponent.setDeltaMovement(Vec3.ZERO); });
            float most = 0, camera = 0, last = 0;
            boolean raised = false, pictured = false, hit = false;
            for (int i = 0; i < 60; i++) {
                last = client(mc -> {
                    var state = (net.minecraft.client.renderer.entity.state.LivingEntityRenderState) mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1f);
                    return Math.abs(net.minecraft.util.Mth.wrapDegrees(state.bodyRot + state.yRot));
                });
                most = Math.max(most, last);
                camera = Math.max(camera, client(mc -> Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot())) + Math.abs(mc.player.getXRot())));
                raised |= server.computeOnServer(s -> me(s).isUsingItem());
                if (!hit && !far && server.computeOnServer(s -> opponent.getY() < FLOOR + 1.6)) {
                    hit = true;
                    server.runOnServer(s -> me(s).hurtServer(s.overworld(), s.overworld().damageSources().mace(opponent), 20));
                }
                if (last > 120 && raised && !pictured) {
                    pictured = true;
                    context.takeScreenshot("mace-protect-" + run);
                }
                context.waitTick();
            }
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
            float lost = before - server.computeOnServer(s -> me(s).getHealth());
            boolean up = server.computeOnServer(s -> me(s).isUsingItem()), shield = run.equals("hotbar") || run.equals("offhand");
            result("AutoMaceProtect, " + run + ": raised " + raised + ", lost " + lost + ", head turned " + most + ", at the end " + last + ", camera " + camera + ", still up " + up + ", slot " + slot());
            expect(raised == shield && !up && slot() == 0 && camera < 1, "AutoMaceProtect, " + run + ": raised " + raised + ", still up " + up + ", slot " + slot() + ", camera " + camera);
            expect(far || (shield ? lost == 0 && most > 120 && last < 1 : lost > 5), "AutoMaceProtect, " + run + ": lost " + lost + ", head turned " + most + " and " + last);
        }
    }

    private void ownHead() {
        float circle = client(mc -> { // once around: the camera has to end where the server sees the head, or it jumps 360 degrees
            var p = mc.player;
            p.setYRot(0);
            for (float yaw : new float[] {120, 240}) {
                dev.pitufos.client.rotation.Rotations.tick();
                dev.pitufos.client.rotation.Rotations.snap(p, p.getEyePosition().add(Vec3.directionFromRotation(0, yaw).scale(8)));
            }
            dev.pitufos.client.rotation.Rotations.clear();
            for (int i = 0; i < 20 && dev.pitufos.client.rotation.Rotations.silentActive(); i++) dev.pitufos.client.rotation.Rotations.tick();
            return p.getYRot();
        });
        expect(Math.abs(circle - 360) < 0.5, "OwnHead: after a whole circle the camera is at " + circle);
        for (String name : new String[] {"PearlCatch", "PearlGrappling"}) {
            boolean up = name.equals("PearlCatch");
            reset(START, 0, 0);
            give(1, new ItemStack(Items.ENDER_PEARL, 4));
            give(2, new ItemStack(Items.WIND_CHARGE, 4));
            opponentAt(up ? 12 : 8.5, FLOOR, up ? 12 : 0.5); // PearlGrappling: to the side
            if (!up) set(name, "FOV", 180);
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); return null; });
            context.waitTicks(5);
            bind(name);
            float most = 0, camera = 0, last = 0;
            boolean pictured = false;
            for (int i = 0; i < 22; i++) { // four ticks there, three that wait, and the way back
                last = client(mc -> {
                    var state = (net.minecraft.client.renderer.entity.state.LivingEntityRenderState) mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1f);
                    return up ? -state.xRot : Math.abs(net.minecraft.util.Mth.wrapDegrees(state.bodyRot + state.yRot));
                });
                camera = Math.max(camera, client(mc -> Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot())) + Math.abs(mc.player.getXRot())));
                most = Math.max(most, last);
                if (last > 45 && !pictured) {
                    pictured = true;
                    context.takeScreenshot("own-head-" + name);
                }
                context.waitTick();
            }
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
            result("OwnHead, " + name + ": head turned " + most + ", at the end " + last + ", camera " + camera);
            expect(most > 45 && last < 1 && camera < 1, "OwnHead, " + name + ": head turned " + most + ", at the end " + last + ", camera " + camera);
        }
    }

    /** Right click held on an empty anchor, and Place Bind alone: charged, detonated, and back in the first slot. */
    private void anchorMacro() {
        for (String run : new String[] {"Swap", "Silent", "None", "None, glowstone in hand", "Only Own Anchors", "Place Bind", "Only On Place Bind"}) {
            reset(START, 0, 0);
            server.runCommand("difficulty normal");
            boolean bind = run.equals("Place Bind"), none = run.startsWith("None");
            give(0, Items.RESPAWN_ANCHOR);
            give(2, new ItemStack(Items.GLOWSTONE, 8));
            give(4, Items.DIAMOND_SWORD);
            opponentAt(12, FLOOR, 12);
            if (!bind) server.runCommand("setblock 0 -60 3 respawn_anchor");
            aim(new Vec3(0.5, bind ? FLOOR : FLOOR + 0.5, bind ? 3.5 : 3.01));
            String how = none ? "None" : run.equals("Silent") ? "Silent" : "Swap";
            for (String part : new String[] {"Place", "Glowstone", "Explode"}) set("AnchorMacro", part + " Swap", how);
            set("AnchorMacro", "Explode Slot", 5);
            if (run.startsWith("Only")) set("AnchorMacro", run, true);
            if (run.endsWith("in hand")) client(mc -> { mc.player.getInventory().setSelectedSlot(2); return null; });
            var key = (dev.pitufos.client.setting.KeybindSetting) module("AnchorMacro").settings.stream().filter(s -> s.name.equals("Place Bind")).findFirst().orElseThrow();
            client(mc -> { key.set(GLFW.GLFW_KEY_J); return null; });
            enable("AnchorMacro");
            context.waitTicks(4);
            if (bind) context.getInput().holdKey(GLFW.GLFW_KEY_J); else context.getInput().holdKey(o -> o.keyUse);
            context.waitTicks(12);
            int used = 8 - count(2), during = slot();
            if (run.endsWith("in hand")) client(mc -> { mc.player.getInventory().setSelectedSlot(4); return null; });
            context.waitTicks(4);
            if (bind) context.getInput().releaseKey(GLFW.GLFW_KEY_J); else context.getInput().releaseKey(o -> o.keyUse);
            context.waitTicks(3);
            boolean gone = server.computeOnServer(s -> !s.overworld().getBlockState(new BlockPos(0, FLOOR, 3)).is(Blocks.RESPAWN_ANCHOR));
            client(mc -> { key.set(-1); return null; });
            result("AnchorMacro, " + run + ": glowstone used " + used + ", detonated " + gone + ", slot " + during + ", then " + slot());
            boolean works = run.equals("Swap") || run.equals("Silent") || bind || run.endsWith("in hand");
            expect(used == (works ? 1 : 0) && gone == works && (!works || slot() == (none ? 4 : 0)), "AnchorMacro, " + run + ": glowstone " + used + ", detonated " + gone + ", slot " + slot());
        }
    }

    /** An explosion that would kill: only with the option off or a totem in the offhand. */
    private void antiSuicide() {
        for (String name : new String[] {"AnchorMacro", "AutoHitCrystal"}) for (int run = 0; run < 3; run++) {
            boolean anchor = name.equals("AnchorMacro"), option = run != 1, totem = run == 2;
            reset(START, 0, 0);
            server.runCommand("difficulty normal");
            if (anchor) server.runCommand("setblock 0 -60 2 respawn_anchor[charges=1]");
            else server.runCommand("setblock 0 -61 2 obsidian");
            give(4, new ItemStack(Items.END_CRYSTAL, 16));
            onServer(me -> {
                me.getAttribute(Attributes.MAX_HEALTH).setBaseValue(4);
                me.setHealth(4);
                if (totem) me.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            });
            set(name, "Anti Suicide", option);
            if (anchor) set(name, "Explode Swap", "Swap");
            aim(anchor ? new Vec3(0.5, FLOOR + 0.5, 2.5) : new Vec3(0.5, FLOOR, 2.5));
            context.waitTicks(5);
            if (anchor) {
                client(mc -> { module(name).setEnabled(true); return null; });
                context.getInput().holdKeyFor(o -> o.keyUse, 10);
            } else {
                client(mc -> { module(name).bind.set(GLFW.GLFW_KEY_G); return null; });
                context.waitTicks(2);
                context.getInput().holdKey(GLFW.GLFW_KEY_G);
                context.waitTicks(20);
                context.getInput().releaseKey(GLFW.GLFW_KEY_G);
                client(mc -> { module(name).bind.set(-1); return null; });
            }
            context.waitTicks(5);
            boolean used = server.computeOnServer(s -> anchor ? s.overworld().getBlockState(new BlockPos(0, FLOOR, 2)).isAir()
                : me(s).getInventory().getItem(4).getCount() < 16);
            boolean alive = server.computeOnServer(s -> me(s).isAlive());
            result(name + ", 4 health, anti suicide " + option + ", totem " + totem + ": used " + used + ", alive " + alive);
            expect(used == (!option || totem) && alive == (option || totem), name + ": anti suicide " + option + ", totem " + totem + ", used " + used + ", alive " + alive);
            if (!alive) {
                client(mc -> { mc.player.respawn(); return null; });
                context.waitTicks(80);
                context.setScreen(() -> null);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Vec3 drawnEnd() {
        return client(mc -> {
            try {
                var path = module("Trajectories").getClass().getDeclaredField("path");
                path.setAccessible(true);
                return ((List<Vec3>) path.get(module("Trajectories"))).getLast();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void visuals() {
        reset(START, 0, 0);
        health(20, 20); // a thousand hearts cover the view
        opponentAt(0.5, FLOOR, 3.5);
        for (String mode : new String[] {"Glow", "Box", "Fill", "Both", "2D", "Skeleton"}) {
            set("PlayerESP", "Mode", mode);
            module("PlayerESP").setEnabled(true);
            aim(shown());
            context.waitTicks(10);
            context.takeScreenshot("esp-" + mode.toLowerCase(Locale.ROOT));
        }
        set("PlayerESP", "Mode", "Glow");
        set("PlayerESP", "Glow Look", "Line");
        context.waitTicks(5);
        context.takeScreenshot("esp-glow-line");
        set("PlayerESP", "Glow Look", "Aura");
        on("Tracers", true);
        on("Nametags", true);
        server.runOnServer(s -> {
            s.getPlayerList().getPlayerByName("Opponent").setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            s.getPlayerList().getPlayerByName("Opponent").setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
        });
        context.waitTicks(10);
        context.takeScreenshot("tracers-lines");
        set("Tracers", "Style", "Arrows");
        teleport(START, -120, 0);
        context.waitTicks(5);
        context.takeScreenshot("tracers-arrows");
        set("Tracers", "Style", "Lines");
        on("Tracers", false);
        teleport(START, 0, 0);

        // Totem pops stand behind the name until the player dies.
        Opponent other = server.computeOnServer(s -> Opponent.join(s, "Other"));
        server.runOnServer(s -> {
            other.snapTo(-1.5, FLOOR, 3.5, 180, 0);
            other.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        });
        context.waitTicks(70); // players take no damage before their client has loaded
        server.runCommand("damage Other 5000 minecraft:generic");
        context.waitTicks(5);
        int popped = client(mc -> ((java.util.Map<?, ?>) read(module("Nametags"), "pops")).size());
        context.takeScreenshot("esp-totem-pop");
        server.runCommand("damage Other 5000 minecraft:generic");
        context.waitTicks(15);
        server.runCommand("damage Other 5000 minecraft:generic");
        context.waitTicks(5);
        int after = client(mc -> ((java.util.Map<?, ?>) read(module("Nametags"), "pops")).size());
        server.runOnServer(s -> s.getPlayerList().remove(other));
        result("Nametags: pops of " + popped + " player, after their death " + after);
        expect(popped == 1 && after == 0, "Nametags: totem pops " + popped + ", after the death " + after);
        on("PlayerESP", false);
        on("Nametags", false);

        server.runCommand("setblock -2 -60 4 furnace");
        server.runCommand("setblock 0 -60 5 chest");
        for (boolean machines : new boolean[] {false, true}) {
            set("StorageESP", "Machines", machines);
            client(mc -> { module("StorageESP").setEnabled(true); return null; });
            context.waitTicks(15);
            context.takeScreenshot("storage-machines-" + machines);
            client(mc -> { module("StorageESP").setEnabled(false); return null; });
        }
        set("StorageESP", "Machines", false);

        // A pearl of someone else, already in the air.
        client(mc -> { module("Trajectories").setEnabled(true); return null; });
        server.runCommand("summon minecraft:ender_pearl -4 -57 2 {Motion:[0.35d,0.5d,0.6d]}");
        context.waitTicks(4);
        Vec3 lands = client(mc -> {
            var flights = (List<?>) read(module("Trajectories"), "flights");
            return flights.isEmpty() ? null : (Vec3) ((List<?>) flights.getFirst()).getLast();
        });
        context.takeScreenshot("trajectory-flying-pearl");
        Vec3 last = null;
        for (int i = 0; i < 60; i++) {
            Vec3 at = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl.class,
                new net.minecraft.world.phys.AABB(-40, -64, -5, 40, 0, 90)).stream().findFirst().map(net.minecraft.world.entity.Entity::position).orElse(null));
            if (at != null) last = at;
            context.waitTick();
        }
        result("Trajectories, pearl in flight: drawn end " + lands + ", last seen " + last);
        expect(lands != null && last != null && lands.distanceTo(last) < 1.5, "Trajectories: flying pearl drawn to " + lands + ", flew to " + last);
        client(mc -> { module("Trajectories").setEnabled(false); return null; });

        opponentAt(8.5, FLOOR, 0.5);
        teleport(START, 0, -8);
        module("Trajectories").setEnabled(true);
        for (Item item : new Item[] {Items.BOW, Items.SNOWBALL, Items.SPLASH_POTION}) {
            server.runCommand("kill @e[type=!player]");
            give(9, Items.ARROW);
            give(0, item);
            context.waitTicks(10);
            Vec3 drawn = drawnEnd();
            context.takeScreenshot("trajectory-" + item.toString().replace("minecraft:", ""));
            Vec3[] landed = {null};
            boolean bow = item == Items.BOW;
            context.getInput().holdKeyFor(o -> o.keyUse, bow ? 25 : 1);
            for (int i = 0; i < 60; i++) {
                Vec3 at = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                    new net.minecraft.world.phys.AABB(-40, -64, -5, 40, 0, 90)).stream().findFirst().map(net.minecraft.world.entity.Entity::position).orElse(null));
                if (at != null) landed[0] = at;
                context.waitTick();
            }
            result("Trajectories " + item + ": drawn end " + drawn + ", last seen " + landed[0]);
            // Vanilla spreads every shot at random (a snowball by up to 2.2 blocks here), and a thrown item is gone in the tick it lands.
            expect(landed[0] != null && landed[0].distanceTo(drawn) < (bow ? 3 : 2.3), "Trajectories: " + item + " drawn to " + drawn + ", flew to " + landed[0]);
        }
        client(mc -> { module("Trajectories").setEnabled(false); return null; });
    }

    /** Free Look, and the blocks of Item ESP. */
    private void views() {
        result("Views: the game ignores the next mouse move: " + client(mc -> read(mc.mouseHandler, "ignoreFirstMove")));
        context.getInput().moveCursor(1, 0); // the first move after a closed screen does nothing
        context.waitTicks(2);
        reset(START, 0, 0);
        give(0, Items.DIAMOND_SWORD);
        onServer(me -> me.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING)));
        context.waitTicks(5);
        enable("FreeLook");
        context.getInput().moveCursor(300, 60);
        context.waitTicks(3);
        float body = client(mc -> mc.player.getYRot()), camera = client(mc -> mc.gameRenderer.mainCamera().yRot());
        boolean behind = client(mc -> !mc.options.getCameraType().isFirstPerson());
        client(mc -> { module("FreeLook").setEnabled(false); return null; });
        context.waitTicks(3);
        float after = client(mc -> mc.gameRenderer.mainCamera().yRot());
        boolean first = client(mc -> mc.options.getCameraType().isFirstPerson());
        result("FreeLook: body " + body + ", camera " + camera + ", from behind " + behind + "; off: camera " + after + ", first person " + first);
        expect(body == 0 && Math.abs(camera) > 10 && behind && after == 0 && first, "FreeLook");

        server.runCommand("setblock 0 -59 4 stone");
        server.runCommand("setblock 0 -59 3 wall_torch[facing=north]");
        server.runCommand("setblock 2 -60 4 spawner");
        ItemListSetting blocks = (ItemListSetting) module("ItemESP").settings.stream().filter(s -> s instanceof ItemListSetting).findFirst().orElseThrow();
        client(mc -> { blocks.toggle("minecraft:torch"); blocks.toggle("minecraft:spawner"); return null; });
        enable("ItemESP");
        context.waitTicks(60);
        int marked = client(mc -> ((List<?>) read(module("ItemESP"), "blocks")).size());
        shot("item-esp-blocks");
        client(mc -> { module("ItemESP").setEnabled(false); blocks.reset(); return null; });
        result("ItemESP: marks " + marked + " blocks, a torch on a wall and a spawner");
        expect(marked == 2, "ItemESP: marks " + marked + " blocks");
    }

    /** How long the arm swings on the screen. */
    private void interruptions() {
        waitingLunge();
        int during = slot();
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(3);
        context.setScreen(() -> null);
        context.waitTicks(15);
        double moved = client(mc -> mc.player.getZ()) - START.z;
        result("Interruption by a screen: slot " + during + " -> " + slot() + ", moved " + moved);
        expect(during == 2 && slot() == 0 && moved < 0.1, "A screen did not cancel LungeSwap");

        waitingLunge();
        client(mc -> { module("LungeSwap").setEnabled(false); return null; });
        context.waitTicks(15);
        moved = client(mc -> mc.player.getZ()) - START.z;
        result("Interruption by disabling: slot " + slot() + ", moved " + moved);
        expect(slot() == 0 && moved < 0.1, "Disabling did not cancel LungeSwap");

        // The player dies during a sequence, and the next one works again after the respawn.
        waitingLunge();
        server.runCommand("kill @a[name=!Opponent]");
        context.waitTicks(5);
        client(mc -> { mc.player.respawn(); return null; });
        context.waitTicks(80);
        context.setScreen(() -> null);
        autoCobweb();
    }

    /** The page next to Configs: a click wears a thing and switches its module on, and the lists no longer have the two modules. */
    private void menuCosmetics() {
        reset(START, 0, 0);
        var cosmetics = dev.pitufos.client.modules.visual.Cosmetics.get();
        var disguise = dev.pitufos.client.modules.visual.Disguise.get();
        client(mc -> { mc.getWindow().setWindowed(1600, 900); return null; });
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(20);
        double left = ((int) screen("vw") - 740) / 2 + 4, top = ((int) screen("vh") - 418) / 2 + 41, cards = left + 179;
        clickAt(left + 80, top + 203, 0);
        expect(screen("drawer").toString().equals("COSMETICS"), "MenuCosmetics: the button opened " + screen("drawer"));
        clickAt(cards + 40, top + 21, 0); // it opens on the shelf of the last time
        shot("cosmetics-page-off");
        clickAt(cards + 84 + 40, top + 64 + 40, 0);
        expect(client(mc -> cosmetics.isEnabled() && cosmetics.slots.getFirst().index() == 1), "MenuCosmetics: the hat was not put on");
        shot("cosmetics-page-hat");
        clickAt(cards + 40 + 2 * 83, top + 48, 0);
        clickAt(cards + 3 * 84 + 40, top + 64 + 40, 0);
        expect(client(mc -> cosmetics.slots.get(2).index() == 3), "MenuCosmetics: the wings were not put on");
        context.waitTicks(20);
        shot("cosmetics-page-back");
        for (boolean elytra : new boolean[] {false, true}) { // both bags show with an elytra on too
            onServer(me -> me.setItemSlot(EquipmentSlot.CHEST, elytra ? new ItemStack(Items.ELYTRA) : ItemStack.EMPTY));
            for (int card = 1; card <= 2; card++) {
                clickAt(cards + card * 84 + 40, top + 64 + 40, 0);
                context.waitTicks(20);
                shot("cosmetics-page-bag" + card + (elytra ? "-elytra" : ""));
            }
        }
        onServer(me -> me.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY));
        clickAt(cards + 3 * 84 + 40, top + 64 + 40, 0);
        clickAt(cards + 40 + 3 * 83, top + 48, 0);
        clickAt(cards + 84 + 40, top + 64 + 40, 0);
        expect(client(mc -> cosmetics.slots.get(3).index() == 1), "MenuCosmetics: the Mini-Me was not put on");
        String old = client(mc -> { // from when the side was part of the name
            cosmetics.load(com.google.gson.JsonParser.parseString("{\"settings\":{\"Shoulder\":\"Mini-Me (Both)\"}}").getAsJsonObject());
            return cosmetics.slots.get(3).get() + " " + cosmetics.rows(3).getFirst().save().getAsString();
        });
        expect(old.equals("Mini-Me Both"), "MenuCosmetics: an old profile gave " + old);
        context.waitTicks(20);
        shot("cosmetics-page-shoulder");
        clickAt(cards + 168 + 40, top + 21, 0); // Disguise opens on the name, and a new one is worn at once
        clickAt(cards + 100, top + 94, 0);
        context.getInput().typeChars("Pitufo");
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        context.waitTicks(20);
        expect(client(mc -> disguise.isEnabled() && disguise.alias.get().equals("Pitufo")), "MenuCosmetics: the name was not put on");
        shot("cosmetics-page-name");
        client(mc -> { dev.pitufos.client.config.GuiSettings.LANGUAGE.set(Lang.PORTUGUESE); return null; });
        shot("cosmetics-page-name-pt");
        client(mc -> { dev.pitufos.client.config.GuiSettings.LANGUAGE.reset(); return null; });
        clickAt(cards + 168 + 145, top + 21, 0); // its switch
        expect(client(mc -> !disguise.isEnabled()), "MenuCosmetics: the switch did not turn Disguise off");
        clickAt(cards + 167 + 80, top + 48, 0);
        clickAt(cards + 84 + 40, top + 77 + 40, 0); // below the note of Hide Cape
        expect(client(mc -> disguise.isEnabled() && disguise.cape.index() == 1), "MenuCosmetics: the cape was not put on");
        client(mc -> { cosmetics.slots.get(2).reset(); return null; });
        context.waitTicks(80);
        shot("cosmetics-page-capes");
        menuCost("Menu cosmetics");
        point(cards + 40, top + 200);
        context.getInput().scroll(-3);
        context.waitTicks(10);
        expect((double) screen("listScroll") > 0, "MenuCosmetics: the capes do not scroll");
        clickAt(left + 80, top + 23 + 3 * 29 + 12, 0); // Visual
        expect(screen("drawer").toString().equals("MODULE") && ((List<?>) screen("results")).stream().noneMatch(m -> m == cosmetics || m == disguise), "MenuCosmetics: Visual still lists them");
        client(mc -> { mc.gui.setScreen(null); dev.pitufos.client.config.GuiSettings.V2.set(true); mc.gui.setScreen(ClickGuiScreen.open()); return null; });
        context.waitTicks(20);
        client(mc -> { try {
            var select = mc.gui.screen().getClass().getDeclaredMethod("selectModule", Module.class);
            select.setAccessible(true);
            select.invoke(mc.gui.screen(), cosmetics);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); } return null; });
        context.waitTicks(30);
        shot("cosmetics-page-v2");
        client(mc -> { mc.gui.setScreen(null); dev.pitufos.client.config.GuiSettings.V2.reset(); cosmetics.setEnabled(false); disguise.setEnabled(false); cosmetics.resetSettings(); disguise.resetSettings(); mc.getWindow().setWindowed(854, 480); return null; });
        context.waitTicks(10);
    }

    private void menu() {
        reset(START, 0, 0);
        client(mc -> { module("PearlGrappling").bind.set(71); module("AutoCobweb").bind.set(67); module("WTap").setEnabled(true); return null; });
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(20);
        context.takeScreenshot("menu-combat");
        menuCost("Menu");
        context.getInput().setCursorPos(85, 326);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(15);
        context.takeScreenshot("menu-keybinds");
        int row = 0;
        for (var page : dev.pitufos.client.module.Category.values()) {
            String category = page.name().toLowerCase(Locale.ROOT);
            context.getInput().setCursorPos(85, 96 + Math.round(31.5f * row++));
            context.waitTicks(2);
            context.getInput().pressMouse(0);
            context.waitTicks(10);
            context.takeScreenshot("menu-" + category);
            List<?> shown = client(mc -> (List<?>) read(mc.gui.screen(), "results"));
            expect(!shown.isEmpty() && shown.stream().allMatch(m -> ((Module) m).category == page), "Menu: " + page + " lists " + shown.size() + " others");
        }
        click(556, 110);
        context.takeScreenshot("menu-list");
        expect(client(mc -> !dev.pitufos.client.config.GuiSettings.GRID.on()), "Menu: List did not switch the view");
        click(500, 110);
        expect(client(mc -> dev.pitufos.client.config.GuiSettings.GRID.on()), "Menu: Grid did not switch the view");
        click(569, 80); // the counter in the search field
        context.takeScreenshot("menu-enabled");
        expect(client(mc -> ((List<?>) read(mc.gui.screen(), "results")).equals(List.of(module("WTap")))), "Menu: the counter does not list the active modules");
        click(85, 350);
        context.takeScreenshot("menu-appearance");
        expect(client(mc -> dev.pitufos.client.config.GuiSettings.PANEL.setHex("#2E6BFF")), "Menu: the theme colour was not taken");
        context.waitTicks(5);
        context.takeScreenshot("menu-one-colour");
        menuCost("Menu appearance");
        client(mc -> {
            try {
                var palette = ClickGuiScreen.class.getDeclaredField("palette");
                palette.setAccessible(true);
                palette.set(mc.gui.screen(), dev.pitufos.client.config.GuiSettings.PANEL);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            return null;
        });
        context.waitTicks(5);
        menuCost("Menu palette");
        client(mc -> { dev.pitufos.client.config.GuiSettings.PANEL.reset(); return null; });
        context.setScreen(() -> null);
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(2);
        context.getInput().typeChars("anchor");
        context.waitTicks(15);
        context.takeScreenshot("menu-search");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(2);
        expect(client(mc -> mc.gui.screen() != null), "Menu: the first Escape only clears a search");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(2);
        expect(client(mc -> mc.gui.screen() == null), "Menu: Escape did not close it");
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(2);
        context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
        context.waitTicks(2);
        expect(client(mc -> mc.gui.screen() == null), "Menu: its own key did not close it");
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(2);
        context.getInput().typeChars("triggerbot");
        context.waitTicks(5);
        context.getInput().setCursorPos(330, 171);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(15);
        context.takeScreenshot("menu-triggerbot");
        context.getInput().setCursorPos(700, 300);
        for (int i = 0; i < 4; i++) {
            context.getInput().scroll(-4);
            context.waitTicks(10);
            context.takeScreenshot("menu-triggerbot-" + i);
        }
        client(mc -> { module("PearlGrappling").bind.set(-1); module("AutoCobweb").bind.set(-1); return null; });
        context.setScreen(() -> null);
    }

    static Object read(Object of, String field) {
        for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) {
            try {
                var f = c.getDeclaredField(field);
                f.setAccessible(true);
                return f.get(of);
            } catch (NoSuchFieldException e) {
                continue;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        throw new AssertionError("no field " + field);
    }

    private Object screen(String field) { return client(mc -> read(mc.gui.screen(), field)); }

    private String menuName() { return client(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName()); }

    /** Moves the mouse to a spot of the menu, in its own pixels. */
    private void point(double x, double y) {
        double scale = (float) screen("uiScale") * client(mc -> mc.getWindow().getGuiScale());
        context.getInput().setCursorPos(x * scale, y * scale);
        context.waitTicks(2);
    }

    private void clickAt(double x, double y, int button) {
        point(x, y);
        context.getInput().pressMouse(button);
        context.waitTicks(10);
    }

    private void on(String name, boolean on) { client(mc -> { module(name).setEnabled(on); return null; }); }

    private float view() { return client(mc -> mc.gameRenderer.mainCamera().getFov()); }

    private void select(int slot) { client(mc -> { mc.player.getInventory().setSelectedSlot(slot); return null; }); }

    private void looks() {
        reset(START, 0, 0);
        health(20, 20); // a thousand hearts cover the view
        opponentAt(0.5, FLOOR, 3.5);
        aim(shown());

        float normal = view();
        on("Custom FOV", true);
        context.waitTicks(5);
        float wide = view();
        context.takeScreenshot("fov-110");
        on("Custom FOV", false);
        client(mc -> { module("Zoom").bind.set(GLFW.GLFW_KEY_C); return null; });
        context.waitTicks(2);
        context.getInput().holdKey(GLFW.GLFW_KEY_C);
        context.waitTicks(20);
        float zoomed = view();
        int slot = slot();
        context.getInput().scroll(1);
        context.waitTicks(20);
        float closer = view();
        context.takeScreenshot("zoom");
        boolean same = slot() == slot;
        context.getInput().releaseKey(GLFW.GLFW_KEY_C);
        context.waitTicks(20);
        float back = view();
        client(mc -> { module("Zoom").bind.set(-1); return null; });
        result("Views: fov " + normal + ", custom " + wide + ", zoom " + zoomed + ", wheel " + closer + ", after " + back + ", slot kept " + same);
        expect(wide > 100 && zoomed < normal / 3 && closer < zoomed && Math.abs(back - normal) < 1 && same, "Zoom or Custom FOV: " + normal + " " + wide + " " + zoomed + " " + closer + " " + back + " " + same);

        on("Custom Crosshair", true);
        for (String style : new String[] {"Cross", "T", "X", "Dot", "Circle"}) {
            set("Custom Crosshair", "Style", style);
            context.waitTicks(2);
            context.takeScreenshot("crosshair-" + style.toLowerCase(Locale.ROOT));
        }
        set("Custom Crosshair", "Style", "Cross");
        on("Custom Crosshair", false);

        on("Hit Particles", true);
        for (String type : new String[] {"Dust", "Totem"}) {
            set("Hit Particles", "Particle", type);
            context.waitTicks(15);
            context.getInput().pressMouse(0);
            context.waitTicks(3);
            context.takeScreenshot("hit-particles-" + type.toLowerCase(Locale.ROOT));
        }
        set("Hit Particles", "Particle", "Crit");
        on("Hit Particles", false);

        // Performance: a far pig goes, a near one and every player stay.
        server.runCommand("summon pig 3 -60 5 {NoAI:1b,Tags:[\"looks\"]}");
        server.runCommand("summon pig 3 -60 40 {NoAI:1b,Tags:[\"looks\"]}");
        context.waitTicks(20);
        int[] drawn = new int[2];
        for (int i = 0; i < 2; i++) {
            on("Performance", i == 1);
            set("Performance", "Show Stats", true);
            set("Performance", "Entity Distance", 24);
            context.waitTicks(10);
            drawn[i] = client(mc -> {
                int n = 0;
                for (var e : mc.level.entitiesForRendering())
                    if (e.typeHolder().is(net.minecraft.resources.Identifier.withDefaultNamespace("pig")) && mc.levelExtractor.isEntityVisible(e, mc.gameRenderer.mainCamera().getCullFrustum(), mc.player.getX(), mc.player.getEyeY(), mc.player.getZ())) n++;
                return n;
            });
        }
        context.takeScreenshot("performance-stats");
        set("Performance", "Show Stats", false);
        on("Performance", false);
        server.runCommand("kill @e[tag=looks]");
        result("Performance: pigs drawn " + drawn[0] + ", with the module " + drawn[1]);
        expect(drawn[0] == 2 && drawn[1] == 1, "Performance: pigs drawn " + drawn[0] + " and " + drawn[1]);
    }

    /** Pictures of the glow, and what the settings change in them. The item itself has to stay where vanilla holds it. */
    private void itemShader() {
        reset(START, 0, 0);
        health(20, 20);
        give(0, Items.NETHERITE_SWORD);
        give(1, Items.TRIDENT);
        give(2, Items.TOTEM_OF_UNDYING);
        give(3, Items.SHIELD);
        give(4, Items.BOW);
        set("Item Shader", "Speed", 20);
        set("Item Shader", "Item Outline", false);
        String[] names = {"sword", "trident", "totem", "shield", "bow"};
        for (int slot = 0; slot < names.length; slot++) {
            select(slot);
            on("Item Shader", false);
            context.waitTicks(25);
            var off = picture("shader-" + names[slot] + "-off");
            double[] light = new double[3];
            for (int i = 0; i < 3; i++) {
                set("Item Shader", "Intensity", new int[] {10, 50, 100}[i]);
                on("Item Shader", true);
                context.waitTicks(3);
                light[i] = added(off, picture("shader-" + names[slot] + "-" + new int[] {10, 50, 100}[i]));
            }
            result("Item Shader: %s, light added at 10/50/100%%: %.1f %.1f %.1f".formatted(names[slot], light[0], light[1], light[2]));
            expect(light[0] > 0 && light[1] > light[0] * 2 && light[2] > light[1] * 1.2, "Item Shader: intensity does little on the " + names[slot]);
        }
        select(0);
        double[] moved = new double[2];
        for (int i = 0; i < 2; i++) {
            set("Item Shader", "Speed", i == 0 ? 20 : 200); // the flow itself also moves light between pictures
            context.waitTicks(25);
            var before = picture("shader-speed-" + i + "-a");
            context.waitTicks(3);
            var after = picture("shader-speed-" + i + "-b");
            moved[i] = Math.abs(added(before, after)) + Math.abs(added(after, before));
        }
        result("Item Shader: change in 3 ticks at 20%% %.2f, at 200%% %.2f".formatted(moved[0], moved[1]));
        expect(moved[1] > moved[0] * 1.5, "Item Shader: speed does little");
        ItemStack chest = enchanted(Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 4), legs = enchanted(Items.DIAMOND_LEGGINGS, Enchantments.PROTECTION, 4);
        onServer(me -> {
            me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
            me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, legs);
        });
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return null; });
        for (int i = 0; i < 2; i++) {
            on("Item Shader", i == 1);
            context.waitTicks(5);
            shot("shader-armor-" + (i == 1 ? "on" : "off"));
        }
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
        // outline and trail alone: the picture without them against the one with them
        set("Item Shader", "Item Glint", false);
        double[] line = new double[names.length];
        for (int slot = 0; slot < names.length; slot++) {
            select(slot);
            set("Item Shader", "Item Outline", false);
            context.waitTicks(25);
            var plain = picture("shader-line-" + names[slot] + "-off");
            set("Item Shader", "Item Outline", true);
            context.waitTicks(3);
            line[slot] = added(plain, picture("shader-line-" + names[slot] + "-on"));
            expect(line[slot] > 0.1 && line[slot] < 8, "Item Shader: outline of the " + names[slot] + " adds " + line[slot]);
        }
        result("Item Shader: light of the outlines " + java.util.Arrays.toString(line));
        select(0);
        context.waitTicks(25);
        java.awt.image.BufferedImage[] swing = new java.awt.image.BufferedImage[2];
        for (int i = 0; i < 2; i++) {
            set("Item Shader", "Sword Trail", i == 1);
            context.waitTicks(15);
            client(mc -> { mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND); return null; });
            context.waitTicks(3);
            swing[i] = picture("shader-trail-" + i + "-swing");
        }
        double ribbon = added(swing[0], swing[1]);
        result("Item Shader: light the trail adds to a swing " + ribbon);
        expect(ribbon > 0.5, "Item Shader: no trail");
        set("Item Shader", "Item Glint", true);
        server.runCommand("summon item 1 -59 3 {Item:{id:\"minecraft:diamond_sword\"},PickupDelay:32767,Tags:[\"looks\"]}");
        server.runCommand("summon item -1 -59 3 {Item:{id:\"minecraft:shield\"},PickupDelay:32767,Tags:[\"looks\"]}");
        client(mc -> { mc.player.setXRot(25); return null; });
        context.waitTicks(20);
        shot("shader-ground");
        client(mc -> { mc.player.setXRot(0); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return null; });
        context.waitTicks(3);
        shot("shader-f5");
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); return null; });
        context.waitTicks(3);
        shot("shader-inventory");
        client(mc -> { mc.gui.setScreen(null); return null; });
        server.runCommand("kill @e[tag=looks]");
        client(mc -> { module("Item Shader").setEnabled(false); module("Item Shader").resetSettings(); return null; });
    }

    /** Hat, face and back of each picture. Together they show every cosmetic. */
    private static final String[][] OUTFITS = {
        {"Cowboy Hat", "None", "Backpack"}, {"Straw Hat", "Ski Goggles", "Quiver"},
        {"Hard Hat", "Headphones", "Dragon Wings"}, {"Top Hat", "Headlamp", "Mecha Wings"}, {"Bunny Ears", "None", "Angel Wings"},
        {"Santa Hat", "None", "None"},
        {"Seal Hat", "None", "None"},
        {"None", "None", "Easter Feather Wings"},
        {"Cow Horns", "None", "None"}, {"Fox Ears", "None", "None"}, {"Satellite Dish", "None", "None"}, {"Halo", "None", "None"}, {"China Hat", "None", "None"}};

    private void wear(String... outfit) {
        String[] slots = {"Hat", "Face", "Back"};
        for (int i = 0; i < slots.length; i++) set("Cosmetics", slots[i], outfit[i]);
    }

    /** Waits by the clock: the cosmetics move in real time, the test plays its ticks as fast as it can. */
    private void rest(int ms) {
        for (long until = System.nanoTime() + ms * 1_000_000L; System.nanoTime() < until;) context.waitTicks(1);
    }

    /** The Worker, as a stand-in: what it was told, and what it answers. */
    private final List<String> told = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile String looks = "{}", sanction = "null", staff = "false";

    /** The config that the stand-in for the Worker has. */
    private volatile com.google.gson.JsonObject shared;

    private com.sun.net.httpserver.HttpServer worker() {
        com.sun.net.httpserver.HttpServer worker;
        try {
            worker = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        told.clear();
        shared = null;
        worker.createContext("/configs", exchange -> {
            var said = com.google.gson.JsonParser.parseString(com.google.gson.JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().get("look").getAsString()).getAsJsonObject();
            String answer = "{}";
            switch (said.get("do").getAsString()) {
                case "publish" -> shared = said;
                case "delete" -> shared = null;
                case "get" -> answer = shared.toString();
                default -> {
                    var one = new com.google.gson.JsonObject();
                    for (String key : new String[] {"name", "author", "about", "tags"}) if (shared != null) one.add(key, shared.get(key));
                    answer = "{\"more\":false,\"configs\":[" + (shared == null ? "" : one.toString().replaceFirst("}$", ",\"id\":\"1\",\"downloads\":7,\"changed\":1,\"mine\":true}")) + "]}";
                }
            }
            byte[] body = answer.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        worker.createContext("/sync", exchange -> {
            told.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            byte[] body = ("{\"looks\":" + looks + ",\"staff\":" + staff + ",\"sanction\":" + sanction + "}").getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        worker.start();
        return worker;
    }

    /** Points the client at a Worker, or makes it ask the same one again without its pause. */
    private String workerUrl(String to) {
        return client(mc -> {
            try {
                var online = Class.forName("dev.pitufos.client.modules.visual.Online");
                String was = null;
                for (String name : new String[] {"unknown", "next", "last", "connectAt", "url"}) {
                    var field = online.getDeclaredField(name);
                    field.setAccessible(true);
                    if (name.equals("unknown")) field.set(null, mc.getUser().getProfileId()); // a test account has nothing to show Mojang
                    else if (!name.equals("url")) field.setLong(null, 0);
                    else {
                        was = (String) field.get(null);
                        if (to != null) field.set(null, to);
                    }
                }
                return was;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private Object onlineField(String name) {
        return client(mc -> {
            try {
                var field = Class.forName("dev.pitufos.client.modules.visual.Online").getDeclaredField(name);
                field.setAccessible(true);
                return field.get(null);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** One more talk with the Worker, and a second for what follows from it. */
    private com.google.gson.JsonObject talk() {
        int before = told.size();
        workerUrl(null);
        for (int i = 0; told.size() == before; i++) {
            expect(i < 200, "Online: the client says nothing");
            context.waitTicks(1);
        }
        rest(200);
        context.waitTicks(25);
        return com.google.gson.JsonParser.parseString(com.google.gson.JsonParser.parseString(told.getLast()).getAsJsonObject().get("look").getAsString()).getAsJsonObject();
    }

    /** Every cosmetic has a size, a speed and a color of its own, others hear of them, and an old profile keeps its look. */
    private void ownLooks() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(40, FLOOR, 40);
        var worker = worker();
        String before = workerUrl("http://127.0.0.1:" + worker.getAddress().getPort());
        int fov = client(mc -> { int real = mc.options.fov().get(); mc.options.fov().set(40); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return real; });
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        try {
            on("Cosmetics", true);
            wear("Fox Ears", "Headphones", "Angel Wings");
            set("Cosmetics", "Shoulder", "Mini-Me");
            rest(700);
            var plain = picture("own-looks-plain");
            set("Cosmetics", "Fox Ears Speed", 300);
            set("Cosmetics", "Angel Wings Speed", 0);
            set("Cosmetics", "Mini-Me Size", 150);
            set("Cosmetics", "Mini-Me Custom Colors", true);
            set("Cosmetics", "Mini-Me Color", "#FF0000");
            set("Cosmetics", "Headphones Custom Colors", true);
            set("Cosmetics", "Headphones Color", "#00FF00");
            set("Cosmetics", "Angel Wings Size", 50);
            context.waitTicks(3);
            double[] from = looksClock();
            rest(1000);
            double[] to = looksClock();
            double ears = to[0] - from[0], wings = to[2] - from[2], pet = to[3] - from[3];
            int[] then = redAndGreen(plain), now = redAndGreen(picture("own-looks-changed"));
            result("OwnLooks: in a second the ears moved " + ears + " ticks, the wings " + wings + ", the Mini-Me " + pet + "; red and green " + java.util.Arrays.toString(then) + " became " + java.util.Arrays.toString(now));
            expect(wings == 0 && pet > 15 && Math.abs(ears / pet - 3) < 0.1, "OwnLooks: the speeds are not apart");
            expect(now[0] > then[0] + 200 && now[1] > then[1] + 50, "OwnLooks: the colors did not show");
            var look = talk().getAsJsonObject("look");
            expect(look.get("each").toString().equals("[[100,300,null],[100,100,\"#00FF00\"],[50,0,null],[150,100,\"#FF0000\"]]"), "OwnLooks: told " + look);
            wear("Bunny Ears", "Headphones", "Angel Wings");
            expect(talk().getAsJsonObject("look").get("each").toString().startsWith("[[100,100,null]"), "OwnLooks: the next hat took over the speed of the last");
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); return null; });
            rest(300);
            shot("own-looks-behind");

            // a profile from before
            client(mc -> {
                module("Cosmetics").resetSettings();
                module("Cosmetics").load(com.google.gson.JsonParser.parseString("{\"settings\":{\"Hat\":\"Top Hat\",\"Back\":\"Angel Wings\",\"Cosmetic Size\":85,\"Wing Speed\":50,\"Hide Cape\":false,\"Custom Colors\":true,\"Hat Color\":{\"color\":\"#112233\"},\"Back Color\":{\"color\":\"#445566\"}}}").getAsJsonObject());
                return null;
            });
            var old = talk().getAsJsonObject("look");
            expect(old.get("each").toString().equals("[[85,100,\"#112233\"],[100,100,null],[85,50,\"#445566\"],[100,100,null]]") && !old.get("hideCape").getAsBoolean(), "OwnLooks: an old profile became " + old);
        } finally {
            workerUrl(before);
            worker.stop(0);
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            on("Cosmetics", false);
            client(mc -> { module("Cosmetics").resetSettings(); mc.options.fov().set(fov); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
        }
    }

    /** The clocks of your hat, face, back and Mini-Me. */
    private double[] looksClock() {
        return client(mc -> java.util.Arrays.stream((Object[]) read(read(module("Cosmetics"), "me"), "motions")).mapToDouble(m -> (double) read(m, "loop")).toArray());
    }

    /** Someone else shares a red hat and wings; you wear the same hat in green. */
    private void sharedCosmetics() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(-1.5, FLOOR, 3.5);
        String id = opponent.getUUID().toString().replace("-", "");
        looks = "{\"" + id + "\":{\"look\":{\"worn\":[\"Top Hat\",\"A Model Of Tomorrow\",\"Angel Wings\"],\"colors\":[\"#FF0000\",\"#FF0000\",\"#FF0000\"],\"size\":100000,\"wingSpeed\":100,\"hideCape\":true},\"dress\":null}}";
        var worker = worker();
        String before = workerUrl("http://127.0.0.1:" + worker.getAddress().getPort());
        try {
            wear("Top Hat", "None", "None");
            set("Cosmetics", "Top Hat Custom Colors", true);
            set("Cosmetics", "Top Hat Color", "#00FF00");
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); return null; });
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            set("Cosmetics", "Show Others", false);
            on("Cosmetics", true);
            var said = talk();
            expect(said.getAsJsonArray("ask").isEmpty(), "SharedCosmetics: asked with Show Others off");
            expect(said.getAsJsonObject("look").getAsJsonArray("worn").get(0).getAsString().equals("Top Hat"), "SharedCosmetics: told " + said);
            var without = picture("shared-cosmetics-off");
            set("Cosmetics", "Show Others", true);
            said = talk();
            rest(700);
            var with = picture("shared-cosmetics-on");
            int quiet = told.size();
            rest(4000); // under the 10 s of a question without a socket
            expect(told.size() == quiet, "SharedCosmetics: nothing changed, but the client spoke " + (told.size() - quiet) + " times");
            for (String block : new String[] {"glass", "stone", "air"}) { // nobody sees them behind a wall, so they are not drawn
                server.runCommand("fill -4 -60 2 4 -55 2 " + block);
                context.waitTicks(15);
                expect(client(mc -> (boolean) read(visual("SharedCosmetics", "of", new Class<?>[] {java.util.UUID.class}, opponent.getUUID()), "walled")) == block.equals("stone"), "SharedCosmetics: behind " + block);
            }
            // what a friend wears on the back shows also with an elytra, in its place
            server.runOnServer(s -> opponent.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA)));
            context.waitTicks(10);
            rest(700);
            int wings = redAndGreen(with)[0], flying = redAndGreen(picture("shared-cosmetics-elytra"))[0];
            result("SharedCosmetics: red pixels " + wings + ", with an elytra " + flying);
            expect(Math.abs(flying - wings) < wings / 5, "SharedCosmetics: the wings are gone under the elytra, red pixels " + wings + " and " + flying);
            server.runOnServer(s -> opponent.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY));
            looks = "{}"; // the other one closed the game
            talk();
            var gone = picture("shared-cosmetics-closed");
            int[] off = redAndGreen(without), shown = redAndGreen(with), closed = redAndGreen(gone);
            result("SharedCosmetics: asked " + said.get("ask") + ", red and green pixels off " + java.util.Arrays.toString(off) + ", on " + java.util.Arrays.toString(shown) + ", closed " + java.util.Arrays.toString(closed));
            expect(said.getAsJsonArray("ask").toString().contains(id), "SharedCosmetics: asked " + said);
            expect(shown[0] > off[0] + 200 && closed[0] < off[0] + 50, "SharedCosmetics: red pixels " + off[0] + ", " + shown[0] + " and " + closed[0]);
            expect(off[1] > 100 && Math.abs(shown[1] - off[1]) < off[1] / 5, "SharedCosmetics: your own hat, green pixels " + off[1] + " and " + shown[1]);
            on("Cosmetics", false);
            set("Disguise", "Cape", "BI3L Skull (Dark)");
            on("Disguise", true);
            var skull = talk().getAsJsonObject("look");
            expect(skull.get("skull").getAsBoolean() && skull.getAsJsonArray("worn").get(0).getAsString().equals("None"), "Skull alone: " + skull);
            looks = "{\"" + id + "\":{\"look\":" + skull + ",\"dress\":null}}";
            set("Disguise", "Cape", "Original");
            expect(talk().get("look").isJsonNull(), "Skull not removed");
            expect(remoteSkull(), "Remote skull missing");
            looks = "{}";
            talk();
            expect(!remoteSkull(), "Remote skull stuck");
        } finally {
            on("Disguise", false);
            workerUrl(before);
            worker.stop(0);
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            on("Cosmetics", false);
            client(mc -> { module("Cosmetics").resetSettings(); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
        }
    }

    /** A friend shares a red skin and a role; then the staff blocks you, and takes it back. */
    private void online() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(-1.5, FLOOR, 3.5);
        String id = opponent.getUUID().toString().replace("-", ""), hash = "0f".repeat(32), rival = opponent.getGameProfile().name();
        looks = "{}";
        var worker = worker();
        String before = workerUrl("http://127.0.0.1:" + worker.getAddress().getPort());
        // the module of the test itself never goes off
        Module watcher = client(mc -> { Module last = PitufosClient.modules().all().stream().filter(m -> m.name.equals("PacketOrder")).findFirst().orElseThrow(); PitufosClient.modules().all().remove(last); return last; });
        try {
            // as if it had been downloaded before
            var red = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) red.setRGB(x, y, 0xFFE00000);
            var file = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("pitufos-skins").resolve(hash);
            java.nio.file.Files.createDirectories(file.getParent());
            javax.imageio.ImageIO.write(red, "png", file.toFile());

            client(mc -> { dev.pitufos.client.config.Friends.addAndSave(rival); return null; });
            text("FakeRole", "CustomRole", "CEO");
            on("FakeRole", true);
            var said = talk();
            result("Online: told " + said);
            expect(said.getAsJsonArray("friends").toString().contains(id), "Online: the friend is missing in " + said);
            expect(said.getAsJsonObject("dress").getAsJsonObject("role").get("name").getAsString().equals("CEO"), "Online: the role is missing in " + said);
            expect(said.get("look").isJsonNull(), "Online: Cosmetics is off, but " + said);
            on("FakeRole", false);
            on("Fullbright", true); // something is on, so the client shows what others share
            talk();
            String plain = tabName(rival);
            var without = picture("online-real");
            looks = "{\"" + id + "\":{\"look\":null,\"dress\":{\"skin\":\"" + hash + "\",\"slim\":true,\"alias\":\"_xvu\",\"role\":{\"name\":\"Dono\",\"color\":16733525,\"look\":\"[" + "1ff5555".repeat(4) + "\"}}}}";
            talk();
            var with = picture("online-friend");
            int[] off = redAndGreen(without), shown = redAndGreen(with);
            result("Online: tab \"" + plain + "\" and \"" + tabName(rival) + "\", red pixels " + off[0] + " and " + shown[0]);
            expect(!plain.contains("Dono") && tabName(rival).contains("[Dono] _xvu") && !tabName(rival).contains(rival), "Online: tab " + tabName(rival));
            boolean bold = client(mc -> {
                boolean[] found = {false};
                mc.gui.hud.getTabList().getNameForDisplay(mc.getConnection().getPlayerInfo(rival)).visit((style, part) -> {
                    found[0] |= part.contains("Dono") && style.isBold();
                    return java.util.Optional.empty();
                }, net.minecraft.network.chat.Style.EMPTY);
                return found[0];
            });
            expect(bold, "Online: the role of the friend is not bold");
            client(mc -> { dev.pitufos.client.config.Friends.find(rival).on = false; return null; });
            expect(talk().getAsJsonArray("friends").toString().contains(id) && tabName(rival).contains("[Dono] _xvu"), "Online: a friend for a duel no longer shows, " + tabName(rival));
            client(mc -> { dev.pitufos.client.config.Friends.find(rival).on = true; return null; });
            publicConfigs();
            expect(shown[0] - off[0] > 1000, "Online: red pixels of the skin " + off[0] + " and " + shown[0]);
            on("Fullbright", false);
            context.waitTicks(25);
            expect(tabName(rival).equals(plain), "Online: every module is off, but the role shows, on: " + client(mc -> PitufosClient.modules().all().stream().filter(Module::isEnabled).map(m -> m.name).toList()));

            on("Fullbright", true);
            staff = "true";
            sanction = "{\"id\":\"6cdefbf7-b34e-4010-9a9a-9c27e3b1253e\",\"reason\":\"Usou macro fora do evento\",\"until\":" + (System.currentTimeMillis() + 86_400_000) + "}";
            talk();
            String blocked = client(mc -> {
                module("Zoom").toggle();
                var saved = new com.google.gson.JsonObject();
                module("Fullbright").save(saved);
                return PitufosClient.modules().all().stream().filter(Module::isEnabled).map(m -> m.name).toList() + " saved " + saved.get("enabled");
            });
            expect(blocked.equals("[] saved true"), "Online: blocked, but " + blocked);
            picture("online-blocked");
            for (boolean v2 : new boolean[] {false, true}) {
                client(mc -> { dev.pitufos.client.config.GuiSettings.V2.set(v2); return null; });
                context.setScreen(ClickGuiScreen::open);
                context.waitTicks(15);
                rest(400);
                picture("online-menu-" + (v2 ? "v2" : "classic"));
                context.setScreen(() -> null);
            }
            sanction = "null";
            staff = "false";
            talk();
            expect(client(mc -> module("Fullbright").isEnabled() && !module("Zoom").isEnabled()), "Online: the block is over, but the modules are not back");
            // with a real Worker (cloudflare/local.mjs) the test leaves it on, to see the goodbye in its log
            String real = System.getenv("PITUFOS_WORKER");
            if (real != null) {
                before = real;
                workerUrl(real);
                context.waitTicks(80);
                rest(1500);
                // someone else changes: the Worker says so over /watch, and the client asks again at once
                expect(onlineField("socket") != null, "Online: no socket to the Worker");
                long asked = (Long) onlineField("last"), from = System.nanoTime();
                String body = "{\"uuid\":\"" + id + "\",\"look\":\"{\\\"name\\\":\\\"x\\\",\\\"discord\\\":null,\\\"discordName\\\":null,\\\"look\\\":null,\\\"dress\\\":null,\\\"friends\\\":[],\\\"ask\\\":[]}\"}";
                try {
                    java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(real + "/sync"))
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
                while ((Long) onlineField("last") == asked && System.nanoTime() - from < 8_000_000_000L) context.waitTicks(1);
                long took = (System.nanoTime() - from) / 1_000_000;
                result("Online: a change reached the client in " + took + " ms");
                expect(took < 3000, "Online: the notice took " + took + " ms");
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            looks = "{}";
            sanction = "null";
            staff = "false";
            workerUrl(before);
            worker.stop(0);
            on("FakeRole", false);
            on("Fullbright", false);
            text("FakeRole", "CustomRole", "");
            client(mc -> { dev.pitufos.client.config.Friends.removeAndSave(rival); PitufosClient.modules().all().add(watcher); return null; });
        }
    }

    /** One config goes to everyone and comes back, both times without the texts of its player. */
    private void publicConfigs() {
        String secret = "https://discord.com/api/webhooks/1/secret";
        text("SpawnerProtect", "Discord Webhook", secret);
        text("Disguise", "Name", "Nobody");
        set("Zoom", "Zoom", 2.26);
        client(mc -> { dev.pitufos.client.config.Profiles.save("Shared One"); return null; });
        List<String> heard = java.util.Collections.synchronizedList(new ArrayList<>());
        client(mc -> { dev.pitufos.client.config.PublicConfigs.publish("Shared One", heard::add); return null; });
        for (int i = 0; i < 100 && shared == null; i++) context.waitTick();
        expect(shared != null && shared.toString().contains("2.26") && !shared.toString().contains("secret") && !shared.toString().contains("Nobody"), "PublicConfigs: published " + shared);
        // whoever wrote this one did not keep to the rules
        var modules = shared.getAsJsonObject("data").getAsJsonObject("modules");
        modules.add("Self Destruct", com.google.gson.JsonParser.parseString("{\"enabled\":true}"));
        modules.getAsJsonObject("SpawnerProtect").getAsJsonObject("settings").addProperty("Discord Webhook", secret);

        for (boolean v2 : new boolean[] {false, true}) {
            client(mc -> { dev.pitufos.client.config.GuiSettings.V2.set(v2); return null; });
            context.setScreen(ClickGuiScreen::open);
            context.waitTicks(5);
            client(mc -> {
                for (String[] call : new String[][] {{"setDrawer", "Drawer", "CONFIGS"}, {"configsTab", "ConfigTab", "PUBLIC"}}) try {
                    var type = Class.forName(ClickGuiScreen.class.getName() + "$" + call[1]);
                    var method = ClickGuiScreen.class.getDeclaredMethod(call[0], type);
                    method.setAccessible(true);
                    method.invoke(mc.gui.screen(), java.util.Arrays.stream(type.getEnumConstants()).filter(c -> c.toString().equals(call[2])).findFirst().orElseThrow());
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
                return null;
            });
            context.waitTicks(15);
            rest(900);
            picture("configs-public-" + (v2 ? "v2" : "classic"));
        }
        var found = client(mc -> List.copyOf(dev.pitufos.client.config.PublicConfigs.found()));
        expect(found.size() == 1 && found.getFirst().downloads() == 7, "PublicConfigs: listed " + found);
        context.setScreen(() -> null);
        heard.clear();
        client(mc -> { dev.pitufos.client.config.PublicConfigs.download(found.getFirst(), heard::add); return null; });
        for (int i = 0; i < 100 && heard.isEmpty(); i++) context.waitTick();
        boolean kept = client(mc -> {
            boolean there = dev.pitufos.client.config.Profiles.load("Shared One 2");
            return there && ((dev.pitufos.client.setting.NumberSetting) module("Zoom").settings.stream().filter(s -> s.name.equals("Zoom")).findFirst().orElseThrow()).dbl() == 2.26;
        });
        String hook = client(mc -> module("SpawnerProtect").settings.stream().filter(s -> s.name.equals("Discord Webhook")).findFirst().orElseThrow().save().getAsString());
        result("PublicConfigs: " + heard + ", settings back " + kept + ", webhook \"" + hook + "\"");
        expect(kept && hook.isEmpty() && client(mc -> !module("Self Destruct").isEnabled()), "PublicConfigs: taken in " + heard + ", webhook " + hook);
        client(mc -> { for (String name : new String[] {"Shared One", "Shared One 2"}) dev.pitufos.client.config.Profiles.delete(name); return null; });
        on("Fullbright", true);
    }

    private static int[] redAndGreen(java.awt.image.BufferedImage image) {
        int[] count = new int[2];
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int c = image.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            if (r > 60 && r > 3 * g && r > 3 * b) count[0]++;
            if (g > 60 && g > 3 * r && g > 3 * b) count[1]++;
        }
        return count;
    }

    private void santaHat() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(40, FLOOR, 40);
        var camera = client(mc -> mc.options.getCameraType());
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return null; });
        context.getInput().pressKey(GLFW.GLFW_KEY_F1); // a fading chat line is no goggles
        on("Cosmetics", true);
        try {
            wear("Santa Hat", "None", "None");
            rest(800);
            var hat = picture("santa-hat");
            wear("Santa Hat", "Ski Goggles", "None");
            rest(700);
            var visor = picture("santa-visor");
            wear("Top Hat", "Ski Goggles", "None");
            rest(700);
            var other = picture("santa-other");
            expect(added(hat, visor) < added(hat, other) / 2, "Santa Hat: the goggles show under it");
            context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT);
            context.waitTicks(8);
            shot("santa-sneak");
            context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        } finally {
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            on("Cosmetics", false);
            client(mc -> { module("Cosmetics").resetSettings(); mc.options.setCameraType(camera); return null; });
        }
    }

    /** Calls a package-private static method of the visual modules. */
    private static Object visual(String type, String name, Class<?>[] parameters, Object... arguments) {
        try {
            var method = Class.forName("dev.pitufos.client.modules.visual." + type).getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method.invoke(null, arguments);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Hats in every size, also over a helmet: they sit on the head, neither over it nor inside it. */
    private void hatSizes() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(40, FLOOR, 40);
        server.runCommand("time set noon");
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        int fov = client(mc -> { int real = mc.options.fov().get(); mc.options.fov().set(30); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); return real; });
        on("Cosmetics", true);
        try {
            for (String[] outfit : new String[][] {{"Top Hat", "None"}, {"Santa Hat", "None"}, {"Seal Hat", "None"}, {"None", "Ski Goggles"}}) {
                wear(outfit[0], outfit[1], "None");
                for (int size : new int[] {50, 80, 100, 150, -100}) { // below 0: with a helmet
                    onServer(me -> me.setItemSlot(EquipmentSlot.HEAD, size < 0 ? new ItemStack(Items.IRON_HELMET) : ItemStack.EMPTY));
                    set("Cosmetics", (outfit[0].equals("None") ? outfit[1] : outfit[0]) + " Size", Math.abs(size));
                    context.waitTicks(5);
                    rest(650);
                    shot("size-" + (outfit[0] + outfit[1]).replace("None", "").replace(" ", "") + "-" + (size < 0 ? "helmet" : "%03d".formatted(size)));
                }
            }
        } finally {
            onServer(me -> me.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
            on("Cosmetics", false);
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            client(mc -> { module("Cosmetics").resetSettings(); mc.options.fov().set(fov); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
        }
    }

    /** The pixel-painted ones on someone else, from all sides, and from where the coarser twin is worn. */
    private void pixelSet() {
        reset(START, 0, 0);
        health(20, 20);
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        int fov = client(mc -> { int real = mc.options.fov().get(); mc.options.fov().set(40); return real; });
        on("Cosmetics", true);
        wear("None", "None", "None");
        server.runCommand("time set noon");
        String id = opponent.getUUID().toString().replace("-", "");
        try {
            for (String[] outfit : new String[][] {{"Santa Hat", "None"}, {"Seal Hat", "None"}, {"None", "Easter Feather Wings"}, {"Santa Hat", "None", "3"}}) {
                var looks = com.google.gson.JsonParser.parseString("{\"" + id + "\":{\"look\":{\"worn\":[\"" + outfit[0] + "\",\"None\",\"" + outfit[1] + "\"],\"colors\":null,\"size\":100,\"wingSpeed\":100,\"hideCape\":true"
                    + (outfit.length > 2 ? ",\"pets\":" + outfit[2] : "") + "}}}").getAsJsonObject();
                client(mc -> visual("SharedCosmetics", "heard", new Class<?>[] {com.google.gson.JsonObject.class, List.class}, looks, List.of(opponent.getUUID())));
                String name = "pixel-" + (outfit.length > 2 ? "MiniMe" : (outfit[0] + outfit[1]).replace("None", "").replace(" ", ""));
                for (int angle : new int[] {180, 145, 90, 30, 0, 1000}) {
                    float yaw = angle == 1000 ? 145 : angle;
                    server.runOnServer(s -> { opponent.snapTo(START.x, FLOOR, START.z + (angle == 1000 ? 8 : 4.4), yaw, 0); opponent.setYHeadRot(yaw); });
                    context.waitTicks(10);
                    client(mc -> { var shown = (net.minecraft.world.entity.LivingEntity) mc.level.getEntity(opponent.getId()); shown.yBodyRot = shown.yBodyRotO = yaw; return null; });
                    rest(300);
                    shot(name + (angle == 1000 ? "-far" : "-" + angle));
                }
            }
        } finally {
            on("Cosmetics", false);
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            client(mc -> { module("Cosmetics").resetSettings(); mc.options.fov().set(fov); return null; });
        }
    }

    private boolean remoteSkull() {
        return client(mc -> {
            var player = (net.minecraft.client.player.AbstractClientPlayer) mc.level.getPlayerByUUID(opponent.getUUID());
            var cape = player.getSkin().cape();
            return cape != null && cape.texturePath().getPath().endsWith("skull_dark.png");
        });
    }

    private void skullCape() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(40, FLOOR, 40);
        var camera = client(mc -> mc.options.getCameraType());
        int fov = client(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            int old = mc.options.fov().get();
            mc.options.fov().set(35);
            return old;
        });
        on("Disguise", true);
        try {
            context.waitTicks(10);
            var plain = picture("skull-original");
            set("Disguise", "Cape", "BI3L Skull (Dark)");
            context.waitTicks(10);
            var skull = picture("skull-dark");
            double delta = added(plain, skull) + added(skull, plain);
            expect(delta > .05, "Skull cape missing");
            on("Cosmetics", true);
            wear("Seal Hat", "None", "Easter Feather Wings");
            set("Cosmetics", "Hide Cape", false);
            set("Cosmetics", "Shoulder", "Mini-Me");
            rest(750);
            shot("skull-outfit");
            on("Cosmetics", false);
            set("Disguise", "Cape", "Original");
            context.waitTicks(10);
            var restored = picture("skull-restored");
            expect(added(plain, restored) + added(restored, plain) < delta, "Skull cape still visible");
        } finally {
            on("Disguise", false);
            on("Cosmetics", false);
            client(mc -> {
                module("Disguise").resetSettings();
                module("Cosmetics").resetSettings();
                mc.options.setCameraType(camera);
                mc.options.fov().set(fov);
                return null;
            });
        }
    }

    private void cosmetics() {
        reset(START, 0, 0);
        health(20, 20); // a thousand hearts cover the view
        opponentAt(40, FLOOR, 40);
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        int fov = client(mc -> { int real = mc.options.fov().get(); mc.options.fov().set(40); return real; });
        context.waitTicks(5);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (var view : new net.minecraft.client.CameraType[] {net.minecraft.client.CameraType.THIRD_PERSON_BACK, net.minecraft.client.CameraType.THIRD_PERSON_FRONT}) {
            String side = view.isMirrored() ? "front" : "back";
            client(mc -> { mc.options.setCameraType(view); mc.player.setYRot(-35); return null; });
            on("Cosmetics", false);
            context.waitTicks(5);
            var bare = picture("cosmetics-none-" + side);
            on("Cosmetics", true);
            wear("None", "None", "None");
            set("Cosmetics", "Shoulder", "Mini-Me");
            context.waitTicks(5);
            var twin = picture("mini-me-" + side);
            expect(added(bare, twin) + added(twin, bare) > 0.05, "Mini-Me missing " + side);
            set("Cosmetics", "Mini-Me Side", "Both");
            wear("Fox Ears", "Ski Goggles", "Angel Wings");
            rest(700);
            shot("mini-me-pair-" + side);
            set("Cosmetics", "Shoulder", "None");
            for (String[] outfit : OUTFITS) {
                wear(outfit);
                rest(650); // until it has settled
                seen.addAll(List.of(outfit));
                var dressed = picture("cosmetics-" + outfit[0].replace(" ", "") + "-" + side);
                double change = added(bare, dressed) + added(dressed, bare);
                expect(change > 0.05, "Cosmetics: " + outfit[0] + " from the " + side + " changes only " + change);
            }
        }
        for (Setting<?> row : module("Cosmetics").settings) if (row instanceof dev.pitufos.client.setting.ModeSetting mode && !mode.name.equals("Shoulder") && !mode.name.equals("Mini-Me Side"))
            for (String name : mode.modes) expect(seen.contains(name), "Cosmetics: no picture of " + name);
        // what moves: standing, running and falling
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); return null; });
        for (String[] outfit : new String[][] {{"Bunny Ears", "None", "Dragon Wings"}, {"Satellite Dish", "None", "Mecha Wings"}, {"Halo", "None", "Angel Wings"}, {"Seal Hat", "None", "Easter Feather Wings"}, {"None", "None", "Backpack"}, {"None", "None", "Quiver"}}) {
            String name = "cosmetics-moves-" + outfit[2].replace(" ", "");
            teleport(START, 0, 0);
            wear(outfit);
            for (int i = 0; i < 4; i++) {
                rest(800);
                shot(name + "-stand" + i);
            }
            context.getInput().holdKey(o -> o.keyUp);
            context.getInput().holdKey(o -> o.keySprint);
            rest(700);
            for (int i = 0; i < 4; i++) {
                rest(200);
                shot(name + "-run" + i);
            }
            context.getInput().releaseKey(o -> o.keySprint);
            context.getInput().releaseKey(o -> o.keyUp);
            teleport(START.add(0, 150, 0), 0, 0);
            rest(900);
            shot(name + "-fall");
            onServer(me -> me.resetFallDistance());
            teleport(START, 0, 0);
            context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT);
            rest(900);
            shot(name + "-sneak");
            context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT);
            expect(client(mc -> mc.player.isAlive()), "Cosmetics: the player died");
        }
        flight();
        paintedWhole();
        // over armor, sneaking, in the inventory, with an own cape and colors
        onServer(me -> {
            me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        });
        for (int i = 0; i < 3; i++) {
            wear(OUTFITS[i]);
            rest(650);
            shot("cosmetics-armor-" + i);
        }
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); mc.player.setYRot(-50); return null; });
        context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        rest(650);
        shot("cosmetics-sneak");
        context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        for (String piece : OUTFITS[2]) if (!piece.equals("None")) set("Cosmetics", piece + " Custom Colors", true);
        client(mc -> { mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); return null; });
        context.waitTicks(4);
        shot("cosmetics-inventory");
        client(mc -> { mc.gui.setScreen(null); return null; });
        onServer(me -> {
            me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
            me.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        });
        wear("None", "None", "None");
        client(mc -> { mc.options.fov().set(fov); mc.player.setYRot(0); return null; });
        context.waitTicks(15);
        var plain = picture("cosmetics-cape-off");
        var cape = new java.awt.image.BufferedImage(64, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) for (int y = 0; y < 32; y++) cape.setRGB(x, y, 0xFFFF40FF);
        java.io.File png = new java.io.File("test-cape.png");
        try { javax.imageio.ImageIO.write(cape, "png", png); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        set("Cosmetics", "Own Cape", png.getAbsolutePath());
        context.waitTicks(20);
        double light = added(plain, picture("cosmetics-cape-on"));
        png.delete();
        expect(light > 0.1, "Cosmetics: the own cape adds only " + light);
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        result("Cosmetics: " + (seen.size() - 1) + " worn, own cape adds " + light);
        client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); module("Cosmetics").setEnabled(false); module("Cosmetics").resetSettings(); return null; });
    }

    /** What is on the back takes the place of the elytra; wings beat while you fly with it. */
    private void flight() {
        onServer(me -> me.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA)));
        context.waitTicks(5); // until the client has it
        for (String back : new String[] {"Angel Wings", "Easter Feather Wings", "Dragon Wings", "Mecha Wings", "Backpack", "Quiver"}) {
            wear("None", "None", back);
            teleport(START.add(0, 120, 0), 0, 0);
            context.getInput().holdKey(o -> o.keyJump);
            context.waitTicks(2);
            context.getInput().releaseKey(o -> o.keyJump);
            rest(600);
            expect(client(mc -> mc.player.isFallFlying()), "Cosmetics: no flight with " + back);
            boolean elytra = client(mc -> !((net.minecraft.client.renderer.entity.state.AvatarRenderState) mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1)).chestEquipment.isEmpty());
            expect(!elytra, "Cosmetics: the elytra hides " + back);
            for (int i = 0; i < 5; i++) {
                shot("cosmetics-fly-" + back.replace(" ", "") + i);
                rest(210);
            }
        }
        onServer(me -> { me.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY); me.resetFallDistance(); });
        teleport(START, 0, 0);
        result("Cosmetics: the back item takes the place of the elytra in flight");
    }

    /** The own color reaches all feathers, not only the long ones. */
    private void paintedWhole() {
        wear("None", "None", "None");
        rest(300);
        var bare = picture("cosmetics-color-none");
        set("Cosmetics", "Angel Wings Custom Colors", true);
        for (String color : new String[] {"#FF0000", "#000000"}) {
            set("Cosmetics", "Angel Wings Color", color);
            wear("None", "None", "Angel Wings");
            rest(800);
            var painted = picture("cosmetics-color-" + color.substring(1));
            int wing = 0, right = 0;
            for (int y = 0; y < bare.getHeight(); y++) for (int x = 0; x < bare.getWidth(); x++) {
                int p = bare.getRGB(x, y), q = painted.getRGB(x, y), red = q >> 16 & 255, other = Math.max(q >> 8 & 255, q & 255);
                if (Math.abs(red - (p >> 16 & 255)) + Math.abs((q >> 8 & 255) - (p >> 8 & 255)) + Math.abs((q & 255) - (p & 255)) < 90) continue;
                wing++;
                if (color.equals("#FF0000") ? red > other + 40 : Math.max(red, other) < 90) right++;
            }
            double share = (double) right / Math.max(1, wing);
            result("Cosmetics: " + color + " reaches " + share + " of the wings");
            expect(wing > 2000 && share > 0.93, "Cosmetics: " + color + " reaches only " + share + " of " + wing + " pixels");
        }
        set("Cosmetics", "Angel Wings Custom Colors", false);
    }

    private java.awt.image.BufferedImage picture(String name) {
        try { return javax.imageio.ImageIO.read(context.takeScreenshot(name).toFile()); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    /** Light the second picture has on top of the first, per pixel of the right half. */
    private static double added(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b) {
        long sum = 0;
        for (int y = 0; y < a.getHeight(); y++) for (int x = a.getWidth() / 2; x < a.getWidth(); x++) {
            int p = a.getRGB(x, y), q = b.getRGB(x, y), d = 0;
            for (int s = 0; s < 24; s += 8) d += (q >> s & 255) - (p >> s & 255);
            if (d > 0) sum += d;
        }
        return (double) sum / (a.getWidth() / 2 * a.getHeight());
    }

    private void knife() {
        reset(START, 0, 0);
        health(20, 20); // a thousand hearts cover the view
        give(0, Items.DIAMOND_SWORD);
        give(1, Items.NETHERITE_SWORD);
        give(2, Items.IRON_AXE);
        for (String skin : new String[] {"Butterfly", "Karambit", "Karambit | Urban Masked", "Katana", "None"}) {
            set("CS Knife", "Knife Skin", skin);
            on("CS Knife", true);
            context.waitTicks(25);
            String file = "knife-" + skin.toLowerCase(Locale.ROOT).replace(" | ", "-").replace(' ', '-');
            context.takeScreenshot(file);
            for (var view : new net.minecraft.client.CameraType[] {net.minecraft.client.CameraType.THIRD_PERSON_BACK, net.minecraft.client.CameraType.THIRD_PERSON_FRONT}) {
                // the body stays behind the head by up to 50 degrees, which shows the hand from the side
                client(mc -> { mc.options.setCameraType(view); mc.player.setYRot(view.isMirrored() ? 0 : -50); return null; });
                context.waitTicks(3);
                String from = file + (view.isMirrored() ? "-f5-front" : "-f5-back");
                context.takeScreenshot(from);
                for (String style : new String[] {"Classic", "Twirl"}) {
                    set("CS Knife", "Inspect", style);
                    context.getInput().pressKey(GLFW.GLFW_KEY_H);
                    context.waitTicks(8);
                    context.takeScreenshot(from + "-" + style.toLowerCase(Locale.ROOT) + "-1");
                    expect((float) read(module("CS Knife"), "lifted") > 0.9f, "CS Knife: the arm stays down in F5 with " + skin);
                    context.waitTicks(6); // half a turn further than the first picture
                    context.takeScreenshot(from + "-" + style.toLowerCase(Locale.ROOT) + "-2");
                    context.waitTicks(54);
                }
            }
            client(mc -> { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.player.setYRot(0); return null; });
            for (String style : new String[] {"Classic", "Twirl"}) {
                set("CS Knife", "Inspect", style);
                context.getInput().pressKey(GLFW.GLFW_KEY_H);
                context.waitTicks(8);
                expect(read(module("CS Knife"), "clip") != null, "CS Knife: no " + style + " inspect with " + skin);
                context.takeScreenshot(file + "-" + style.toLowerCase(Locale.ROOT) + "-1");
                context.waitTicks(14);
                context.takeScreenshot(file + "-" + style.toLowerCase(Locale.ROOT) + "-2");
                context.waitTicks(55);
                expect(read(module("CS Knife"), "clip") == null, "CS Knife: the " + style + " inspect never ends");
            }
            context.getInput().pressMouse(0);
            context.waitTicks(2);
            context.takeScreenshot(file + "-swing");
            context.waitTicks(10);
            on("CS Knife", false);
        }
        set("CS Knife", "Knife Skin", "Butterfly");
        on("CS Knife", true);
        select(1);
        context.waitTicks(4);
        context.takeScreenshot("knife-deploy");
        context.waitTicks(20);
        context.takeScreenshot("knife-netherite");
        select(2);
        context.waitTicks(20);
        context.takeScreenshot("knife-axe");
        select(0);
        set("CS Knife", "Knife Skin", "Karambit");
        context.waitTicks(25);
        var plain = picture("knife-shader-off");
        set("Item Shader", "Item Outline", false);
        on("Item Shader", true);
        context.waitTicks(3);
        var glint = picture("knife-shader-glint");
        set("Item Shader", "Item Outline", true);
        context.waitTicks(3);
        double glow = added(plain, glint), line = added(glint, picture("knife-shader-outline"));
        result("CS Knife: Item Shader adds %.2f light, its outline %.2f".formatted(glow, line));
        expect(glow > 0.1 && line > 0.05, "CS Knife: Item Shader does nothing on the knife");
        on("Item Shader", false);
        on("CS Knife", false);
        result("CS Knife: skins, inspects and deploy played");
    }

    private void moves() {
        int[] jumps = new int[2], blocks = new int[2];
        for (int i = 0; i < 2; i++) {
            reset(START, 0, 0);
            set("No Jump Delay", "Variance", 0);
            on("No Jump Delay", i == 1);
            server.runCommand("fill -2 -58 -2 2 -58 2 stone"); // a low ceiling: back on the ground after a few ticks
            context.waitTicks(5);
            context.getInput().holdKey(o -> o.keyJump);
            boolean ground = true;
            for (int t = 0; t < 60; t++) {
                context.waitTick();
                boolean now = client(mc -> mc.player.onGround());
                if (ground && !now) jumps[i]++;
                ground = now;
            }
            context.getInput().releaseKey(o -> o.keyJump);
            server.runCommand("fill -2 -58 -2 2 -58 2 air");
            on("No Jump Delay", false);

            reset(START, 0, 60);
            give(0, new ItemStack(Items.EXPERIENCE_BOTTLE, 64));
            on("Fast Use", i == 1);
            context.waitTicks(5);
            context.getInput().holdMouse(1);
            context.waitTicks(20);
            context.getInput().releaseMouse(1);
            context.waitTicks(3);
            blocks[i] = 64 - server.computeOnServer(s -> me(s).getInventory().getItem(0).getCount());
            on("Fast Use", false);
        }
        double[] speed = new double[3];
        for (int i = 0; i < 3; i++) { // off, only out of water, twice as strong
            reset(START, 0, -30);
            opponentAt(12, FLOOR, 12); // a spin that hits someone turns around at a fifth of its speed
            give(0, enchanted(Items.TRIDENT, Enchantments.RIPTIDE, 1));
            set("Trident Boost", "Boost", i == 2 ? 2 : 1);
            set("Trident Boost", "Out Of Water", true);
            on("Trident Boost", i > 0);
            context.waitTicks(5);
            context.getInput().holdMouse(1);
            context.waitTicks(15);
            context.getInput().releaseMouse(1);
            for (int t = 0; t < 4; t++) {
                context.waitTick();
                speed[i] = Math.max(speed[i], client(mc -> mc.player.getDeltaMovement().length()));
            }
            on("Trident Boost", false);
            context.waitTicks(40);
        }
        result("Moves: trident speed off %.2f, dry %.2f, 2x %.2f".formatted(speed[0], speed[1], speed[2]));
        expect(speed[0] < 0.2 && speed[1] > 0.8 && speed[2] > speed[1] * 1.6, "Trident Boost: speeds " + java.util.Arrays.toString(speed));
        result("Moves: jumps " + jumps[0] + " and " + jumps[1] + ", bottles " + blocks[0] + " and " + blocks[1]);
        expect(jumps[1] > jumps[0], "No Jump Delay: jumps " + jumps[0] + " and " + jumps[1]);
        expect(blocks[1] > blocks[0] * 2, "Fast Use: bottles " + blocks[0] + " and " + blocks[1]);

        // blocks in the other hand count as blocks, and Variance adds up to its value
        give(0, Items.NETHERITE_SWORD);
        server.runOnServer(s -> me(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE, 64)));
        context.waitTicks(3);
        set("Fast Use", "Items", false);
        on("Fast Use", true);
        int offhand = client(mc -> FastUse.delay(4));
        set("Fast Use", "Variance", 150);
        var pauses = client(mc -> java.util.stream.IntStream.range(0, 200).map(n -> FastUse.delay(4)).summaryStatistics());
        set("Fast Use", "Variance", 0);
        set("Fast Use", "Blocks", false);
        int neither = client(mc -> FastUse.delay(4));
        set("Fast Use", "Blocks", true);
        set("Fast Use", "Items", true);
        on("Fast Use", false);
        expect(offhand == 1 && pauses.getMin() == 1 && pauses.getMax() == 4 && neither == 4,
            "Fast Use: offhand " + offhand + ", with Variance " + pauses + ", with both off " + neither);
    }

    /** Every mode climbs while jump is held, holds or falls as it says after, and leaves nothing behind when it goes off. */
    private void fly() {
        for (String mode : new String[] {"Vanilla", "3D", "Jetpack", "Glide"}) {
            reset(START, 0, 0);
            set("Fly", "Mode", mode);
            on("Fly", true);
            context.waitTicks(2);
            context.getInput().holdKeyFor(o -> o.keyJump, 20);
            double up = client(mc -> mc.player.getY()) - FLOOR;
            context.waitTicks(10);
            double from = client(mc -> mc.player.getY());
            context.waitTicks(20);
            double fell = from - client(mc -> mc.player.getY());
            on("Fly", false);
            context.waitTicks(80);
            boolean clean = client(mc -> mc.player.onGround() && !mc.player.getAbilities().flying && !mc.player.getAbilities().mayfly && mc.player.getAbilities().getFlyingSpeed() == 0.05f);
            result("Fly, %s: up %.2f in 20 ticks, then down %.2f in 20, back to normal %b".formatted(mode, up, fell, clean));
            boolean held = switch (mode) {
                case "Glide" -> Math.abs(fell - 2) < 0.3; // Descend, 0.1 a tick
                case "Jetpack" -> fell > 3;
                default -> Math.abs(fell) < 0.5;
            };
            expect(up > 3 && held && clean, "Fly, " + mode + ": up " + up + ", then down " + fell + ", back to normal " + clean);
        }
        set("Fly", "Mode", "Creative");
        on("Fly", true);
        context.waitTicks(3);
        boolean may = client(mc -> mc.player.getAbilities().mayfly);
        on("Fly", false);
        boolean still = client(mc -> mc.player.getAbilities().mayfly);
        set("Fly", "Mode", "Vanilla");
        expect(may && !still, "Fly, Creative: may fly " + may + ", after " + still);
    }

    private int particles() { return client(mc -> Integer.parseInt(mc.particleEngine.countParticles().replaceAll(".*\\D", ""))); }

    /** Enchantments on the name tags, the tag where a pearl lands, how long hit particles stay. */
    private void overlays() {
        reset(START, 0, 0);
        health(20, 20);
        opponentAt(0.5, FLOOR, 3.5);
        ItemStack helmet = enchanted(Items.NETHERITE_HELMET, Enchantments.PROJECTILE_PROTECTION, 4), chest = enchanted(Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 4),
            boots = enchanted(Items.NETHERITE_BOOTS, Enchantments.MENDING, 1);
        server.runOnServer(s -> {
            opponent.setItemSlot(EquipmentSlot.HEAD, helmet);
            opponent.setItemSlot(EquipmentSlot.CHEST, chest);
            opponent.setItemSlot(EquipmentSlot.FEET, boots);
        });
        aim(shown());
        on("Nametags", true);
        context.waitTicks(10);
        String labels = client(mc -> read(((List<?>) read(module("Nametags"), "tags")).getFirst(), "labels").toString());
        context.takeScreenshot("nametags-enchantments");
        set("Nametags", "Enchantments", false);
        context.waitTicks(2);
        String none = client(mc -> read(((List<?>) read(module("Nametags"), "tags")).getFirst(), "labels").toString());
        module("Nametags").resetSettings();
        on("Nametags", false);
        result("Nametags: enchantments " + labels + ", off " + none);
        expect(labels.equals("[[PP4], [Pro4], [Men]]") && none.equals("[[], [], []]"), "Nametags: enchantments " + labels + ", off " + none);

        // The tag says how long the pearl still flies; count it.
        opponentAt(-3, FLOOR, 5);
        teleport(START, 0, 0);
        on("Trajectories", true);
        server.runOnServer(s -> {
            var pearl = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl(s.overworld(), opponent, new ItemStack(Items.ENDER_PEARL));
            pearl.setPos(-3, FLOOR + 2, 5);
            pearl.setDeltaMovement(0.12, 0.5, 0.2);
            s.overworld().addFreshEntity(pearl);
        });
        context.waitTicks(5);
        String tag = client(mc -> String.valueOf(((List<?>) read(module("Trajectories"), "landings")).stream().findFirst().orElse(null)));
        context.takeScreenshot("trajectory-landing-tag");
        int flown = 0;
        while (flown < 100 && client(mc -> !((List<?>) read(module("Trajectories"), "landings")).isEmpty())) {
            context.waitTick();
            flown++;
        }
        on("Trajectories", false);
        result("Trajectories: tag \"" + tag + "\", the pearl was gone after " + flown + " ticks");
        expect(tag.matches("Opponent  \\d+\\.\\ds") && Math.abs(Double.parseDouble(tag.replaceAll(".*  |s", "")) * 20 - flown) <= 4, "Trajectories: tag " + tag + ", landed after " + flown + " ticks");

        opponentAt(0.5, FLOOR, 3.5);
        aim(shown());
        set("Hit Particles", "Amount", 40);
        on("Hit Particles", true);
        int[] left = new int[2];
        for (int i = 0; i < 2; i++) {
            set("Hit Particles", "Lifetime", i * 3000);
            context.waitTicks(80);
            context.getInput().pressMouse(0);
            context.waitTicks(30); // vanilla's own crit particles are gone by then
            left[i] = particles();
        }
        result("Hit Particles: left after 30 ticks " + left[0] + ", with a lifetime of 3000 ms " + left[1]);
        expect(left[0] < 10 && left[1] >= 40, "Hit Particles: lifetime, " + left[0] + " and " + left[1] + " left");
        int[] pop = new int[2];
        set("Hit Particles", "Lifetime", 1000);
        for (int i = 0; i < 2; i++) {
            set("Hit Particles", "Totem Pop", i == 1);
            context.waitTicks(110); // the totem's own particles last 100
            server.runOnServer(s -> { opponent.setHealth(20); opponent.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING)); });
            int before = particles();
            server.runCommand("damage Opponent 5000 minecraft:generic");
            context.waitTicks(3);
            pop[i] = particles() - before;
        }
        context.takeScreenshot("hit-particles-pop");
        on("Hit Particles", false);
        module("Hit Particles").resetSettings();
        result("Hit Particles: a totem pop draws " + pop[0] + ", with the module's burst " + pop[1]);
        expect(pop[0] > 0 && pop[1] >= pop[0] + 50, "Hit Particles: totem pop " + pop[0] + " and " + pop[1]);
    }

    /** Pixels that clearly differ between two pictures. */
    private static int differ(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b) {
        int n = 0;
        for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
            int p = a.getRGB(x, y), q = b.getRGB(x, y), d = 0;
            for (int s = 0; s < 24; s += 8) d += Math.abs((q >> s & 255) - (p >> s & 255));
            if (d > 60) n++;
        }
        return n;
    }

    /** What {@code on} changes on the screen has to be more than what changes by itself. */
    private void changes(String name, int least, Runnable on) {
        String file = "screen-" + name.toLowerCase(Locale.ROOT).replace(' ', '-');
        var before = picture(file + "-off");
        context.waitTicks(5);
        int noise = differ(before, picture(file + "-off"));
        on.run();
        context.waitTicks(5);
        int changed = differ(before, picture(file + "-on"));
        result(name + ": pixels changed " + changed + ", by themselves " + noise);
        expect(changed > noise * 2 + least, name + ": changes " + changed + " pixels, " + noise + " change by themselves");
    }

    private void screen() {
        reset(START, 0, 60);
        server.runCommand("fill -3 -60 -3 3 -56 3 stone hollow");
        teleport(new Vec3(0.5, FLOOR + 1, 0.5), 0, 0);
        context.waitTicks(20);
        changes("Fullbright", 5000, () -> on("Fullbright", true));
        on("Fullbright", false);

        reset(START, 0, 20);
        server.runCommand("effect give @a minecraft:blindness 100 0 true");
        context.waitTicks(40);
        changes("No Blindness", 5000, () -> on("No Blindness / No Nausea", true));
        on("No Blindness / No Nausea", false);
        server.runCommand("effect clear @a");

        reset(START, 0, 80);
        ItemStack worn = new ItemStack(Items.DIAMOND_SWORD), fresh = new ItemStack(Items.DIAMOND_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 20);
        give(3, worn);
        give(5, fresh);
        context.waitTicks(20);
        changes("Item Highlight", 40, () -> on("Item Highlight", true));
        on("Item Highlight", false);
        changes("Module List", 200, () -> on("Module List", true));
        changes("Streamer Mode", 200, () -> on("Streamer Mode", true));
        on("Module List", false);
        on("Streamer Mode", false);

        String[] line = new String[2];
        for (int i = 0; i < 2; i++) {
            on("Durability Numbers", i == 1);
            line[i] = client(mc -> mc.player.getInventory().getItem(3).getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, net.minecraft.world.item.TooltipFlag.NORMAL)
                .stream().map(net.minecraft.network.chat.Component::getString).filter(t -> t.startsWith("Durability")).findFirst().orElse("none"));
        }
        on("Durability Numbers", false);
        result("Durability Numbers: off " + line[0] + ", on " + line[1]);
        expect(line[0].equals("none") && line[1].equals("Durability: 20 / 1561 (1%)"), "Durability Numbers: off " + line[0] + ", on " + line[1]);
    }

    private void optimizer() {
        reset(START, 0, 80);
        int[] flames = new int[2];
        for (int i = 0; i < 2; i++) {
            set("Render Optimizer", "Particles", i == 1);
            on("Render Optimizer", i == 1);
            context.waitTicks(60);
            server.runCommand("particle minecraft:flame 0.5 -58 3.5 1 1 1 0 100 force");
            context.waitTicks(3);
            flames[i] = particles();
        }
        set("Render Optimizer", "Particles", false);
        on("Render Optimizer", false);
        result("Render Optimizer: particles " + flames[0] + ", removed " + flames[1]);
        expect(flames[0] >= 90 && flames[1] == 0, "Render Optimizer: particles " + flames[0] + " and " + flames[1]);

        server.runCommand("scoreboard objectives add looks dummy \"Looks\"");
        server.runCommand("scoreboard players set line looks 1");
        server.runCommand("scoreboard objectives setdisplay sidebar looks");
        context.waitTicks(10);
        changes("No Scoreboard", 100, () -> { set("Render Optimizer", "No Scoreboard", true); on("Render Optimizer", true); });
        server.runCommand("scoreboard objectives remove looks");
        on("Render Optimizer", false);
        server.runCommand("title @a times 0 400 0");
        server.runCommand("title @a title \"LOOKS\"");
        context.waitTicks(10);
        changes("No Title", 100, () -> { set("Render Optimizer", "No Title", true); on("Render Optimizer", true); });
        server.runCommand("title @a reset");
        on("Render Optimizer", false);

        boolean[] gone = new boolean[2];
        for (int i = 0; i < 2; i++) {
            reset(START, 0, 0);
            server.runCommand("summon minecraft:end_crystal 0.5 -60 2.5");
            set("Render Optimizer", "Crystal Optimize", i == 1);
            on("Render Optimizer", i == 1);
            context.waitTicks(5);
            gone[i] = client(mc -> {
                for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal crystal) {
                    mc.gameMode.attack(mc.player, crystal);
                    return mc.level.getEntity(crystal.getId()) == null;
                }
                throw new AssertionError("no crystal");
            });
            context.waitTicks(10);
            boolean left = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(net.minecraft.world.entity.boss.enderdragon.EndCrystal.class, me(s).getBoundingBox().inflate(8)).isEmpty());
            expect(!left, "Render Optimizer: the server kept the crystal");
        }
        on("Render Optimizer", false);
        module("Render Optimizer").resetSettings();
        result("Render Optimizer: crystal gone at the hit " + gone[0] + ", with Crystal Optimize " + gone[1]);
        expect(!gone[0] && gone[1], "Render Optimizer: crystal gone at the hit " + gone[0] + " and " + gone[1]);
    }

    /** A hovering player that the server took out of the player list counts as a bot, and the name tags skip it. */
    private void antiBot() {
        reset(START, 0, 0);
        opponentAt(0.5, FLOOR, 3.5);
        context.waitTicks(70); // younger players are never judged
        on("Nametags", true);
        int[] tags = new int[4];
        for (int i = 0; i < 4; i++) { // listed, listed with the module, hidden, hidden with the module
            if (i == 2) onServer(me -> me.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(List.of(opponent.getUUID()))));
            on("AntiBot", i % 2 == 1);
            context.waitTicks(5);
            tags[i] = client(mc -> ((List<?>) read(module("Nametags"), "tags")).size());
        }
        onServer(me -> me.connection.send(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(opponent))));
        context.waitTicks(5);
        int back = client(mc -> ((List<?>) read(module("Nametags"), "tags")).size());
        on("AntiBot", false);
        on("Nametags", false);
        result("AntiBot: name tags " + Arrays.toString(tags) + ", listed again " + back);
        expect(Arrays.equals(tags, new int[] {1, 1, 1, 0}) && back == 1, "AntiBot: name tags " + Arrays.toString(tags) + ", listed again " + back);
    }

    /** What Command Macro sends: once per press, only while it is on, without characters that get you kicked. */
    private void macros() {
        reset(START, 0, 0);
        List<String> sent = new java.util.concurrent.CopyOnWriteArrayList<>();
        Module spy = client(mc -> new Module("Spy", "", dev.pitufos.client.module.Category.MISC, "") {
            @Override public boolean isEnabled() { return true; }
            @Override public net.minecraft.network.protocol.Packet<?> onSend(net.minecraft.network.protocol.Packet<?> packet) {
                if (packet instanceof net.minecraft.network.protocol.game.ServerboundChatPacket p) sent.add(p.message());
                if (packet instanceof net.minecraft.network.protocol.game.ServerboundChatCommandPacket p) sent.add("/" + p.command());
                return packet;
            }
        });
        var texts = module("Command Macro").settings.stream().filter(s -> s instanceof dev.pitufos.client.setting.TextSetting).map(dev.pitufos.client.setting.TextSetting.class::cast).toList();
        var keys = module("Command Macro").settings.stream().filter(s -> s.name.startsWith("Key ")).map(dev.pitufos.client.setting.KeybindSetting.class::cast).toList();
        client(mc -> {
            PitufosClient.modules().all().add(spy);
            texts.get(0).set(" hi\u00a7 there ");
            texts.get(1).set("/list");
            keys.get(0).set(GLFW.GLFW_KEY_J);
            keys.get(1).set(GLFW.GLFW_KEY_K);
            return null;
        });
        for (boolean on : new boolean[] {false, true}) {
            on("Command Macro", on);
            context.waitTicks(3);
            for (int key : new int[] {GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K}) {
                context.getInput().holdKey(key);
                context.waitTicks(10);
                context.getInput().releaseKey(key);
                context.waitTicks(3);
            }
            if (!on) expect(sent.isEmpty(), "Command Macro: sends while it is off, " + sent);
        }
        client(mc -> { PitufosClient.modules().all().remove(spy); module("Command Macro").setEnabled(false); module("Command Macro").resetSettings(); return null; });
        result("Command Macro: sent " + sent);
        expect(sent.equals(List.of("hi there", "/list")), "Command Macro: sent " + sent);
    }

    /** One press hides everything. The second press, which deletes the configs, is not played: the other scenarios need them. */
    private void privacy() {
        reset(START, 0, 0);
        for (String name : new String[] {"WTap", "PlayerESP", "Module List"}) on(name, true);
        set("Self Destruct", "Wipe Config", true);
        context.setScreen(ClickGuiScreen::new);
        context.waitTicks(3);
        on("Self Destruct", true);
        context.waitTicks(3);
        List<String> left = client(mc -> PitufosClient.modules().all().stream().filter(m -> m.isEnabled() && !m.name.equals("PacketOrder")).map(m -> m.name).toList());
        boolean armed = (long) read(module("Self Destruct"), "armedUntil") > System.currentTimeMillis(), saved = Files.exists(FabricLoader.getInstance().getConfigDir().resolve(PitufosClient.MOD_ID));
        String menu = menuName();
        module("Self Destruct").resetSettings();
        result("Self Destruct: still on " + left + ", screen " + menu + ", armed " + armed + ", configs there " + saved);
        expect(left.isEmpty() && menu.equals("none") && armed && saved, "Self Destruct: still on " + left + ", screen " + menu + ", armed " + armed + ", configs there " + saved);
    }

    /** Where a petal is: Movement, Misc, Combat, DrDonut, Visual. */
    private double[] petal(int index) {
        double angle = (float) screen("turn") + index * Math.PI * 2 / 5;
        return new double[] {(float) screen("centerX") + Math.sin(angle) * 98, (float) screen("centerY") - Math.cos(angle) * 98};
    }

    private void clickPetal(int index) {
        context.waitTicks(40); // the flower calms down after a push
        double[] at = petal(index);
        clickAt(at[0], at[1], 0);
        context.waitTicks(10);
    }

    private void shot(String name) {
        context.takeScreenshot(name);
    }

    /** The glow of a player behind a wall, also with mods such as Entity Culling that skip hidden players. */
    private void espWall() {
        reset(START, 0, 0);
        server.runCommand("fill -4 -60 3 4 -55 3 stone");
        opponentAt(0, -60, 8);
        for (boolean on : new boolean[] {false, true}) {
            on("PlayerESP", on);
            context.waitTicks(30);
            int culled = 0;
            for (int i = 0; i < 40; i++) {
                context.waitTicks(1);
                boolean[] now = client(mc -> {
                    var p = mc.level.players().stream().filter(o -> o != mc.player).findFirst().orElseThrow();
                    boolean hidden = false;
                    try { // Entity Culling adds this method to every entity
                        hidden = (boolean) p.getClass().getMethod("isCulled").invoke(p) && !(boolean) p.getClass().getMethod("isForcedVisible").invoke(p);
                    } catch (ReflectiveOperationException ignored) {}
                    return new boolean[] {hidden, mc.shouldEntityAppearGlowing(p)};
                });
                if (now[0]) culled++;
                expect(now[1] == on, "EspWall: glowing " + now[1] + " with Player ESP " + on);
            }
            result("EspWall: Player ESP " + (on ? "on" : "off") + ", hidden by another mod in " + culled + " of 40 ticks");
            if (on) expect(culled == 0, "EspWall: the player was hidden in " + culled + " ticks");
            shot("esp-wall-" + (on ? "on" : "off"));
        }
        on("PlayerESP", false);
        server.runCommand("fill -4 -60 3 4 -55 3 air");
    }

    private void menuV2() {
        reset(START, 0, 0);
        client(mc -> { mc.options.screenEffectScale().set(0.0); return null; }); // common in PvP, and no reason for a still menu
        client(mc -> { dev.pitufos.client.config.GuiSettings.V2.set(false); return null; });
        context.setScreen(ClickGuiScreen::open);
        context.waitTicks(15);
        expect(menuName().equals("ClickGuiScreen"), "MenuV2: the classic menu is not the default");
        context.getInput().setCursorPos(85, 397);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(10);
        context.takeScreenshot("v2-button");
        context.getInput().setCursorPos(722, 122);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(20);
        expect(menuName().equals("PitufosV2Screen"), "MenuV2: the button opened " + menuName());
        client(mc -> { mc.getWindow().setWindowed(1600, 900); return null; });
        context.waitTicks(15);
        shot("v2-window-settings");
        menuCost("Menu v2, window");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        expect(menuName().equals("PitufosV2Screen"), "MenuV2: Escape with a window open closed the menu");
        point(5, 5);
        for (int i = 0; i < 4; i++) shot("v2-spin" + i);
        context.waitTicks(60);
        float from = (float) screen("turn");
        context.waitTicks(10);
        double turned = Math.IEEEremainder((float) screen("turn") - from, 2 * Math.PI);
        expect(turned > 0.05 && turned < 0.4, "MenuV2: the flower should turn slowly clockwise, turned " + turned);
        client(mc -> { mc.options.screenEffectScale().set(1.0); return null; });
        double[] over = petal(0);
        point(over[0], over[1]);
        context.waitTicks(40);
        expect((float) screen("spin") < 0.02f, "MenuV2: the flower does not stop under the mouse");
        shot("v2-flower");
        menuCost("Menu v2, flower");
        sameInJava();

        clickPetal(2);
        expect(String.valueOf(screen("shown")).equals("COMBAT"), "MenuV2: the Combat petal opened " + screen("shown"));
        point(5, 5);
        shot("v2-combat");
        menuCost("Menu v2, combat");
        clickAt(15 + 2 * 26 + 10, 80, 0);
        point(5, 5);
        shot("v2-part");
        expect(client(mc -> ((List<?>) read(mc.gui.screen(), "listed")).stream().allMatch(m -> ((Module) m).group.equals("Spear x Mace"))), "MenuV2: the Spear Mace filter lists others");
        clickAt(15 + 10, 80, 0);
        Module first = module("Safe Anchor");
        int row = 78 + 21 + 15 + 12 + 29 * client(mc -> ((List<?>) read(mc.gui.screen(), "listed")).indexOf(first));
        boolean before = first.isEnabled();
        clickAt(60, row, 0);
        expect(first.isEnabled() != before, "MenuV2: a click did not switch " + first.name);
        clickAt(60, row, 1);
        context.waitTicks(10);
        expect(first.isEnabled() != before && screen("opened") == first, "MenuV2: a right click did not open " + first.name);
        shot("v2-card");
        menuCost("Menu v2, card");
        int x = 15 + 146 + 12 + 17, rows = client(mc -> (int) read(mc.gui.screen(), "dY1")) + 3 + 58; // below the summary: Bind Mode, Mode, two switches, two sliders, Delay
        clickAt(x + 150, rows + 12, 0);
        expect(screen("dropdown") instanceof ModeSetting, "MenuV2: no list for Bind Mode");
        shot("v2-dropdown");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(2);
        clickAt(x + 90, rows + 2 * 24 + 2 * 22 + 2 * 29 + 21, 0);
        RangeSetting delay = client(mc -> first.settings.stream().filter(s -> s instanceof RangeSetting).map(RangeSetting.class::cast).findFirst().orElseThrow());
        expect(delay.get().high() > 0, "MenuV2: the slider did not move, " + delay.get());
        client(mc -> { delay.reset(); first.setEnabled(before); return null; });
        clickAt(5, 5, 0);
        expect(screen("opened") == null && screen("shown") != null, "MenuV2: a click outside did not close only the card");
        clickAt(5, 5, 0);
        context.waitTicks(15);
        expect(screen("shown") == null && menuName().equals("PitufosV2Screen"), "MenuV2: a click outside did not close the list");

        clickAt((int) screen("vw") / 2.0, (int) screen("vh") - 20, 0);
        context.getInput().typeChars("anchor");
        context.waitTicks(20);
        shot("v2-search");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(15);
        clickAt((float) screen("centerX"), (float) screen("centerY"), 0);
        context.waitTicks(10);
        expect(screen("drawer").toString().equals("SETTINGS"), "MenuV2: the head opened " + screen("drawer"));
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(15);
        int width = (int) screen("vw"), bottom = (int) screen("vh") - 20;
        String[] tabs = {"settings", "friends", "keybinds", "configs"};
        for (int i = 0; i < tabs.length; i++) {
            clickAt(width - 34 - i * 50, bottom, 0);
            expect(screen("drawer").toString().equalsIgnoreCase(tabs[i]), "MenuV2: " + tabs[i] + " opened " + screen("drawer"));
            shot("v2-window-" + tabs[i]);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitTicks(15);
        }
        on("Item Shader", true); // its preview goes through the real shader
        clickPetal(4);
        for (String name : new String[] {"PlayerESP", "Tracers", "StorageESP", "ItemESP", "Nametags", "Custom Crosshair", "Item Highlight", "Durability Numbers", "Module List", "Trajectories", "Hit Particles", "Item Shader", "Cosmetics",
            "SpawnerFinder", "NetheriteFinder", "HiddenBlocks", "Dark Chunks", "RegionMap", "StaffAlert", "MacePrediction", "Disguise", "FakeRole", "Base Finder", "Triggerbot", "AimAssist", "AnchorMacro", "DoubleHand", "AutoMace", "SilentAura", "HitSwap"}) {
            select(name);
            context.waitTicks(15);
            shot("v2-module-" + name);
        }
        on("Item Shader", false);
        client(mc -> { mc.getWindow().setWindowed(854, 480); return null; });
        context.waitTicks(10);
        shot("v2-small");
        Object left = screen("opened");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(3);
        expect(menuName().equals("none"), "MenuV2: Escape did not close it");
        client(mc -> { mc.gui.setScreen(dev.pitufos.client.gui.ClickGuiScreen.open()); return null; });
        context.waitTicks(10);
        expect(left != null && screen("opened") == left && screen("shown") == ((Module) left).category, "MenuV2: it opened at " + screen("opened") + " instead of " + left);
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(3);
        client(mc -> { dev.pitufos.client.config.GuiSettings.V2.set(false); return null; });
    }

    /** Every text of the settings has a Portuguese one, and none is cut where the English one fits. */
    private void language() {
        List<String> missing = new ArrayList<>(), cut = new ArrayList<>();
        client(mc -> { dev.pitufos.client.config.GuiSettings.LANGUAGE.set(Lang.PORTUGUESE); dev.pitufos.client.config.GuiSettings.V2.set(true); return null; });
        context.setScreen(ClickGuiScreen::open);
        context.waitTicks(15); // the menu measures the letters when it opens
        expect(width("Language") > 20, "Language: no letters to measure");
        client(mc -> {
            var language = dev.pitufos.client.config.GuiSettings.LANGUAGE;
            var texts = new java.util.LinkedHashSet<String>();
            var known = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(
                Module.class.getResourceAsStream("/assets/pitufosclient/pt.json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            language.set(Lang.PORTUGUESE);
            for (Module m : PitufosClient.modules().all()) {
                texts.add(m.description);
                language(m.name, m.settings, texts, cut);
            }
            var menu = new ArrayList<>(dev.pitufos.client.config.GuiSettings.ALL);
            menu.add(language);
            language("Settings", menu, texts, cut);
            for (String text : texts) if (!text.isEmpty() && !known.has(text)) missing.add(text);
            return null;
        });
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("missing-pt.json"), new com.google.gson.GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(missing));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        result("Language: " + missing.size() + " texts without Portuguese, " + cut.size() + " cut " + cut);
        expect(missing.isEmpty() && cut.isEmpty(), "Language: " + missing.size() + " missing, see missing-pt.json, and " + cut.size() + " cut");

        for (String name : new String[] {"HitSelect", "Triggerbot", "PlayerESP"}) {
            select(name);
            context.waitTicks(15);
            shot("pt-" + name);
        }
        context.setScreen(() -> null);
        client(mc -> { dev.pitufos.client.config.GuiSettings.LANGUAGE.reset(); dev.pitufos.client.config.GuiSettings.V2.set(false); return null; });
    }

    /** Opens the card of a module in the open menu. */
    private void select(String name) {
        client(mc -> {
            try {
                var select = mc.gui.screen().getClass().getDeclaredMethod("selectModule", Module.class);
                select.setAccessible(true);
                select.invoke(mc.gui.screen(), module(name));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            return null;
        });
    }

    private static int width(String s) { return dev.pitufos.client.gui.UiAtlas.width(s, 1); }

    private static void language(String of, List<Setting<?>> settings, java.util.Set<String> texts, List<String> cut) {
        int tabs = 0, tabsBefore = 0;
        for (Setting<?> s : settings) {
            texts.add(s.displayName);
            texts.add(s.description);
            if (s instanceof ModeSetting m) texts.addAll(List.of(m.modes));
            if (s instanceof HeaderSetting) {
                tabs += width(Lang.tr(s.name)) * 82 / 100;
                tabsBefore += width(s.name) * 82 / 100;
            }
            // the rows of the card of v2 are 180 wide
            int now = width(Lang.tr(s.displayName)), before = width(s.displayName), room = 152;
            if (s instanceof RangeSetting) room = 98;
            else if (s instanceof ColorSetting) room = 78;
            else if (s instanceof NumberSetting n) room = 174 - Math.max(48, width(n.display()) + 12);
            else if (s instanceof ModeSetting m) {
                room = 98;
                for (String mode : m.modes) {
                    int left = Math.clamp(172 - now, 76, 94) - 29, leftBefore = Math.clamp(172 - before, 76, 94) - 29;
                    if (width(Lang.tr(mode)) > left && width(mode) <= leftBefore) cut.add(of + "/" + s.name + "=" + mode + " " + (width(Lang.tr(mode)) - left));
                }
            }
            if (!(s instanceof HeaderSetting) && now > room && before <= room) cut.add(of + "/" + s.name + " " + (now - room));
        }
        if (!settings.isEmpty() && settings.getFirst() instanceof HeaderSetting && tabs > 176 && tabsBefore <= 176) cut.add(of + " tabs " + (tabs - 176));
    }

    /** The menu must look the same on systems without the Rust library. */
    private void sameInJava() {
        result("Menu vertices in Rust and Java: " + client(mc -> {
            try {
                var batch = Class.forName("dev.pitufos.client.gui.MenuBatch");
                var java = Class.forName("dev.pitufos.client.gui.JavaMenu").getDeclaredConstructor(long.class);
                java.setAccessible(true);
                long[] at = new long[1];
                int[] used = new int[1];
                for (String name : new String[] {"commands", "used"}) {
                    var f = batch.getDeclaredField(name);
                    f.setAccessible(true);
                    if (name.equals("used")) used[0] = f.getInt(null);
                    else at[0] = f.getLong(null);
                }
                java.nio.ByteBuffer a = org.lwjgl.system.MemoryUtil.memAlloc(used[0] * 28 * 24 + (1 << 20)), b = org.lwjgl.system.MemoryUtil.memAlloc(used[0] * 28 * 24 + (1 << 20));
                int rust = dev.pitufos.client.nativelib.Native.buildMenu(at[0], used[0], org.lwjgl.system.MemoryUtil.memAddress(a));
                Object menu = java.newInstance(org.lwjgl.system.MemoryUtil.memAddress(b));
                var build = menu.getClass().getDeclaredMethod("build", long.class, int.class);
                build.setAccessible(true);
                int plain = (int) build.invoke(menu, at[0], used[0]);
                float worst = 0;
                int colors = 0;
                for (int i = 0; i < Math.min(rust, plain) * 24; i += 4) {
                    if (i % 24 == 20) colors += a.getInt(i) == b.getInt(i) ? 0 : 1;
                    else worst = Math.max(worst, Math.abs(a.getFloat(i) - b.getFloat(i)));
                }
                org.lwjgl.system.MemoryUtil.memFree(a);
                org.lwjgl.system.MemoryUtil.memFree(b);
                expect(rust == plain && rust > 1000 && worst < 0.001f && colors == 0, "Menu: Java draws something else");
                return rust + " and " + plain + ", largest difference " + worst + ", " + colors + " other colours";
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }));
    }

    /** What one frame of the open screen costs on the CPU: drawing it into the gui state and writing its vertices. */
    private void menuCost(String name) {
        result(name + " frame: " + client(mc -> {
            long[] times = new long[400];
            int elements = 0;
            try (var bytes = new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)) {
                for (int i = 0; i < times.length; i++) {
                    var state = new net.minecraft.client.renderer.state.gui.GuiRenderState();
                    var builders = new java.util.HashMap<com.mojang.blaze3d.vertex.VertexFormat, com.mojang.blaze3d.vertex.BufferBuilder>();
                    int[] count = {0};
                    long start = System.nanoTime();
                    mc.gui.screen().extractRenderState(new net.minecraft.client.gui.GuiGraphicsExtractor(mc, state, 5, 5), 5, 5, 0);
                    state.forEachElement(e -> {
                        count[0]++;
                        var format = e.pipeline().getVertexFormatBinding(0);
                        var to = builders.computeIfAbsent(format, f -> new com.mojang.blaze3d.vertex.BufferBuilder(
                            bytes, com.mojang.blaze3d.PrimitiveTopology.QUADS, f));
                        e.buildVertices(to);
                    }, net.minecraft.client.renderer.state.gui.GuiRenderState.TraverseRange.ALL);
                    times[i] = System.nanoTime() - start;
                    elements = count[0];
                    bytes.clear();
                }
            }
            Arrays.sort(times);
            return "%.0f us median, %d elements".formatted(times[times.length / 2] / 1000.0, elements);
        }));
    }

    // ---- what a frame costs

    // <26.2 only>: 1.21.11 times the GPU another way, see its build.gradle
    /** Camera (1: first person, 5: F5), then modules with their settings: "Module:Setting=value;Setting=value+Module". */
    private static final String[][] LOADS = {
        {"cosmetics, first person", "1", "Cosmetics:Hat=Fox Ears;Face=Ski Goggles;Back=Angel Wings"},
        {"cosmetics", "5", "Cosmetics:Hat=Fox Ears;Face=Ski Goggles;Back=Angel Wings"},
        {"cosmetics hat", "5", "Cosmetics:Hat=Straw Hat;Face=None;Back=None"},
        {"mini-me", "5", "Cosmetics:Hat=Fox Ears;Face=Ski Goggles;Back=Angel Wings;Shoulder=Mini-Me;Mini-Me Side=Left"},
        {"cosmetics, pixel set", "5", "Cosmetics:Hat=Seal Hat;Face=None;Back=Easter Feather Wings;Shoulder=Mini-Me;Mini-Me Side=Both"},
        {"cosmetics wings", "5", "Cosmetics:Hat=None;Face=None;Back=Angel Wings"},
        {"cosmetics, dragon wings", "5", "Cosmetics:Hat=None;Face=None;Back=Dragon Wings;Shoulder=None"},
        {"skull cape", "5", "Disguise:Name=Notch_;Cape=BI3L Skull (Dark)"},
        {"text, disguise", "1", "Disguise:Name=Notch_"}, {"text, fake role", "1", "FakeRole:SelectedRole=OWNER;ApplyToTab=true;ApplyToScoreboard=true;ApplyToChat=true"},
        {"text, both", "1", "Disguise:Name=Notch_+FakeRole:SelectedRole=OWNER;ApplyToTab=true;ApplyToScoreboard=true;ApplyToChat=true"},
        {"quiet, clean view", "1", "Render Optimizer"}, {"quiet, performance", "1", "Performance"}, {"quiet, mace", "1", "MacePrediction"}, {"quiet, totem", "1", "TotemPredict+Over Totem"},
        {"quiet, combat", "1", "AutoMace+AutoShieldBreaker+DTap+LungeSwap+PearlGrappling+PearlCatch+JumpReset+WTap+Toggle Sprint+No Jump Delay+StaffAlert"},
        {"item shader", "1", "Item Shader:Item Glint=true;Item Outline=true"},
        {"item shader, glint", "1", "Item Shader:Item Glint=true;Item Outline=false"},
        {"item shader, outline", "1", "Item Shader:Item Glint=false;Item Outline=true"},
        {"knife", "1", "CS Knife:Knife Skin=Karambit;Slash Trail=true"},
        {"knife without trail", "1", "CS Knife:Knife Skin=Karambit;Slash Trail=false"},
        {"knife butterfly", "1", "CS Knife:Knife Skin=Butterfly;Slash Trail=false"},
        {"knife in f5", "5", "CS Knife:Knife Skin=Karambit;Slash Trail=false"},
        {"knife + item shader", "1", "CS Knife:Knife Skin=Karambit+Item Shader:Item Glint=true;Item Outline=true"},
        {"player esp, aura", "1", "PlayerESP:Mode=Glow;Glow Look=Aura"},
        {"player esp, line", "1", "PlayerESP:Mode=Glow;Glow Look=Line"},
        {"player esp, box", "1", "PlayerESP:Mode=Box"},
        {"player esp, skeleton", "1", "PlayerESP:Mode=Skeleton"},
        {"tracers", "1", "Tracers"}, {"nametags", "1", "Nametags"}, {"storage esp", "1", "StorageESP"}, {"item esp", "1", "ItemESP"},
        {"module list", "1", "Module List"}, {"crosshair", "1", "Custom Crosshair"}, {"trajectories", "1", "Trajectories"},
        {"item highlight", "1", "Item Highlight"}, {"hit particles", "1", "Hit Particles"}, {"region map", "1", "RegionMap"},
        {"all together", "5", "Cosmetics:Hat=Fox Ears;Face=Ski Goggles;Back=Angel Wings+Item Shader:Item Glint=true;Item Outline=true+CS Knife:Knife Skin=Karambit"
            + "+PlayerESP:Mode=Glow;Glow Look=Aura+Tracers+Nametags+StorageESP+Module List+Custom Crosshair"}};

    /**
     * Each load next to the same picture without it, in turns, so that what else the PC does hits both. PITUFOS_FRAMES: parts of the names to
     * measure; PITUFOS_SIZE: 1920x1080. The world stands still meanwhile, only frames are drawn.
     */
    private void frames() {
        steady();
        String only = System.getenv().getOrDefault("PITUFOS_FRAMES", "");
        server.runCommand("fill -8 -60 13 7 -53 13 chest");
        for (int i = 0; i < 24; i++) server.runCommand(String.format(Locale.ROOT, "summon item %.1f -60 %.1f {Item:{id:\"minecraft:%s\",count:1},PickupDelay:32767,Age:-32768}",
            i % 8 - 3.5, 4.5 + i / 8 * 1.5, new String[] {"diamond_sword", "netherite_chestplate", "bow", "totem_of_undying"}[i % 4]));
        for (int i = 0; i < 8; i++) server.runCommand(String.format(Locale.ROOT, "summon armor_stand %.1f -60 10 {Rotation:[180f,0f],equipment:{chest:{id:\"minecraft:diamond_chestplate\"},mainhand:{id:\"minecraft:diamond_sword\"}},ShowArms:1b}",
            i * 1.6 - 5.5));
        for (int i = 0; i < 6; i++) {
            Opponent other = i == 0 ? opponent : server.computeOnServer(s -> Opponent.join(s, "Dummy" + s.getPlayerCount()));
            double x = i * 1.5 - 3.5;
            server.runOnServer(s -> { other.snapTo(x, FLOOR, 8, 180, 0); other.setNoGravity(true); });
        }
        // the board at the side, as servers have it: what renames players works on each of its lines
        server.runCommand("scoreboard objectives add lines dummy \"DONUT SMP\"");
        server.runCommand("scoreboard objectives setdisplay sidebar lines");
        for (int i = 0; i < 12; i++) server.runCommand("scoreboard players set Line" + i + " lines " + i);
        server.runCommand("scoreboard players set @a lines 20");
        give(0, enchanted(Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 5));
        context.waitTicks(60);
        var gpu = client(mc -> new com.mojang.blaze3d.systems.TimerQuery());
        List<String[]> loads = new ArrayList<>(Arrays.stream(LOADS).filter(load -> only.isEmpty() || Arrays.stream(only.split(",")).anyMatch(load[0]::contains)).toList());
        turns(gpu, loads.get(0), () -> {}); // the game itself has to warm up too
        for (String[] load : loads) report("Frames, " + load[0], turns(gpu, load, () -> {}));
        if (only.isEmpty() || only.contains("toggling")) toggling();
        server.runCommand("scoreboard objectives remove lines");
        client(mc -> { gpu.close(); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); return null; });
    }

    /** A still world at noon, no frame limit worth the name, the window as PITUFOS_SIZE says. */
    private void steady() {
        reset(START, 0, 12);
        health(20, 20); // a thousand hearts cover the view
        String[] size = System.getenv().getOrDefault("PITUFOS_SIZE", "1920x1080").split("x");
        client(mc -> {
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
            mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
            mc.getWindow().setWindowed(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
            return null;
        });
        server.runCommand("time set noon");
        server.runCommand("gamerule advance_time false");
        context.waitTicks(20);
        result(client(mc -> {
            var info = com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo();
            return "Frames on " + info.name() + ", " + info.backendName() + ", " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", limit " + mc.getFramerateLimitTracker().getFramerateLimit();
        }));
    }

    /** One load of LOADS off and on in turns, so that what else the PC does hits both; the first round warms up. {@code fed} runs after each switch. */
    private double[][] turns(com.mojang.blaze3d.systems.TimerQuery gpu, String[] load, Runnable fed) {
        client(mc -> { mc.options.setCameraType(load[1].equals("1") ? net.minecraft.client.CameraType.FIRST_PERSON : net.minecraft.client.CameraType.THIRD_PERSON_BACK); return null; });
        List<double[]> without = new ArrayList<>(), with = new ArrayList<>();
        for (int round = 0; round < 6; round++) {
            for (boolean on : new boolean[] {false, true}) {
                for (String module : load[2].split("\\+")) {
                    String[] parts = module.split(":");
                    if (on && parts.length > 1) for (String setting : parts[1].split(";")) {
                        String value = setting.substring(setting.indexOf('=') + 1);
                        set(parts[0], setting.substring(0, setting.indexOf('=')), value.equals("true") || value.equals("false") ? (Object) Boolean.valueOf(value) : value);
                    }
                    on(parts[0], on);
                }
                fed.run();
                context.waitTicks(4);
                double[] cost = cost(gpu, 25, 70);
                if (round > 0) (on ? with : without).add(cost); // the first one warms up
                if (on && round == 0) shot("frames-" + load[0].replaceAll("\\W+", "-"));
            }
        }
        for (String module : load[2].split("\\+")) on(module.split(":")[0], false);
        return new double[][] {middle(without), middle(with)};
    }

    private void report(String name, double[][] turns) {
        double[] a = turns[0], b = turns[1];
        result("%-32s off %5.2f ms (%3.0f fps) cpu %5.2f gpu %5.2f %5.0f KB | on %5.2f ms (%3.0f fps) cpu %5.2f gpu %5.2f %5.0f KB | adds %+5.2f ms, cpu %+5.2f, gpu %+5.2f, %+5.0f KB | slowest off %5.1f on %5.1f ms"
            .formatted(name, a[0], 1000 / a[0], a[1], a[2], a[3], b[0], 1000 / b[0], b[1], b[2], b[3], b[0] - a[0], b[1] - a[1], b[2] - a[2], b[3] - a[3], a[4], b[4]));
    }

    /**
     * 28 players 5 to 14 blocks in front, two thirds of them in random cosmetics of the client (fixed seed), as Online would have heard them: Cosmetics off and on with
     * them in front of the camera and behind it, then Cosmetics, Nametags and PlayerESP together.
     */
    private void crowd() {
        steady();
        wear("None", "None", "None"); // only the others count
        set("Cosmetics", "Show Others", true);
        Random random = new Random(26);
        List<Opponent> crowd = new ArrayList<>();
        var looks = new com.google.gson.JsonObject();
        int wearing = 0;
        for (int i = 0; i < 28; i++) {
            Opponent other = i == 0 ? opponent : server.computeOnServer(s -> Opponent.join(s, "Dummy" + s.getPlayerCount()));
            double x = i % 7 * 1.5 - 4, z = START.z + 5 + i / 7 * 3;
            server.runOnServer(s -> { other.snapTo(x, FLOOR, z, 180, 0); other.setYHeadRot(180); other.setNoGravity(true); });
            crowd.add(other);
            if (random.nextInt(3) == 0) continue;
            wearing++;
            var worn = new com.google.gson.JsonArray();
            for (String slot : new String[] {"Hat", "Face", "Back"}) {
                String[] names = (String[]) visual("CosmeticModel", "names", new Class<?>[] {String.class}, slot);
                worn.add(names[1 + random.nextInt(names.length - 1)]);
            }
            var look = new com.google.gson.JsonObject();
            look.add("worn", worn);
            look.add("colors", com.google.gson.JsonNull.INSTANCE);
            look.addProperty("size", 80 + random.nextInt(41));
            look.addProperty("wingSpeed", 100);
            look.addProperty("hideCape", true);
            var shown = new com.google.gson.JsonObject();
            shown.add("look", look);
            looks.add(other.getUUID().toString().replace("-", ""), shown);
        }
        List<java.util.UUID> asked = crowd.stream().map(Opponent::getUUID).toList();
        // Show Others forgets them while every module is off
        Runnable fed = () -> client(mc -> visual("SharedCosmetics", "heard", new Class<?>[] {com.google.gson.JsonObject.class, List.class}, looks, asked));
        context.waitTicks(40);
        result("Crowd: %d players, %d in cosmetics: %s".formatted(crowd.size(), wearing, looks));
        long[] before = memory();
        var gpu = client(mc -> new com.mojang.blaze3d.systems.TimerQuery());
        String all = "Cosmetics+Nametags+PlayerESP:Mode=Glow;Glow Look=Aura";
        String[][] loads = {{"crowd, front, f5", "5", "Cosmetics", "0"}, {"crowd, front, first person", "1", "Cosmetics", "0"},
            {"crowd, behind, f5", "5", "Cosmetics", "180"}, {"crowd, behind, first person", "1", "Cosmetics", "180"},
            {"crowd + tags + esp, front, f5", "5", all, "0"}, {"crowd + tags + esp, front, first", "1", all, "0"}};
        turns(gpu, loads[0], fed); // warms up
        for (String[] load : loads) {
            teleport(START, Float.parseFloat(load[3]), 12);
            report("Crowd, " + load[0], turns(gpu, load, fed));
        }
        // behind a wall nobody sees them; behind glass everybody does
        teleport(START, 0, 12);
        for (String block : new String[] {"stone", "glass"}) {
            server.runCommand("fill -15 -60 3 15 -48 3 " + block);
            context.waitTicks(20);
            String[] load = {"crowd, behind " + block + ", first person", "1", "Cosmetics", "0"};
            report("Crowd, " + load[0], turns(gpu, load, fed));
            on("Cosmetics", true);
            fed.run();
            context.waitTicks(10);
            long hidden = crowd.stream().filter(p -> client(mc -> visual("SharedCosmetics", "of", new Class<?>[] {java.util.UUID.class}, p.getUUID()) instanceof Object w && (boolean) read(w, "walled"))).count();
            shot("crowd-behind-" + block);
            on("Cosmetics", false);
            result("Crowd, behind " + block + ": cosmetics of " + hidden + " left out");
            if (hidden != (block.equals("stone") ? crowd.size() : 0)) throw new AssertionError("Behind " + block + " " + hidden + " of " + crowd.size() + " left out");
        }
        long[] after = memory();
        result("Crowd: heap %d -> %d MB, process %d -> %d MB".formatted(before[0] >> 20, after[0] >> 20, before[1] >> 20, after[1] >> 20));
        client(mc -> { gpu.close(); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); module("Cosmetics").resetSettings(); return null; });
        server.runOnServer(s -> crowd.stream().filter(p -> p != opponent).forEach(p -> s.getPlayerList().remove(p)));
    }

    /** After a collection: heap in use, and the memory the process holds. */
    private static long[] memory() {
        System.gc();
        return new long[] {Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(),
            ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getCommittedVirtualMemorySize()};
    }

    /** Every effect on and off again, over and over: neither the heap nor the memory outside of it may go on growing. */
    private void toggling() {
        String[] modules = Arrays.stream(LOADS[LOADS.length - 1][2].split("\\+")).map(m -> m.split(":")[0]).toArray(String[]::new);
        long[][] used = new long[4][];
        for (int i = 0; i < used.length; i++) {
            for (int batch = 0; batch < 10; batch++) {
                client(mc -> {
                    for (int n = 0; n < 20; n++) for (String name : modules) module(name).setEnabled((n & 1) == 0);
                    for (int n = 0; n < 20; n++) {
                        for (String name : modules) module(name).setEnabled((n & 1) == 0);
                        mc.renderFrame(true);
                    }
                    return null;
                });
                context.waitTick();
            }
            used[i] = memory();
        }
        result("Frames, toggling: %d modules, after 200, 400, 600 and 800 times on and off: heap %s MB, process %s MB".formatted(modules.length,
            Arrays.toString(Arrays.stream(used).mapToLong(u -> u[0] >> 20).toArray()), Arrays.toString(Arrays.stream(used).mapToLong(u -> u[1] >> 20).toArray())));
    }

    private static double[] middle(List<double[]> rounds) {
        double[] out = new double[rounds.get(0).length];
        for (int i = 0; i < out.length; i++) {
            int at = i;
            out[i] = rounds.stream().mapToDouble(r -> r[at]).sorted().skip(rounds.size() / 2).findFirst().orElseThrow();
        }
        return out;
    }

    /** Medians of whole frames: milliseconds from one to the next, on the CPU until the GPU gets it, on the GPU; then KB allocated. */
    private double[] cost(com.mojang.blaze3d.systems.TimerQuery gpu, int warm, int count) {
        return client(mc -> {
            double[][] times = new double[3][count];
            var memory = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            int measured = 0;
            long allocated = 0;
            for (int i = -warm; i < count; i++) {
                if (i == 0) allocated = memory.getCurrentThreadAllocatedBytes();
                long start = System.nanoTime();
                boolean timed = gpu.getStatus() == com.mojang.blaze3d.systems.TimerQuery.Status.NOT_RECORDING;
                if (timed && i > 3) times[2][measured++] = gpu.get() / 1e6; // of the three before
                if (timed) gpu.beginProfile();
                mc.renderFrame(true);
                if (timed) gpu.endProfile();
                if (i < 0) continue;
                times[0][i] = (System.nanoTime() - start) / 1e6;
                times[1][i] = mc.getFrameTimeNs() / 1e6;
            }
            double kb = (memory.getCurrentThreadAllocatedBytes() - allocated) / 1024.0 / count;
            Arrays.sort(times[0]);
            Arrays.sort(times[1]);
            Arrays.sort(times[2], 0, measured);
            return new double[] {times[0][count / 2], times[1][count / 2], measured == 0 ? 0 : times[2][measured / 2], kb, times[0][count - 1]};
        });
    }
    // </26.2 only>

    // ---- helpers

    private void approach() {
        for (int i = 0; i < 40; i++) {
            aim(new Vec3(0.5, FLOOR + 1.2, 2.5));
            context.waitTick();
            if (client(mc -> mc.player.isSprinting() && mc.player.getZ() > -0.4)) return;
        }
        throw new AssertionError("Never got near the opponent");
    }

    private void reset(Vec3 at, float yaw, float pitch) {
        for (var key : List.<java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping>>of(o -> o.keyUp, o -> o.keySprint, o -> o.keyUse, o -> o.keyAttack))
            context.getInput().releaseKey(key);
        client(mc -> {
            for (Module m : PitufosClient.modules().all()) {
                m.setEnabled(false);
                if (m.getClass().getPackageName().endsWith("combat")) for (Setting<?> s : m.settings) if (!(s instanceof dev.pitufos.client.setting.KeybindSetting)) s.reset();
            }
            mc.player.getInventory().setSelectedSlot(0);
            return null;
        });
        server.runCommand("fill -15 -60 -15 15 -40 15 air");
        server.runCommand("fill -15 -61 -15 15 -61 15 grass_block");
        server.runCommand("fill -15 -63 -15 15 -62 15 dirt");
        server.runCommand("kill @e[type=!player]");
        server.runOnServer(s -> {
            for (ServerPlayer p : List.of(me(s), opponent)) {
                p.getInventory().clearContent();
                p.setGameMode(GameType.SURVIVAL);
                p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                p.setHealth(1000);
                p.getFoodData().setFoodLevel(20);
                p.clearFire();
                p.stopUsingItem();
                p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(new ItemStack(Items.SHIELD)));
                p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(new ItemStack(Items.ENDER_PEARL)));
            }
        });
        teleport(at, yaw, pitch);
        context.waitTicks(20);
        server.runOnServer(s -> { opponent.hits.clear(); opponent.pushes.clear(); });
    }

    private void teleport(Vec3 at, float yaw, float pitch) {
        onServer(me -> {
            me.setDeltaMovement(Vec3.ZERO);
            me.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        });
        context.waitTicks(2);
    }

    private void opponentAt(double x, double y, double z) {
        server.runOnServer(s -> {
            opponent.snapTo(x, y, z, 180, 0);
            opponent.setYHeadRot(180);
            opponent.setNoGravity(true); // stays where the scenario wants it
            opponent.walk = opponent.strafe = Vec3.ZERO;
            opponent.setDeltaMovement(Vec3.ZERO);
        });
        context.waitTicks(6);
    }

    /** The middle of the opponent, where the client shows it. */
    private Vec3 shown() {
        return client(mc -> mc.level.players().stream().filter(p -> p.getName().getString().equals("Opponent")).findFirst().orElseThrow().getBoundingBox().getCenter());
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().stream().filter(p -> !(p instanceof Opponent)).findFirst().orElseThrow();
    }

    private void onServer(Consumer<ServerPlayer> action) { server.runOnServer(s -> action.accept(me(s))); }

    private void give(int slot, Item item) { give(slot, new ItemStack(item)); }

    private void give(int slot, ItemStack stack) {
        onServer(me -> me.getInventory().setItem(slot, stack));
        context.waitTicks(1);
    }

    private ItemStack enchanted(Item item, ResourceKey<Enchantment> key, int level) {
        return server.computeOnServer(s -> {
            ItemStack stack = new ItemStack(item);
            stack.enchant(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key), level);
            return stack;
        });
    }

    private void aim(Vec3 point) {
        client(mc -> {
            LocalPlayer p = mc.player;
            Vec3 d = point.subtract(p.getEyePosition());
            p.setYRot((float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90);
            p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
            return null;
        });
    }

    private boolean isWeb(int x, int y, int z) { return server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(x, y, z)).is(Blocks.COBWEB)); }

    /** The slot the server knows. */
    private int slot() { return server.computeOnServer(s -> me(s).getInventory().getSelectedSlot()); }

    private Module module(String name) {
        return PitufosClient.modules().all().stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    private void bind(String name) { client(mc -> { module(name).onKeybind(); return null; }); }

    private void set(String module, String setting, Object value) {
        Setting<?> s = module(module).settings.stream().filter(x -> x.name.equals(setting)).findFirst().orElseThrow();
        if (s instanceof NumberSetting n) n.set(((Number) value).doubleValue());
        else if (s instanceof RangeSetting x) x.setEnds(((Number) value).intValue(), ((Number) value).intValue());
        else if (s instanceof BoolSetting b) b.set((Boolean) value);
        else if (s instanceof ModeSetting m) m.set((String) value);
        else if (s instanceof dev.pitufos.client.setting.TextSetting x) x.set((String) value);
        else if (s instanceof ColorSetting x) x.setHex((String) value);
        else throw new IllegalArgumentException(module + ": cannot set " + setting);
    }

    private <T> T client(java.util.function.Function<Minecraft, T> action) { return context.computeOnClient(action::apply); }

    private void result(String line) { System.out.println("RESULT " + line); }

    private void expect(boolean ok, String message) {
        if (ok) return;
        failures.add(message);
        result("FAILED " + message);
    }
}
