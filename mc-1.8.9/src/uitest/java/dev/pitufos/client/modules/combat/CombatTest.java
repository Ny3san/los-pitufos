package dev.pitufos.client.modules.combat;

import static dev.pitufos.client.gui.MenuTest.*;

import com.mojang.authlib.GameProfile;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.mixin.KeyBindingAccessor;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.Setting;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketFlow;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityVelocityS2CPacket;
import net.minecraft.server.ServerPlayerInteractionManager;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;
import org.lwjgl.input.Keyboard;

/** Plays the combat and movement modules in a real world against a second player of the integrated server. PITUFOS_ONLY=WTap,AutoPot plays some. */
public final class CombatTest {
    public interface Play { void run() throws Exception; }

    /** Surface of the flat world. The player starts at 0.5, 0.5 and looks along +z, the rival stands in front. */
    public static final int Y = 4;
    /** Splash potions of healing II and of poison. */
    private static final int HEALING = 16421, POISON = 16388;
    private static final List<String> failed = new ArrayList<>();
    public static ServerPlayerEntity me, rival;
    /** The last knockback the server sent for the rival. */
    private static volatile EntityVelocityS2CPacket push;

    public static <T> T server(Callable<T> action) throws Exception { return Minecraft.getInstance().getServer().executeTask(action).get(); }
    public static void server(Play action) throws Exception { server(() -> { action.run(); return null; }); }

    /** The rival's connection: nobody listens. */
    private static final class Deaf extends Connection {
        Deaf() { super(PacketFlow.SERVERBOUND); }
        @Override public void send(Packet packet) { if (packet instanceof EntityVelocityS2CPacket velocity) push = velocity; }
        @Override public void send(Packet packet, GenericFutureListener<? extends Future<? super Void>> first, GenericFutureListener<? extends Future<? super Void>>... more) {}
        @Override public SocketAddress getAddress() { return new InetSocketAddress("127.0.0.1", 1); }
        @Override public boolean isConnected() { return true; }
    }

    /** Keeps the real mouse out of the test and free for whoever works on the computer. */
    private static final class NoMouse extends net.minecraft.client.Mouse {
        int moved;
        @Override public void lock() {}
        @Override public void unlock() {}
        @Override public void tick() { moved += Math.abs(org.lwjgl.input.Mouse.getDX()) + Math.abs(org.lwjgl.input.Mouse.getDY()); }
    }
    static final NoMouse REAL_MOUSE = new NoMouse();

    // ---- the world

    public static Minecraft mc() { return Minecraft.getInstance(); }
    public static LocalClientPlayerEntity p() { return mc().player; }
    public static void ticks(int n) throws Exception { Thread.sleep(n * 50L); }

    public static void command(String text) { mc().getServer().getCommandHandler().run(mc().getServer(), text); }

    public static void block(int x, int y, int z, Block block) throws Exception { server(() -> { me.world.setBlockState(new BlockPos(x, y, z), block.defaultState()); }); }
    private static Block at(int x, int y, int z) throws Exception { return server(() -> me.world.getBlockState(new BlockPos(x, y, z)).getBlock()); }

    public static void give(int slot, Item item, int count, int data) throws Exception {
        server(() -> { me.inventory.items[slot] = new ItemStack(item, count, data); });
        soon(() -> p().inventory.getItem(slot) != null, "the item");
    }
    private static int count(Item item) throws Exception {
        return server(() -> {
            int n = 0;
            for (ItemStack stack : me.inventory.items) if (stack != null && stack.getItem() == item) n += stack.size;
            return n;
        });
    }

