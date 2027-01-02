package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;

/** The server normally leaves out dark sections. One that is sent although it holds no sky light was opened by someone. */
public final class DarkChunks extends ChunkMarker {
    private final NumberSetting top = add(new NumberSetting("Highest Y", 48, -48, 48, 16).whole().desc("Only looks at sections that start at or below this height."));

    public DarkChunks() {
        super("Dark Chunks", "Marks chunks whose underground light was touched, a sign of a base. Works while you are above Y 0.", "Bases");
        addDisplay(new ColorSetting("Color", "#FF66D9"));
    }

    @Override public void onPacketApplied(Packet<?> packet) {
        if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) look(chunk.getX(), chunk.getZ(), chunk.getLightData());
        else if (packet instanceof ClientboundLightUpdatePacket light) look(light.getX(), light.getZ(), light.getLightData());
    }

    private void look(int cx, int cz, ClientboundLightUpdatePacketData light) {
        // below Y 0 the player's own tunnels do the same
        if (mc.player == null || mc.level == null || mc.player.getY() < 0 || !mc.level.dimensionType().hasSkyLight()) return;
        int section = darkSection(light, mc.level.getLightEngine().getMinLightSection(), top.intValue() >> 4);
        if (section != Integer.MIN_VALUE) mark(cx, cz, section << 4, (section << 4) + 15, 0, "touched light");
    }

    private static int darkSection(ClientboundLightUpdatePacketData light, int lowest, int highest) {
        List<byte[]> sent = light.getSkyUpdates();
        var mask = light.getSkyYMask();
        int index = 0;
        for (int bit = mask.nextSetBit(0); bit >= 0 && index < sent.size(); bit = mask.nextSetBit(bit + 1), index++) {
            if (lowest + bit > highest) break;
            if (empty(sent.get(index))) return lowest + bit;
        }
        return Integer.MIN_VALUE;
    }

    private static boolean empty(byte[] light) {
        for (byte b : light) if (b != 0) return false;
        return true;
    }
}
