package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/** Holds the player where they are. {@code LocalPlayerMixin} skips the movement, and nothing about it is sent. */
public final class AirStuck extends Module {
    private static AirStuck self;

    { addBindMode(); }

    public AirStuck() {
        super("AirStuck", "Freezes you in the air: you stop moving and falling until you switch it off. Easy for the server to notice.", Category.DRDONUT, "Player");
        self = this;
    }

    public static boolean active() { return self != null && self.isEnabled(); }

    @Override protected boolean startsWithGame() { return false; }
    @Override public void onTick() { if (mc.player == null) setEnabled(false); }

    @Override public Packet<?> onSend(Packet<?> packet) {
        return packet instanceof ServerboundMovePlayerPacket || packet instanceof ServerboundClientTickEndPacket ? null : packet;
    }
}