    public static void look(float yaw, float pitch) throws Exception { game(() -> { p().yaw = p().lastYaw = yaw; p().pitch = p().lastPitch = pitch; }); ticks(3); }
    /** Asked between two frames: the silent rotation is on the player for moments of a frame. */
    private static void camera(float yaw, float pitch) throws Exception {
        float[] is = game(() -> new float[] {p().yaw, p().pitch});
        expect(Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(is[0] - yaw)) < 0.1 && is[1] == pitch, "the camera moved to " + is[0] + ", " + is[1]);
    }
    public static void rival(double x, double y, double z) throws Exception { server(() -> { rival.onGround = y == Y; rival.setPosition(x, y, z); }); }
    private static float health() throws Exception { return server(rival::getHealth); }
    private static double distance() throws Exception { return server(() -> Math.sqrt(me.squaredDistanceTo(rival))); }

    public static void click(KeyBinding key) throws Exception { game(() -> ((KeyBindingAccessor) key).pitufos$clicks(1)); }
    public static void hold(KeyBinding key, boolean down) throws Exception { game(() -> KeyBinding.set(key.getKeyCode(), down)); }

    /** Within three seconds, looked at every few milliseconds. */
    public static void soon(Callable<Boolean> done, String what) throws Exception { soon(done, what, 3); }
    public static void soon(Callable<Boolean> done, String what, int seconds) throws Exception {
        for (long end = System.nanoTime() + seconds * 1_000_000_000L; System.nanoTime() < end; Thread.sleep(8)) if (game(done)) return;
        throw new AssertionError("waited for " + what + game(() -> ", screen " + mc().screen + ", at " + p().x + " " + p().y + " " + p().z + ", forward " + p().input.movementForward + ", ground " + p().onGround + ", collided " + p().collidingHorizontally + ", food " + p().getHungerManager().getFoodLevel()));
    }

    // ---- the modules

    public static Module module(String name) { return PitufosClient.modules().all().stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow(); }

    /** Switches a module on with rows changed: name, value, name, value ... */
    @SuppressWarnings("unchecked")
    public static Module on(String name, Object... rows) throws Exception {
        Module m = module(name);
        game(() -> {
            for (int i = 0; i < rows.length; i += 2) {
                String row = (String) rows[i];
                ((Setting<Object>) m.settings.stream().filter(s -> s.name.equals(row)).findFirst().orElseThrow()).set(rows[i + 1]);
            }
            m.setEnabled(true);
        });
        return m;
    }

    private static void press(Module m) throws Exception { game(m::onKeybind); }

    public static void reset() throws Exception {
        game(() -> {
            for (Module m : PitufosClient.modules().all()) {
                m.setEnabled(false);
                m.resetSettings();
            }
            mc().openScreen(null);
            mc().focused = true;
            mc().options.perspective = 0;
            KeyBinding.releaseAll();
            p().inventory.selectedSlot = 0;
        });
        server(() -> {
            ServerWorld world = (ServerWorld) me.world;
            for (Entity e : List.copyOf(world.entities)) if (!(e instanceof PlayerEntity)) e.remove();
            for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) for (int y = Y - 1; y < Y + 5; y++) {
                BlockPos pos = new BlockPos(x, y, z);
                Block wanted = y < Y ? Blocks.GRASS : Blocks.AIR;
                if (world.getBlockState(pos).getBlock() != wanted) world.setBlockState(pos, wanted.defaultState());
            }
            for (ServerPlayerEntity player : List.of(me, rival)) {
                java.util.Arrays.fill(player.inventory.items, null);
                player.setHealth(20);
                player.clearStatusEffects();
                player.invulnerableTimer = 0;
                player.velocityX = player.velocityY = player.velocityZ = 0;
            }
            me.networkHandler.teleport(0.5, Y, 0.5, 0, 0);
        });
        rival(0.5, Y, 3);
        push = null;
        ticks(12);
        game(() -> { p().lerpVelocity(0, 0, 0); });
        ticks(3); // without a speed the player is off the ground for a tick
    }

    /** Jumps in two seconds with the key held. */
    private static int jumps() throws Exception {
        hold(mc().options.jumpKey, true);
        int n = 0;
        boolean up = false;
        for (long end = System.nanoTime() + 2_000_000_000L; System.nanoTime() < end; Thread.sleep(8)) {
            boolean now = game(() -> p().y > Y + 0.01);
            if (now && !up) n++;
            up = now;
        }
        hold(mc().options.jumpKey, false);
        ticks(12);
        return n;
    }

    public static void play(String name, Play play) throws Exception {
        String only = System.getenv("PITUFOS_ONLY");
        if (only != null && !only.isEmpty() && !List.of(only.split(",")).contains(name.split(" ")[0])) return;
        reset();
        int crashes = PitufosClient.modules().crashes;
        try {
            play.run();
            expect(PitufosClient.modules().crashes == crashes, "a module threw");
            System.out.println("RESULT " + name + ": passed");
        } catch (Throwable t) {
            failed.add(name);
            System.out.println("RESULT " + name + ": FAILED " + t.getMessage());
            t.printStackTrace();
        }
    }

    /** Into the flat world, with the rival. */
    public static void start() throws Exception {
        while (mc() == null) Thread.sleep(200);
        until(() -> mc().screen instanceof TitleScreen, "the title");
        game(() -> {
            mc().options.pauseOnUnfocus = false;
            mc().mouse = REAL_MOUSE;
            mc().startGame("combat" + System.nanoTime(), "combat", new WorldSettings(1, WorldSettings.GameMode.SURVIVAL, false, false, WorldGeneratorType.FLAT));
        });
        until(() -> p() != null && mc().screen == null, "the world");
        server(() -> {
            var server = mc().getServer();
            ServerWorld world = server.getWorld(0);
            for (String rule : new String[] {"doMobSpawning false", "doDaylightCycle false", "naturalRegeneration false"}) command("gamerule " + rule);
            me = server.getPlayerManager().get(mc().getSession().getUsername());
            rival = new ServerPlayerEntity(server, world, new GameProfile(UUID.nameUUIDFromBytes("Rival".getBytes()), "Rival"), new ServerPlayerInteractionManager(world));
            server.getPlayerManager().onLogin(new Deaf(), rival);
        });
        ticks(20);
        rival(40, Y, 40); // the server shows a player to the others once they moved
        ticks(10);
        reset();
        soon(() -> CombatRules.crosshairEntity() == mc().world.getPlayer("Rival"), "the rival");
        ticks(35); // new players take no damage for three seconds
    }

    public static void end() {
        System.out.println("RESULT the real mouse moved " + REAL_MOUSE.moved + " over the window, without any effect");
        if (!failed.isEmpty()) throw new AssertionError("failed: " + failed);
    }

    public static void run() throws Exception {
        start();

        play("HitSelect", () -> {
            give(0, Items.DIAMOND_SWORD, 1, 0);
            on("HitSelect");
            expect(server(() -> rival.takeDamage(net.minecraft.entity.damage.DamageSource.GENERIC, 1)), "the rival cannot be hurt yet");
            soon(() -> CombatRules.crosshairEntity() instanceof PlayerEntity other && other.damagedTimer > 0, "the first hit");
            click(mc().options.attackKey);
            ticks(3);
            expect(health() == 19, "hit while it does not count");
            ticks(12);
            expect(health() < 19, "the click got lost");
        });
        for (boolean hurt : new boolean[] {false, true}) play("HitSelect first hit " + (hurt ? "taken" : "waited"), () -> {
            give(0, Items.DIAMOND_SWORD, 1, 0);
            on("HitSelect", "First Hit Wait", 1000.0);
            ticks(5);
            click(mc().options.attackKey);
            ticks(8);
            expect(health() == 20, "hit first");
            if (hurt) server(() -> me.takeDamage(net.minecraft.entity.damage.DamageSource.GENERIC, 1));
            ticks(hurt ? 5 : 16);
            expect(health() < 20, "the click got lost");
        });
        play("HitSelect pause", () -> {
            give(0, Items.DIAMOND_SWORD, 1, 0);
            on("HitSelect", "Damage Tick", false, "Hit Pause", 800.0);
            click(mc().options.attackKey);
            soon(() -> health() < 20, "the first hit");
            server(() -> { rival.setHealth(20); rival.invulnerableTimer = 0; });
            click(mc().options.attackKey);
            ticks(8);
            expect(health() == 20, "the second hit did not wait");
            server(() -> rival.invulnerableTimer = 0);
            ticks(14);
            expect(health() < 20, "the second click got lost");
        });
        play("AntiBot rows", () -> {
            var other = (PlayerEntity) game(() -> mc().world.players.stream().filter(q -> q != p()).findFirst().orElseThrow());
            on("AntiBot", "Never Moved", true);
            ticks(5);
            expect(game(() -> dev.pitufos.client.modules.misc.AntiBot.isBot(other)), "who never moved is no bot");
            rival(0.5, Y, 5);
            ticks(8);
            expect(!game(() -> dev.pitufos.client.modules.misc.AntiBot.isBot(other)), "who moved is still a bot");
        });
        play("WTap stop sprint", () -> {
            on("WTap", "Reset With", "Stop Sprint");
            on("Toggle Sprint");
            rival(0.5, Y, 7);
            ticks(5);
            hold(mc().options.forwardKey, true);
            soon(() -> p().isSprinting() && CombatRules.crosshairEntity() != null, "the rival in reach");
            click(mc().options.attackKey);
            soon(() -> health() < 20 && !p().isSprinting(), "the walk");
            expect(game(() -> p().input.movementForward == 1), "W went up");
            soon(() -> p().isSprinting(), "the sprint again");
        });
        play("WTap", () -> {
            on("WTap");
            rival(0.5, Y, 6);
            ticks(5);
            hold(mc().options.forwardKey, true);
            game(() -> p().setSprinting(true));
            soon(() -> CombatRules.crosshairEntity() != null, "the rival in reach");
            click(mc().options.attackKey);
            soon(() -> p().input.movementForward == 0, "W to go up");
            soon(() -> p().input.movementForward == 1, "W to go down again");
            expect(health() < 20, "no hit");
        });
        for (String row : new String[] {"Only In Trades", "Weapon Only", "Reset With"}) play("WTap " + row, () -> {
            boolean sneak = row.equals("Reset With");
            on("WTap", row, sneak ? "Sneak" : (Object) true);
            rival(0.5, Y, 6);
            ticks(5);
            hold(mc().options.forwardKey, true);
            game(() -> p().setSprinting(true));
            soon(() -> CombatRules.crosshairEntity() != null, "the rival in reach");
            click(mc().options.attackKey);
            if (sneak) {
                soon(() -> p().input.sneaking && p().input.movementForward > 0, "the sneak");
                soon(() -> !p().input.sneaking, "the end of the sneak");
            } else for (int i = 0; i < 40; i++) {
                expect(game(() -> p().input.movementForward == 1), "W went up");
                Thread.sleep(10);
            }
            expect(health() < 20, "no hit");
        });
        play("STap", () -> {
            on("STap");
            click(mc().options.attackKey);
            soon(() -> p().input.movementForward == -1, "S");
            soon(() -> p().input.movementForward == 0, "S to go up");
        });
        for (String side : new String[] {"Right", "Left", "Smart right", "Smart left"}) play("KbDisplacement " + side, () -> {
            boolean smart = side.startsWith("Smart"), toRight = side.endsWith("ight");
            // facing +z, the right is -x: the ledge is on the side the rival should fly to
            if (smart) {
                server(() -> { for (int x = toRight ? -8 : 2; x <= (toRight ? -2 : 8); x++) for (int z = -2; z <= 8; z++) for (int y = 1; y < Y; y++)
                    me.world.setBlockState(new BlockPos(x, y, z), Blocks.AIR.defaultState()); });
                soon(() -> mc().world.isAir(new BlockPos(toRight ? -4 : 4, Y - 1, 4)), "the ledge");
            }
            on("KbDisplacement", "Direction", smart ? "Smart" : side);
            rival(0.5, Y, 6);
            ticks(5);
            hold(mc().options.forwardKey, true);
            game(() -> p().setSprinting(true));
            soon(() -> CombatRules.crosshairEntity() != null, "the rival in reach");
            click(mc().options.attackKey);
            soon(() -> push != null, "the knockback");
            double x = push.getVelocityX() / 8000.0;
            expect(toRight ? x < -0.25 : x > 0.25, "pushed by x " + x); // facing +z, the right is -x
            camera(0, 0);
        });
        play("HitSwap", () -> {
            give(0, Items.STICK, 1, 0);
            give(3, Items.DIAMOND_SWORD, 1, 0);
            on("HitSwap");
            click(mc().options.attackKey);
            ticks(8);
            expect(health() == 12, "health " + health());
            expect(p().inventory.selectedSlot == 0, "the slot stayed");
        });
        play("AimAssist", () -> {
            on("AimAssist", "Only On Rotate", false, "Stop On Hitbox", false);
            look(35, 20);
            soon(() -> Math.abs(p().yaw) < 2 && Math.abs(p().pitch) < 3, "the camera on the rival");
        });
        play("AimAssist to the side", () -> {
            on("AimAssist", "Only On Rotate", false, "Vertical Speed", 0.0, "Aim Drift", 100.0);
            look(35, 40);
            soon(() -> Math.abs(p().yaw) < 9, "the camera on the rival");
            expect(game(() -> p().pitch == 40), "it went up or down");
        });
        play("Triggerbot", () -> {
            give(0, Items.WOODEN_SWORD, 1, 0);
            on("Triggerbot");
            ticks(28);
            float lost = 20 - health();
            expect(lost == 10 || lost == 15, "lost " + lost + " in 28 ticks"); // 5 per hit, one per half second
        });
        play("SilentAura", () -> {
            on("SilentAura", "Render Dot", true);
            game(() -> mc().options.perspective = 1);
            look(60, 10);
            ticks(10);
            float lost = 20 - health();
            picture("combat-aura");
            game(() -> mc().options.perspective = 0);
            expect(lost > 0, "no hit");
            camera(60, 10);
        });
        play("SilentAura walking", () -> {
            rival(0.5, Y, 30);
            Module aura = on("SilentAura");
            game(() -> dev.pitufos.client.rotation.Rotations.clear());
            rival(3.4, Y, 0.5);
            hold(mc().options.forwardKey, true);
            ticks(12);
            double[] at = server(() -> new double[] {me.x, me.z});
            expect(Math.abs(at[0] - 0.5) < 0.4 && at[1] > 1.5, "walked to " + at[0] + ", " + at[1]);
            expect(aura.isEnabled(), "off");
        });
        play("AntiMisclick", () -> {
            rival(0.5, Y, 7);
            block(0, Y, 2, Blocks.ENDER_CHEST);
            give(0, Items.DIAMOND_SWORD, 1, 0);
            give(1, Items.FIREWORKS, 2, 0);
            look(0, 38);
            Module m = on("AntiMisclick");
            click(mc().options.useKey);
            ticks(8);
            expect(game(() -> mc().screen == null), "the chest opened");
            game(() -> m.setEnabled(false));
            click(mc().options.useKey);
            soon(() -> mc().screen != null, "the chest without the module");
            game(() -> p().closeMenu());
            block(0, Y, 2, Blocks.AIR);
            game(() -> { m.setEnabled(true); p().inventory.selectedSlot = 1; });
            ticks(3);
            click(mc().options.useKey);
            ticks(6);
            expect(count(Items.FIREWORKS) == 2, "a rocket flew");
        });
        play("JumpReset", () -> {
            on("JumpReset", "Chance", 100.0, "Accuracy", 100.0);
            boolean[] jumped = {false};
            server(() -> { rival.yaw = 180; rival.attack(me); });
            for (int i = 0; i < 40; i++, Thread.sleep(8)) jumped[0] |= game(() -> p().input.jumping);
            expect(jumped[0], "no jump");
        });
        play("AutoPot", () -> {
            rival(0.5, Y, 7);
            for (int slot = 4; slot < 7; slot++) give(slot, Items.POTION, 1, HEALING);
            look(0, -10);
            on("AutoPot");
            server(() -> me.setHealth(6));
            ticks(30);
            float now = server(me::getHealth);
            expect(now > 10, "health " + now);
            expect(count(Items.POTION) == 2, count(Items.POTION) + " potions left");
            expect(p().inventory.selectedSlot == 0, "the slot stayed");
            camera(0, -10);
        });
        play("AutoPot two", () -> {
            rival(0.5, Y, 7);
            for (int slot = 4; slot < 7; slot++) give(slot, Items.POTION, 1, HEALING);
            on("AutoPot", "Two Potions At", 5.0, "Health", 5.0);
            server(() -> me.setHealth(4));
            ticks(12);
            expect(count(Items.POTION) == 1, count(Items.POTION) + " potions left");
            soon(() -> p().inventory.selectedSlot == 0, "the slot again");
        });
        play("AutoPotRefill opens", () -> {
            for (int slot = 9; slot < 12; slot++) give(slot, Items.POTION, 1, HEALING);
            Module m = on("AutoPotRefill", "Open Inventory", true);
            soon(() -> mc().screen instanceof SurvivalInventoryScreen, "the inventory");
            soon(() -> mc().screen == null, "the end");
            expect(!m.isEnabled(), "it is still on");
            int hotbar = server(() -> { int n = 0; for (int i = 0; i < 9; i++) if (me.inventory.items[i] != null) n++; return n; });
            expect(hotbar == 3, hotbar + " potions in the hotbar");
        });
        play("AutoPotRefill soups", () -> {
            for (int slot = 9; slot < 12; slot++) give(slot, slot == 9 ? Items.RABBIT_STEW : Items.MUSHROOM_STEW, 1, 0);
            Module m = on("AutoPotRefill");
            game(() -> mc().openScreen(new SurvivalInventoryScreen(p())));
            ticks(6);
            expect(server(() -> me.inventory.items[9] != null), "took a soup with Soups Too off");
            game(() -> m.setEnabled(false));
            on("AutoPotRefill", "Soups Too", true);
            ticks(12);
            game(() -> p().closeMenu());
            ticks(3);
            expect(server(() -> me.inventory.items[9] == null && me.inventory.items[11] == null && me.inventory.items[2] != null), "the soups stayed");
        });
        play("AutoPotRefill", () -> {
            for (int slot = 9; slot < 12; slot++) give(slot, Items.POTION, 1, HEALING);
            give(12, Items.POTION, 1, POISON);
            on("AutoPotRefill");
            game(() -> mc().openScreen(new SurvivalInventoryScreen(p())));
            ticks(12);
            game(() -> p().closeMenu());
            ticks(3);
            int hotbar = server(() -> { int n = 0; for (int i = 0; i < 9; i++) if (me.inventory.items[i] != null) n++; return n; });
            expect(hotbar == 3, hotbar + " potions in the hotbar");
        });
        for (String mode : new String[] {"Normal", "Silent"}) play("QuickThrow " + mode, () -> {
            give(2, Items.ENDER_PEARL, 4, 0);
            give(5, Items.POTION, 1, POISON);
            look(90, -20);
            on("QuickThrow", "Pearl Key", Keyboard.KEY_R, "Potion Key", Keyboard.KEY_V, "Mode", mode);
            game(() -> PitufosClient.modules().pressed(Keyboard.KEY_R));
            ticks(6);
            expect(count(Items.ENDER_PEARL) == 3, "no pearl thrown");
            game(() -> PitufosClient.modules().pressed(Keyboard.KEY_V));
            ticks(6);
            expect(count(Items.POTION) == 0, "no potion thrown");
            expect(p().inventory.selectedSlot == 0, "the slot stayed");
            ticks(40);
            double x = server(() -> me.x);
            expect(x < -8, "the pearl went to x " + x);
        });
        for (boolean moving : new boolean[] {false, true}) play("PearlGrappling " + (moving ? "moving" : "still"), () -> {
            give(2, Items.ENDER_PEARL, 4, 0);
            rival(0.5, Y, 20);
            Module m = on("PearlGrappling");
            look(12, 5);
            double[] x = {0.5};
            for (int tick = 0; tick < 60; tick++) {
                // The server runs this once per tick, and the rival walks as steadily as a player.
                boolean arrived = server(() -> {
                    if (moving) rival.setPosition(x[0] += 0.2, Y, 20);
                    return me.z > 12;
                });
                if (arrived) break;
                if (tick == 15) press(m);
            }
            expect(distance() < 3, "landed " + distance() + " blocks away");
        });
        play("AutoCobweb manual", () -> {
            rival(0.5, Y, 7);
            give(3, Item.byBlock(Blocks.WEB), 4, 0);
            Module m = on("AutoCobweb");
            look(0, 40);
            press(m);
            ticks(8);
            expect(at(0, Y, 2) == Blocks.WEB, "no web");
            expect(p().inventory.selectedSlot == 0, "the slot stayed");
        });
        play("AutoCobweb feet", () -> {
            give(3, Item.byBlock(Blocks.WEB), 4, 0);
            Module m = on("AutoCobweb", "Mode", "At Feet", "Head Trap", true);
            press(m);
            ticks(10);
            expect(at(0, Y, 3) == Blocks.WEB || at(0, Y, 2) == Blocks.WEB, "no web at the feet");
            expect(count(Item.byBlock(Blocks.WEB)) == 2, "no second web");
            camera(0, 0);
        });
        play("AutoCobweb auto", () -> {
            give(3, Item.byBlock(Blocks.WEB), 4, 0);
            rival(0.5, Y + 9, 3.5);
            on("AutoCobweb", "Mode", "Auto", "Only When Falling", true, "Lead Time", 300.0);
            double y = Y + 9, speed = 0;
            for (; y > Y; Thread.sleep(50)) {
                speed = (speed - 0.08) * 0.98;
                y = Math.max(Y, y + speed);
                rival(0.5, y, 3.5);
            }
            ticks(3);
            expect(count(Item.byBlock(Blocks.WEB)) == 3, count(Item.byBlock(Blocks.WEB)) + " webs left");
            expect(at(0, Y, 3) == Blocks.WEB, "no web where the rival lands");
        });
        play("AutoDrain legit", () -> {
            rival(0.5, Y, 7);
            block(0, Y - 1, 2, Blocks.WATER);
            give(3, Items.BUCKET, 1, 0);
            on("AutoDrain", "Swap", "Normal");
            look(0, 45);
            ticks(10);
            expect(count(Items.WATER_BUCKET) == 1 && at(0, Y - 1, 2) == Blocks.AIR, "not scooped");
            expect(p().inventory.selectedSlot == 0, "the slot stayed");
            // what the player pours stays
            give(3, Items.BUCKET, 1, 0);
            give(1, Items.WATER_BUCKET, 1, 0);
            game(() -> { p().inventory.selectedSlot = 1; });
            ticks(2);
            click(mc().options.useKey);
            ticks(15);
            expect(at(0, Y - 1, 2) == Blocks.WATER, "own water is gone");
        });
        play("AutoDrain silent", () -> {
            rival(0.5, Y, 7);
            block(2, Y - 1, -1, Blocks.LAVA);
            give(3, Items.BUCKET, 1, 0);
            on("AutoDrain", "Swap", "Silent", "Mode", "Silent Aim");
            ticks(12);
            expect(count(Items.LAVA_BUCKET) == 1, "not scooped");
            expect(p().inventory.selectedSlot == 0, "the slot stayed");
            camera(0, 0);
        });
        play("ToggleSprint", () -> {
            rival(6, Y, 6);
            hold(mc().options.forwardKey, true);
            ticks(4);
            expect(!p().isSprinting(), "sprints without the module");
            Module m = on("Toggle Sprint");
            soon(() -> p().isSprinting(), "the sprint");
            ticks(6); // the server sends the sprint back to the player
            game(() -> m.setEnabled(false));
            expect(!p().isSprinting(), "still sprints after the module went off");
            on("Toggle Sprint", "Mode", "Toggle");
            ticks(4);
            expect(!p().isSprinting(), "Toggle sprints before the key");
            click(mc().options.sprintKey);
            soon(() -> p().isSprinting(), "the sprint after the key");
            ticks(6);
            click(mc().options.sprintKey);
            soon(() -> !p().isSprinting(), "the end after the second press");
        });
        play("ToggleSprint invisible", () -> {
            rival(6, Y, 6);
            on("Toggle Sprint", "Not While Invisible", true);
            hold(mc().options.forwardKey, true);
            soon(() -> p().isSprinting(), "the sprint");
            server(() -> me.setInvisible(true));
            soon(() -> !p().isSprinting(), "the end while invisible");
            ticks(3);
            expect(!p().isSprinting(), "sprints while invisible");
            server(() -> me.setInvisible(false));
            soon(() -> p().isSprinting(), "the sprint once visible");
        });
        play("NoJumpDelay", () -> {
            block(0, Y + 2, 0, Blocks.STONE);
            int slow = jumps();
            on("No Jump Delay");
            int fast = jumps();
            System.out.println("RESULT jumps in two seconds under a ceiling: " + slow + ", with the module " + fast);
            expect(slow <= 5 && fast >= slow * 2, slow + " jumps, with the module " + fast);
        });
        for (String mode : new String[] {"Vanilla", "3D"}) play("Fly " + mode, () -> {
            rival(6, Y, 6);
            on("Fly", "Mode", mode);
            int start = game(() -> p().ticks);
            hold(mc().options.jumpKey, true);
            soon(() -> p().y > Y + 4, "the climb");
            hold(mc().options.jumpKey, false);
            int took = game(() -> p().ticks) - start;
            expect(took < 25, "four blocks took " + took + " ticks");
            ticks(8);
            double high = p().y;
            ticks(90); // a server without flight kicks after 80
            expect(Math.abs(p().y - high) < 0.6 && !p().onGround, "went from " + high + " to " + p().y);
            hold(mc().options.forwardKey, true);
            ticks(8);
            hold(mc().options.forwardKey, false);
            expect(p().z > 1.5, "forward to " + p().z);
            hold(mc().options.sneakKey, true);
            soon(() -> p().onGround, "the ground");
            hold(mc().options.sneakKey, false);
            ticks(4);
            expect(server(me::getHealth) == 20, "the landing cost " + (20 - server(me::getHealth)));
            game(() -> PitufosClient.modules().all().forEach(m -> m.setEnabled(false)));
            expect(game(() -> !p().abilities.flying && p().abilities.getFlySpeed() == 0.05f), "flight stayed after the module");
        });
        play("Fly Creative", () -> {
            Module m = on("Fly", "Mode", "Creative");
            soon(() -> p().abilities.canFly, "the permission");
            game(() -> m.setEnabled(false));
            expect(!p().abilities.canFly, "the permission stayed");
        });
        play("Fly Jetpack and Glide", () -> {
            rival(6, Y, 6);
            on("Fly", "Mode", "Jetpack");
            hold(mc().options.jumpKey, true);
            ticks(24);
            hold(mc().options.jumpKey, false);
            expect(p().y > Y + 6, "the jetpack rose to " + p().y);
            on("Fly", "Mode", "Glide");
            ticks(6);
            double from = p().y;
            ticks(20);
            expect(from - p().y > 1 && from - p().y < 3, "glided down " + (from - p().y) + " in a second");
            soon(() -> { p().velocityY = -0.5; return p().onGround; }, "the ground");
            ticks(4);
            expect(server(me::getHealth) == 20, "the landing cost " + (20 - server(me::getHealth)));
        });
        // last: the blast also hits the player and leaves a hole
        // Why SafeCart and InstaCart are not here: a cart on its rail hurts nobody in this version.
        for (boolean rail : new boolean[] {true, false}) play("Carts " + (rail ? "on a rail" : "on the ground"), () -> {
            block(0, Y, 5, rail ? Blocks.RAIL : Blocks.AIR);
            TntMinecartEntity cart = server(() -> {
                TntMinecartEntity e = new TntMinecartEntity(me.world, 0.5, Y + 0.0625, 5.5);
                me.world.addEntity(e);
                return e;
            });
            ticks(6);
            server(() -> {
                ArrowEntity arrow = new ArrowEntity(me.world, 0.5, Y + 3, 5.5);
                arrow.velocityY = -3;
                arrow.setOnFireFor(5);
                me.world.addEntity(arrow);
            });
            ticks(6);
            float lost = 20 - health();
            expect(cart.removed, "no explosion");
            expect(rail ? lost <= 1 : lost > 5, "lost " + lost);
        });
        end();
    }

    private CombatTest() {}
}
