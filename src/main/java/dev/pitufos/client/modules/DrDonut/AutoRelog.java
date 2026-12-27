package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.level.Level;

/** Leaves as soon as the player gets below a height and comes back after a while. */
public final class AutoRelog extends Module {
    /** Blocks above the height, and ticks up there, before it works again. Without them it would loop. */
    private static final int ABOVE = 4, ARM = 40;
    private final NumberSetting height = add(new NumberSetting("Y Level", 0, -60, 16, 1).desc("Leaves when you get below this height, in the Overworld."));
    private final NumberSetting delay = add(new NumberSetting("Rejoin Delay", 3, 1, 30, 0.5).suffix("s").desc("Time until it joins again."));
    private int above, wait;
    private ServerData server;

    public AutoRelog() {
        super("AutoRelog", "Leaves and joins the server again when you fall or dig below a height.", Category.DRDONUT, "Player");
    }

    @Override public void onEnable() { above = 0; server = null; }

    @Override public void onTick() {
        if (server != null) {
            if (--wait <= 0) {
                ServerData to = server;
                server = null;
                // on another screen the player went on by hand
                if (mc.gui.screen() instanceof DisconnectedScreen) ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, ServerAddress.parseString(to.ip), to, false, null);
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD || !Donut.online()) {
            above = 0;
            return;
        }
        double y = mc.player.getY();
        if (y >= height.dbl() + ABOVE) above++;
        else if (y < height.dbl() && above >= ARM) {
            above = 0;
            wait = (int) (delay.dbl() * 20);
            server = Donut.leave("AutoRelog: below Y " + height.intValue());
        }
    }
}
