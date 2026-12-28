package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.TextSetting;
import java.util.regex.Pattern;
import net.minecraft.text.Formatting;

/** Other numbers on your own sidebar and tab list. Only the drawing changes: {@code GameGuiMixin} and {@code PlayerTabOverlayMixin} ask here. */
public final class FakeStats extends Module {
    private static FakeStats self;
    private static final Pattern DOLLARS = Pattern.compile("\\$\\s?[0-9][0-9,.]*\\s?[kmbtKMBT]?");

    private record Stat(TextSetting value, String... markers) {}

    private final Stat money = stat("Money", "money", "balance", "$");
    private final Stat[] stats = {money, stat("Shards", "shards", "★"), stat("Kills", "kills", "🗡", "⚔"),
        stat("Deaths", "deaths", "☠"), stat("Playtime", "playtime", "⌚"), stat("Team", "team")};
    private final BoolSetting scramble = add(new BoolSetting("Scramble Empty", true).desc("Stats left empty turn unreadable. Off: they show the real value."));
    /** The stat of the line being drawn whose value is in the number on the right. */
    private Stat right;

    public FakeStats() {
        super("FakeStats", "Shows other stats on your sidebar and tab list. Only you see them. For your name use Disguise.", Category.DRDONUT, "Staff");
        self = this;
    }

    private Stat stat(String name, String... markers) { return new Stat(add(new TextSetting(name, 24).desc("Shown instead of the real value")), markers); }

    /** One line of the sidebar, without the number on the right. */
    public static String line(String text) {
        if (self == null || !self.isEnabled()) return text;
        self.right = null;
        String raw = Formatting.strip(text), plain = Donut.letters(raw);
        for (Stat stat : self.stats) for (String marker : stat.markers) {
            int at = plain.indexOf(marker);
            if (at < 0) continue;
            int start = at + marker.length();
            while (start < raw.length() && (Character.isWhitespace(raw.charAt(start)) || raw.charAt(start) == ':')) start++;
            if (start < raw.length()) return self.swap(text, start, raw.length(), stat);
            self.right = stat;
            return text;
        }
        return text;
    }

    /** The number on the right of the line that {@link #line} saw last. */
    public static String score(int number) {
        String text = Integer.toString(number);
        return self == null || !self.isEnabled() || self.right == null ? text : self.swap(text, 0, text.length(), self.right);
    }

    /** Your own entry in the tab list, or the text above and below the list: only the money. */
    public static String tab(String text) {
        if (self == null || !self.isEnabled() || text == null) return text;
        var m = DOLLARS.matcher(Formatting.strip(text));
        return m.find() ? self.swap(text, m.start(), m.end(), self.money) : text;
    }

    /** {@code from} and {@code to} count the letters without the colour codes. */
    private String swap(String text, int from, int to, Stat stat) {
        String value = stat.value.get().strip();
        if (value.isEmpty() && !scramble.on()) return text;
        StringBuilder out = new StringBuilder();
        String style = "";
        int at = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            boolean inside = at >= from && at < to;
            if (ch == '§' && i + 1 < text.length()) {
                String code = text.substring(i, i + 2);
                i++;
                style = "klmno".indexOf(Character.toLowerCase(code.charAt(1))) < 0 ? code : style + code;
                if (!inside || value.isEmpty() || at == from) out.append(code);
                if (inside && value.isEmpty() && at > from) out.append("§k"); // a colour ends it
                continue;
            }
            if (at == from) out.append(value.isEmpty() ? "§k" : value); // in the colour the value starts with
            if (at == to) out.append("§r").append(style);
            if (!inside || value.isEmpty()) out.append(ch);
            at++;
        }
        return out.toString();
    }
}
