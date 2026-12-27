package dev.pitufos.client.gui;

import dev.pitufos.client.config.GuiSettings;
import java.util.function.Predicate;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.TextRenderer;

/** The editing of the game's own text field, drawn with the glyph metrics of the menu. */
final class MenuEdit {
    private final TextFieldWidget input;
    private int offset;

    MenuEdit(TextRenderer font, String initial, int limit, Predicate<String> allowed) {
        input = new TextFieldWidget(0, font, 0, 0, 1000, 20);
        input.setMaxLength(limit);
        input.setText(initial);
        input.setFilter(allowed::test);
        input.setFocused(true);
        input.setCursorToEnd();
    }

    String value() { return input.getText(); }

    void selectAll() {
        input.setCursorToEnd();
        input.setSelectionEnd(0);
    }

    void clear() { input.setText(""); }

    void key(char typed, int key) { input.keyPressed(typed, key); }

    private int width(TextRenderer font, int end) {
        String prefix = value().substring(0, end);
        return UiAtlas.supports(value()) ? UiAtlas.width(prefix, 1) : font.getWidth(prefix);
    }

    void point(TextRenderer font, double x, boolean selecting) {
        String value = value();
        double position = x + offset;
        int i = 0, left = 0;
        while (i < value.length()) {
            int next = value.offsetByCodePoints(i, 1);
            int right = width(font, next);
            if (position < (left + right) * 0.5) break;
            i = next;
            left = right;
        }
        if (selecting) input.setSelectionEnd(i);
        else input.setCursor(i);
    }

    void draw(Canvas c, TextRenderer font, int x, int y, int w, String hint, int color) {
        String value = value();
        boolean selecting = input.getCursor() != input.getSelectionEnd();
        int caret = width(font, input.getSelectionEnd());
        offset = Math.clamp(offset, Math.max(0, caret - w + 2), caret);
        offset = Math.min(offset, Math.max(0, width(font, value.length()) - w + 2));
        int cursor = x + caret - offset;
        MenuBatch.clip(c, x, y - 2, x + w, y + 11);
        if (selecting) {
            int anchor = x + width(font, input.getCursor()) - offset;
            UiAtlas.fill(c, Math.min(cursor, anchor), y - 2, Math.max(cursor, anchor), y + 10, 0x4FFFFFFF);
        }
        if (value.isEmpty()) UiAtlas.text(c, hint, x + 2, y, 0xFFA3A4AA, 1);
        else if (UiAtlas.supports(value)) UiAtlas.text(c, value, x - offset, y, color, 1);
        else c.text(font, value, x - offset, y, color);
        if (!selecting && (GuiSettings.reducedMotion() || System.currentTimeMillis() / 500 % 2 == 0))
            UiAtlas.fill(c, cursor, y - 1, cursor + 1, y + 10, color);
        MenuBatch.unclip(c);
    }
}
