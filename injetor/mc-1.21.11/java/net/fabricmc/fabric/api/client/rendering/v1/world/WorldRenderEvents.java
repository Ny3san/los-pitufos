package net.fabricmc.fabric.api.client.rendering.v1.world;

import net.fabricmc.fabric.api.event.Event;

public final class WorldRenderEvents {
    public static final Event<Listener> BEFORE_ENTITIES = event(), BEFORE_TRANSLUCENT = event(), END_MAIN = event();

    public interface Listener { void render(WorldRenderContext context); }

    private static Event<Listener> event() { return new Event<>(all -> context -> { for (Listener l : all) l.render(context); }); }
    private WorldRenderEvents() {}
}
