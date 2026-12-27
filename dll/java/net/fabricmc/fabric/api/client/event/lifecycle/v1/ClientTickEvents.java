package net.fabricmc.fabric.api.client.event.lifecycle.v1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;

public final class ClientTickEvents {
    public static final Event<StartTick> START_CLIENT_TICK = new Event<>(all -> client -> { for (StartTick l : all) l.onStartTick(client); });
    public static final Event<EndTick> END_CLIENT_TICK = new Event<>(all -> client -> { for (EndTick l : all) l.onEndTick(client); });

    public interface StartTick { void onStartTick(Minecraft client); }
    public interface EndTick { void onEndTick(Minecraft client); }

    private ClientTickEvents() {}
}
