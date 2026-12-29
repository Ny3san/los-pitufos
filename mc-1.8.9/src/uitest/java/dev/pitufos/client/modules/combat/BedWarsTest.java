package dev.pitufos.client.modules.combat;

import static dev.pitufos.client.gui.MenuTest.*;
import static dev.pitufos.client.modules.combat.CombatTest.*;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

/** The modules for BedWars and for clicking, {@code PITUFOS_TEST=bedwars}. */
public final class BedWarsTest {
    private static Block at(int x, int y, int z) throws Exception { return server(() -> me.world.getBlockState(new BlockPos(x, y, z)).getBlock()); }
    private static int slot() throws Exception { return game(() -> p().inventory.selectedSlot); }
    private static void press(Module m) throws Exception { game(m::onKeybind); }

    /** Three blocks deep from z = 2 on. */
    private static void pit() throws Exception {
        rival(-7, Y, -7);
        server(() -> { for (int x = -8; x <= 8; x++) for (int z = 2; z <= 8; z++) for (int y = 1; y < Y; y++) me.world.setBlockState(new BlockPos(x, y, z), Blocks.AIR.defaultState()); });
        ticks(4);
        soon(() -> { for (int x = -8; x <= 8; x++) for (int z = 2; z <= 8; z++) if (!Scaffold.open(new BlockPos(x, Y - 1, z))) return false; return true; }, "the pit on the client");
    }

    private static int wool(int y) throws Exception {
        return server(() -> {
            int n = 0;
            for (int x = -8; x <= 8; x++) for (int z = 2; z <= 8; z++) if (me.world.getBlockState(new BlockPos(x, y, z)).getBlock() == Blocks.WOOL) n++;
            return n;
        });
    }

    private static void camera(float yaw, float pitch) throws Exception { expect(game(() -> p().yaw == yaw && p().pitch == pitch), "the camera moved"); }

    /** Walks from the edge over the pit; fails when the player falls. */
    private static void cross(double z) throws Exception {
        double[] low = {99};
        for (long end = System.nanoTime() + 7_000_000_000L; ; Thread.sleep(8)) {
            double[] at = game(() -> new double[] {p().y, p().z});
            low[0] = Math.min(low[0], at[0]);
            if (at[0] < Y - 0.01) throw new AssertionError("fell to " + at[0] + " at z " + at[1] + " with " + wool(Y - 1) + " blocks placed, client under: " + game(() -> mc().world.getBlockState(new BlockPos(p().x, Y - 1, p().z)).getBlock()));
            if (at[1] > z) return;
            if (System.nanoTime() > end) throw new AssertionError("only got to z " + at[1] + ", " + wool(Y - 1) + " blocks placed");
        }
    }

