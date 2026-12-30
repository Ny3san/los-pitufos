package dev.pitufos.client.modules.visual;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.Icons;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lists the active modules in a corner of the screen, longest line first. */
public final class ModuleList extends Module {
    private static final int MARGIN = 4, ROW = 11, HEADER = 16, LOGO = 12, GAP = 3;
    private static final int TEXT = 0xFFFFFFFF, MODE = 0xFFB0B2B6, SHADOW = 0xB0000000;
    private static final float TITLE = 1.2f;
    private final ModeSetting side = add(new ModeSetting("Side", "Left", "Left", "Right").desc("Corner of the screen. On the right it can reach the scoreboard."));
    private final BoolSetting modes = add(new BoolSetting("Show Modes", true).desc("Shows each module's mode next to its name."));
    private record Line(String name, String mode, int nameWidth, int width) {}
    /** Rebuilt by the first frame after a tick; null until then. */
    private List<Line> lines;

    public ModuleList() { super("Module List", "Shows your active modules on the screen.", Category.VISUAL, "Screen"); }

    @Override public void onDisable() { lines = null; }
    @Override public void onTick() { lines = null; }

    @Override public void onRenderHud(Canvas c) {
        UiAtlas.prepare();
        if (lines == null) lines = build();
        boolean right = side.is("Right");
        int accent = GuiSettings.accent(GuiSettings.THEME.index()), edge = c.width - MARGIN, y = MARGIN, x = right ? edge - LOGO - GAP - UiAtlas.width(PitufosClient.NAME, TITLE) : MARGIN;
        UiAtlas.sprite(c, Icons.LOGO.ordinal(), x, y - 1, LOGO, accent);
        text(c, PitufosClient.NAME, x + LOGO + GAP, y, accent, TITLE);
        y += HEADER;
        for (int i = 0; i < lines.size(); i++, y += ROW) {
            Line line = lines.get(i);
            x = right ? edge - line.width : MARGIN;
            text(c, line.name, x, y, TEXT, 1);
            if (!line.mode.isEmpty()) text(c, line.mode, x + line.nameWidth + GAP, y, MODE, 1);
        }
    }

    private static void text(Canvas c, String text, int x, int y, int color, float scale) {
        UiAtlas.text(c, text, x + 1, y + 1, SHADOW, scale);
        UiAtlas.text(c, text, x, y, color, scale);
    }

    private List<Line> build() {
        List<Line> out = new ArrayList<>();
        for (Module m : PitufosClient.modules().all()) {
            if (!m.isEnabled() || m == this) continue;
            String mode = modes.on() ? mode(m) : "";
            int name = UiAtlas.width(m.displayName, 1);
            out.add(new Line(m.displayName, mode, name, mode.isEmpty() ? name : name + GAP + UiAtlas.width(mode, 1)));
        }
        out.sort(Comparator.comparingInt(Line::width).reversed());
        return out;
    }

    private static String mode(Module m) {
        for (Setting<?> s : m.settings) if (s instanceof ModeSetting mode && mode.name.equals("Mode")) return mode.get();
        return "";
    }
}
