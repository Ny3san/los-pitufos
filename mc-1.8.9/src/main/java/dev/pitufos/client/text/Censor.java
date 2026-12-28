package dev.pitufos.client.text;

import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/** Finds names inside chat text. */
public final class Censor {
    /** A whole word of at least three letters, also when colour codes split it. The letter of a colour code is no part of it. */
    public static final Pattern WORD = Pattern.compile("(?:(?<=\u00A7.)|(?<![\\w\u00A7]))\\w(?:(?:\u00A7.)*\\w){2,}");

    /**
     * Replaces every match, also one split over several styled parts; it takes the style of its first part.
     * {@code style} runs on a copy of every part's style.
     */
    public static Text replace(Text text, Pattern pattern, Function<MatchResult, String> with, UnaryOperator<Style> style) {
        String full = text.getString();
        Matcher m = pattern.matcher(full);
        boolean found = m.find();
        Text out = new LiteralText("");
        int at = 0;
        for (Text part : text) {
            int i = at, end = at += part.getContent().length();
            StringBuilder b = new StringBuilder();
            while (found && m.start() < end) {
                // a match that began in an earlier part was already written there
                if (m.start() >= i) b.append(full, i, m.start()).append(with.apply(m));
                i = Math.min(end, m.end());
                if (m.end() > end) break;
                found = m.find();
            }
            b.append(full, i, end);
            if (!b.isEmpty()) out.append(new LiteralText(b.toString()).setStyle(style.apply(part.getStyle().deepCopy())));
        }
        return out;
    }

    private Censor() {}
}