    public static void run() throws Exception {
        start();
        for (float yaw : new float[] {0, 30, -45}) play("Scaffold " + (int) yaw, () -> {
            pit();
            give(2, Item.byBlock(Blocks.WOOL), 64, 0);
            look(yaw, 10);
            on("Scaffold");
            long from = System.nanoTime();
            hold(mc().options.forwardKey, true);
            cross(5);
            if (yaw == 0) {
                game(() -> mc().options.perspective = 1);
                hold(mc().options.forwardKey, false);
                game(() -> p().yaw = 0);
                hold(mc().options.forwardKey, true);
                Thread.sleep(120);
            }
            cross(7);
            System.out.println("RESULT Scaffold took " + (System.nanoTime() - from) / 1_000_000 + " ms for 6.5 blocks to the side of yaw " + yaw + ", x " + p().x + ", " + wool(Y - 1) + " blocks");
            camera(yaw, 10);
            double wantedX = 0.5 - Math.tan(Math.toRadians(yaw)) * 6.5;
            expect(Math.abs(p().x - wantedX) < 1, "drifted to x " + p().x + " instead of " + wantedX);
            hold(mc().options.forwardKey, false);
            game(() -> { module("Scaffold").setEnabled(false); mc().options.perspective = 0; });
            expect(slot() == 0, "the slot stayed");
        });
        for (float yaw : new float[] {0, 30}) for (double chance : new double[] {50, 20}) play("Scaffold chance " + (int) yaw + ", " + (int) chance + "%", () -> {
            pit();
            give(2, Item.byBlock(Blocks.WOOL), 64, 0);
            look(yaw, 10);
            on("Scaffold", "Chance", chance);
            long from = System.nanoTime();
            hold(mc().options.forwardKey, true);
            cross(6);
            System.out.println("RESULT Scaffold with chance took " + (System.nanoTime() - from) / 1_000_000 + " ms");
            camera(yaw, 10);
        });
        play("Scaffold view", () -> {
            pit();
            give(0, Item.byBlock(Blocks.WOOL), 64, 0);
            look(0, 10);
            on("Scaffold");
            game(() -> mc().options.perspective = 1);
            hold(mc().options.forwardKey, true);
            cross(4);
            float[] seen = {0};
            for (int i = 0; i < 12; i++, Thread.sleep(15)) seen[0] = Math.max(seen[0], game(() -> { dev.pitufos.client.rotation.Rotations.show(p(), 1); float now = p().pitch; dev.pitufos.client.rotation.Rotations.hide(p()); return now; }));
            shot("bedwars-scaffold");
            hold(mc().options.forwardKey, false);
            expect(seen[0] > 60, "the model looks " + seen[0] + " down");
            camera(0, 10);
            ticks(8);
            expect(game(() -> !dev.pitufos.client.rotation.Rotations.silentActive()), "the head did not come back");
            shot("bedwars-scaffold-after");
            game(() -> mc().options.perspective = 0);
        });
        play("Scaffold jumping", () -> {
            pit();
            give(2, Item.byBlock(Blocks.WOOL), 64, 0);
            on("Scaffold");
            hold(mc().options.jumpKey, true);
            hold(mc().options.forwardKey, true);
            cross(7);
            expect(wool(Y) == 0, wool(Y) + " blocks too high");
        });
        play("Scaffold tower", () -> {
            rival(-7, Y, -7);
            give(2, Item.byBlock(Blocks.WOOL), 64, 0);
            on("Scaffold", "Swap", "Silent");
            hold(mc().options.jumpKey, true);
            soon(() -> p().y > Y + 3, "the tower");
            hold(mc().options.jumpKey, false);
            expect(at(0, Y, 0) == Blocks.WOOL && at(0, Y + 1, 0) == Blocks.WOOL, "no tower");
            expect(slot() == 0, "the slot stayed");
        });
        // the edge comes at another point of the step each time
        for (boolean sprint : new boolean[] {false, true}) play("Scaffold empty" + (sprint ? " sprinting" : ""), () -> {
            pit();
            on("Scaffold");
            for (int i = 0; i < 10; i++) {
                double z = 1.95 - i * 0.07;
                server(() -> me.networkHandler.teleport(0.5, Y, z, 0, 0));
                ticks(3);
                hold(mc().options.forwardKey, true);
                if (sprint) game(() -> p().setSprinting(true));
                ticks(14);
                hold(mc().options.forwardKey, false);
                expect(game(() -> p().y > Y - 0.01 && p().z > 2), "from z " + z + " to y " + p().y + ", z " + p().z);
                ticks(2);
            }
        });
        play("Eagle", () -> {
            pit();
            give(0, Item.byBlock(Blocks.WOOL), 64, 0);
            look(180, 82);
            on("Eagle");
            hold(mc().options.backKey, true);
            soon(() -> p().isSneaking(), "the sneak");
            hold(mc().options.useKey, true);
            cross(5);
            shot("bedwars-eagle");
            hold(mc().options.backKey, false);
            hold(mc().options.useKey, false);
            ticks(5);
            System.out.println("RESULT Eagle placed " + wool(Y - 1));
        });
        play("Eagle rows", () -> {
            pit();
            give(0, Item.byBlock(Blocks.WOOL), 64, 0);
            server(() -> me.networkHandler.teleport(0.5, Y, 2.15, 180, 30));
            look(180, 30);
            on("Eagle");
            ticks(4);
            expect(game(() -> !p().isSneaking()), "sneaks while looking ahead");
            look(180, 80);
            soon(() -> p().isSneaking(), "the sneak");
            on("Eagle", "Only Placing", true);
            soon(() -> !p().isSneaking(), "the end of the sneak without the use button");
        });
        play("Block choice", () -> {
            give(2, Item.byBlock(Blocks.OBSIDIAN), 64, 0);
            give(6, Item.byBlock(Blocks.WOOL), 5, 0);
            expect(game(() -> Scaffold.blocks(p())) == 6, "obsidian before wool");
            game(() -> p().inventory.selectedSlot = 2);
            expect(game(() -> Scaffold.blocks(p())) == 2, "not the held block");
        });
        play("Section", () -> {
            for (String name : new String[] {"Scaffold", "Eagle", "AutoTool", "AutoBlockIn", "BedESP"})
                expect(dev.pitufos.client.module.Section.of(module(name)) == dev.pitufos.client.module.Section.BEDWARS, name + " is in another section");
        });
        for (String mode : new String[] {"Legit", "Blatant"}) play("AutoClick " + mode, () -> {
            give(0, Items.WOODEN_SWORD, 1, 0);
            int[] hits = {0};
            Module counter = new Module("Counter", "", Category.COMBAT, "Sword") { @Override public void onAttack(Entity target) { hits[0]++; } };
            game(() -> { PitufosClient.modules().all().add(counter); counter.setEnabled(true); });
            try {
                on("AutoClick", "Mode", mode);
                hold(mc().options.attackKey, true);
                for (int i = 0; i < 6; i++) {
                    ticks(10);
                    server(() -> rival.setHealth(20));
                }
                hold(mc().options.attackKey, false);
                System.out.println("RESULT AutoClick: " + hits[0] / 3.0 + " hits per second");
                expect(hits[0] >= 25 && hits[0] <= 40, hits[0] + " hits in three seconds");
                int now = hits[0];
                ticks(10);
                expect(hits[0] == now, "clicks without the button");
            } finally {
                game(() -> PitufosClient.modules().all().remove(counter));
            }
        });
        play("AutoClick breaking", () -> {
            rival(-7, Y, -7);
            give(0, Items.WOODEN_SWORD, 1, 0);
            block(0, Y + 1, 2, Blocks.WOOL);
            on("AutoClick");
            hold(mc().options.attackKey, true);
            ticks(50);
            expect(at(0, Y + 1, 2) == Blocks.AIR, "the block is still there");
        });
        for (int n = 0; n < 5; n++) play("BlockHit " + n, () -> {
            give(0, Items.DIAMOND_SWORD, 1, 0);
            on("BlockHit");
            game(() -> mc().options.perspective = 1);
            click(mc().options.attackKey);
            soon(() -> server(me::isSwordBlocking), "the block");
            shot("bedwars-block");
            soon(() -> !server(me::isSwordBlocking), "the end of the block");
            expect(game(() -> !mc().options.useKey.isPressed()), "the use key is stuck");
            expect(server(rival::getHealth) < 20, "no hit");
            game(() -> mc().options.perspective = 0);
        });
        play("RodMacro", () -> {
            give(0, Items.DIAMOND_SWORD, 1, 0);
            give(3, Items.FISHING_ROD, 1, 0);
            Module m = on("RodMacro");
            press(m);
            soon(() -> p().inventory.selectedSlot == 3 && server(() -> me.fishingBobber != null), "the cast");
            soon(() -> p().inventory.selectedSlot == 0, "the sword");
            soon(() -> server(() -> me.fishingBobber == null), "the line to come in");
        });
        play("AutoTool", () -> {
            rival(-7, Y, -7);
            give(0, Items.DIAMOND_SWORD, 1, 0);
            give(3, Items.WOODEN_PICKAXE, 1, 0);
            give(5, Items.DIAMOND_PICKAXE, 1, 0);
            block(0, Y + 1, 2, Blocks.STONE);
            on("AutoTool");
            ticks(5);
            expect(slot() == 0, "swapped without a click");
            hold(mc().options.attackKey, true);
            soon(() -> p().inventory.selectedSlot == 5, "the best pickaxe");
            soon(() -> at(0, Y + 1, 2) == Blocks.AIR, "the block to break");
            hold(mc().options.attackKey, false);
            ticks(1);
            expect(slot() == 5, "no Swap Back Delay");
            soon(() -> p().inventory.selectedSlot == 0, "the sword again");
        });
        play("AutoTool sword", () -> {
            give(0, Items.STICK, 1, 0);
            give(3, Items.WOODEN_SWORD, 1, 0);
            give(5, Items.DIAMOND_SWORD, 1, 0);
            on("AutoTool");
            hold(mc().options.attackKey, true);
            ticks(6);
            expect(slot() == 0, "took the stick away with Sword off");
            on("AutoTool", "Sword", true);
            soon(() -> p().inventory.selectedSlot == 5, "the best sword");
            hold(mc().options.attackKey, false);
            soon(() -> p().inventory.selectedSlot == 0, "the stick again");
        });
        for (String mode : new String[] {"Legit", "Blatant"}) for (double x : new double[] {0.5, 0.95}) play("AutoBlockIn " + mode + " " + x, () -> {
            rival(-7, Y, -7);
            give(2, Item.byBlock(Blocks.WOOL), 64, 0);
            server(() -> me.networkHandler.teleport(x, Y, 0.5, 0, 0));
            ticks(8);
            game(() -> mc().options.perspective = 1);
            long from = System.nanoTime();
            press(on("AutoBlockIn", "Mode", mode));
            ticks(6);
            shot("bedwars-blockin-" + (int) (x * 100));
            int far = x < 0.9 ? 0 : 1;
            soon(() -> at(0, Y + 2, 0) == Blocks.WOOL && at(far, Y + 2, 0) == Blocks.WOOL, "the roof", 8);
            System.out.println("RESULT AutoBlockIn at x " + x + " (" + mode + ") took " + (System.nanoTime() - from) / 1_000_000 + " ms");
            for (int y = Y; y < Y + 2; y++) for (int cell = 0; cell <= far; cell++)
                expect(at(cell, y, 1) == Blocks.WOOL && at(cell, y, -1) == Blocks.WOOL, "a hole at " + cell + ", " + y);
            for (int y = Y; y < Y + 2; y++) expect(at(-1, y, 0) == Blocks.WOOL && at(far + 1, y, 0) == Blocks.WOOL, "a hole at the side, " + y);
            ticks(6);
            expect(slot() == 0, "the slot stayed");
            camera(0, 0);
            game(() -> mc().options.perspective = 0);
        });
        play("BedESP", () -> {
            rival(-7, Y, -7);
            server(() -> {
                command("setblock 1 4 5 minecraft:bed 0");
                command("setblock 1 4 6 minecraft:bed 8");
                for (int x = 0; x <= 2; x++) for (int z = 4; z <= 7; z++) for (int y = Y; y <= Y + 1; y++)
                    if (x != 1 || z == 4 || z == 7 || y > Y) command("setblock " + x + " " + y + " " + z + " minecraft:" + (x == 0 ? "wool 0 replace" : x == 1 ? "end_stone 0" : "obsidian 0"));
                command("setblock 1 4 5 minecraft:bed 0");
                command("setblock 1 4 6 minecraft:bed 8");
            });
            on("BedESP");
            picture("bedwars-bed");
        });
        end();
    }

    private BedWarsTest() {}
}
