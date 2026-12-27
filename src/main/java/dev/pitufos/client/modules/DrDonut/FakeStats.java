package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.TextSetting;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Other numbers on your own sidebar and tab list. Only the drawing changes: {@code HudMixin} and {@code PlayerTabOverlayMixin} ask here. */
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

    private Stat stat(String name, String... markers) {
        return new Stat(add(new TextSetting(name, 24).desc("Shown instead of the real value")), markers);
    }

    /** One line of the sidebar, without the number on the right. */
    public static MutableComponent line(MutableComponent text) {
        if (self == null || !self.isEnabled()) return text;
        self.right = null;
        String raw = text.getString(), plain = DonutText.letters(raw);
        for (Stat stat : self.stats) for (String marker : stat.markers) {
            int at = plain.indexOf(marker);
            if (at < 0) continue;
            int start = at + marker.length();
            while (start < raw.length() && (Character.isWhitespace(raw.charAt(start)) || raw.charAt(start) == ':')) start++;
            if (start == raw.length()) {
                self.right = stat;
                return text;
            }
            return self.swap(text, start, raw.length(), stat);
        }
        return text;
    }

    /** The number on the right of the line that {@link #line} saw last. */
    public static MutableComponent score(MutableComponent text) {
        return self == null || !self.isEnabled() || self.right == null ? text : self.swap(text, 0, text.getString().length(), self.right);
    }

    /** Your own entry in the tab list, or the text above and below the list: only the money. */
    public static Component tab(Component text) {
        if (self == null || !self.isEnabled() || text == null) return text;
        var m = DOLLARS.matcher(text.getString());
        return m.find() ? self.swap(text, m.start(), m.end(), self.money) : text;
    }

    private MutableComponent swap(Component text, int from, int to, Stat stat) {
        String value = stat.value.get().strip();
        MutableComponent out = Component.empty();
        int[] at = {0};
        text.visit((Style style, String run) -> {
            int start = at[0], end = start + run.length();
            at[0] = end;
            int a = Math.clamp(from - start, 0, run.length()), b = Math.clamp(to - start, 0, run.length());
            out.append(Component.literal(run.substring(0, a)).setStyle(style));
            if (a < b) {
                if (!value.isEmpty()) {
                    if (from >= start) out.append(Component.literal(value).setStyle(style)); // in the colour the value starts with
                } else out.append(Component.literal(run.substring(a, b)).setStyle(scramble.on() ? style.applyFormat(ChatFormatting.OBFUSCATED) : style));
            }
            out.append(Component.literal(run.substring(b)).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    public static boolean isMe(java.util.UUID id) { return mc.player != null && mc.player.getUUID().equals(id); }
}
