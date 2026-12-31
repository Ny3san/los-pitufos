package net.fabricmc.fabric.api.client.rendering.v1.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The crosshair is the only anchor the mod uses. */
public final class HudElementRegistry {
    private static final List<HudElement> BEFORE = new ArrayList<>(), AFTER = new ArrayList<>();

    /** Fabric puts the newest element next to its anchor. */
    public static void attachElementBefore(Identifier anchor, Identifier id, HudElement element) { check(anchor); BEFORE.add(element); }
    public static void attachElementAfter(Identifier anchor, Identifier id, HudElement element) { check(anchor); AFTER.addFirst(element); }

    public static void before(GuiGraphicsExtractor graphics, DeltaTracker delta) { for (HudElement e : BEFORE) e.extractRenderState(graphics, delta); }
    public static void after(GuiGraphicsExtractor graphics, DeltaTracker delta) { for (HudElement e : AFTER) e.extractRenderState(graphics, delta); }

    private static void check(Identifier anchor) {
        if (!anchor.equals(VanillaHudElements.CROSSHAIR)) throw new IllegalArgumentException("No hook for HUD element " + anchor);
    }

    private HudElementRegistry() {}
}
