package net.fabricmc.fabric.api.client.rendering.v1.level;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.renderer.extract.LevelExtractor;

public final class LevelExtractionEvents {
    public static final Event<EndExtraction> END_EXTRACTION = new Event<>(all -> level -> { for (EndExtraction l : all) l.endExtraction(level); });

    public interface EndExtraction { void endExtraction(LevelExtractor level); }

    private LevelExtractionEvents() {}
}
