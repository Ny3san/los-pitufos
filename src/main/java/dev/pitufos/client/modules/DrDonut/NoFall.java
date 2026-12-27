package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/** After a fall the server is told for some packets that the player is still in the air, a hair above the ground. */
public final class NoFall extends Module {
    private static final int LANDINGS = 4;
    private static final double SAFE = 3, NUDGE = 1e-8;
    private boolean falling;
    private int landed;

    public NoFall() {
        super("NoFall", "Tries to take no fall damage on DonutSMP by hiding the landing. The server can notice it.", Category.DRDONUT, "Player");
    }

    @Override public void onEnable() { falling = false; landed = 0; }

    @Override public Packet<?> onSend(Packet<?> packet) {
        if (!(packet instanceof ServerboundMovePlayerPacket move) || mc.player == null) return packet;
        var p = mc.player;
        if (p.fallDistance > SAFE) falling = true;
        if (p.isFallFlying() || p.getAbilities().flying) falling = false;
        if (falling && move.isOnGround() && ++landed > LANDINGS) falling = false;
        if (!falling) {
            landed = 0;
            return packet;
        }
        return new ServerboundMovePlayerPacket.PosRot(move.getX(p.getX()), move.getY(p.getY()) + (landed % 2 == 1 ? NUDGE : 0), move.getZ(p.getZ()),
            move.getYRot(p.getYRot()), move.getXRot(p.getXRot()), false, move.horizontalCollision());
    }
}
