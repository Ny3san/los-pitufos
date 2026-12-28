package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/** This version counts the fall on the server and starts again whenever the player says they stand on the ground, so they say it on the way down. */
public final class NoFall extends Module {
    /** Blocks between two such packets. Three blocks do no damage yet. */
    private static final double STEP = 2;
    /** How far the player had fallen at the last one. */
    private float told;

    public NoFall() {
        super("NoFall", "Takes no fall damage: on the way down it tells the server that you stand on the ground. The server can notice it.", Category.DRDONUT, "Player");
    }

    @Override public void onEnable() { told = 0; }

    @Override public Packet<?> onSend(Packet<?> packet) {
        if (!(packet instanceof PlayerMoveC2SPacket move) || mc.player == null) return packet;
        float fallen = mc.player.fallDistance;
        if (fallen < told) told = 0; // landed since
        if (move.getOnGround() || mc.player.abilities.flying || fallen - told <= STEP) return packet;
        told = fallen;
        if (!move.hasPos()) return move.hasAngles() ? new PlayerMoveC2SPacket.Angles(move.getYaw(), move.getPitch(), true) : new PlayerMoveC2SPacket(true);
        return move.hasAngles() ? new PlayerMoveC2SPacket.PositionAndAngles(move.getX(), move.getMinY(), move.getZ(), move.getYaw(), move.getPitch(), true)
            : new PlayerMoveC2SPacket.Position(move.getX(), move.getMinY(), move.getZ(), true);
    }
}
