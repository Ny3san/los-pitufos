package net.fabricmc.fabric.api.client.screen.v1;

import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

public final class ScreenEvents {
    public static final Event<AfterInit> AFTER_INIT = new Event<>(all -> (client, screen, width, height) -> {
        for (AfterInit l : all) l.afterInit(client, screen, width, height);
    });
    private static final Map<Screen, Event<AfterExtract>> EXTRACT = new WeakHashMap<>();

    public static Event<AfterExtract> afterExtract(Screen screen) {
        return EXTRACT.computeIfAbsent(screen, s -> new Event<>(all -> (opened, graphics, mouseX, mouseY, delta) -> {
            for (AfterExtract l : all) l.afterExtract(opened, graphics, mouseX, mouseY, delta);
        }));
    }

    /** A screen that opens again registers its listeners again. */
    public static void reset(Screen screen) { EXTRACT.remove(screen); }

    public static void fireExtract(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Event<AfterExtract> event = EXTRACT.get(screen);
        if (event != null) event.invoker().afterExtract(screen, graphics, mouseX, mouseY, delta);
    }

    public interface AfterInit { void afterInit(Minecraft client, Screen screen, int width, int height); }
    public interface AfterExtract { void afterExtract(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta); }

    private ScreenEvents() {}
}
