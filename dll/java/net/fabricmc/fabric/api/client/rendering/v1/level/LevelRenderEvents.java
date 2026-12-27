package net.fabricmc.fabric.api.client.rendering.v1.level;

import net.fabricmc.fabric.api.event.Event;

public final class LevelRenderEvents {
    public static final Event<CollectSubmits> COLLECT_SUBMITS = new Event<>(all -> context -> { for (CollectSubmits l : all) l.collectSubmits(context); });

    public interface CollectSubmits { void collectSubmits(LevelRenderContext context); }

    private LevelRenderEvents() {}
}
