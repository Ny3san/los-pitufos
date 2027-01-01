package dev.pitufos.client.text;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Finds names inside chat text. */
public final class Censor {
    /** Not in the middle of a word or number. Servers may put text right after a colour code ("\u00A7a"). */
    private static final String START = "(?:(?<=\u00A7.)|(?<![\\w.,:/-]))";

    /** A whole word of at least three letters, also when colour codes split it. The letter of a colour code is no part of it. */
    public static final Pattern WORD = Pattern.compile("(?:(?<=\u00A7.)|(?<![\\w\u00A7]))\\w(?:(?:\u00A7.)*\\w){2,}");

    public static String name(String account) { return START + letters(account); }

    /** The whole name, also when a scoreboard splits it with colour codes ("Ste\u00A74ve"). */
    public static String letters(String account) {
        return account.chars().mapToObj(c -> Pattern.quote(Character.toString(c))).collect(Collectors.joining("(?:\u00A7.)*")) + "(?!\\w)";
    }

    /**
     * Replaces every match, also one split over several styled parts; it takes the style of its first part.
     * {@code style} runs on every part's style.
     */
    public static Component replace(Component text, Pattern pattern, Function<MatchResult, String> with, UnaryOperator<Style> style) {
        // not getString(): that writes a head as "[Steve head]", while it is one character in the parts below
        StringBuilder parts = new StringBuilder();
        text.visit((partStyle, part) -> {
            parts.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        String full = parts.toString();
        Matcher m = pattern.matcher(full);
        boolean[] found = {m.find()};
        int[] at = {0};
        MutableComponent out = Component.empty();
        text.visit((partStyle, part) -> {
            int i = at[0], end = i + part.length();
            at[0] = end;
            StringBuilder b = new StringBuilder();
            while (found[0] && m.start() < end) {
                // a match that began in an earlier part was already written there
                if (m.start() >= i) b.append(full, i, m.start()).append(with.apply(m));
                i = Math.min(end, m.end());
                if (m.end() > end) break;
                found[0] = m.find();
            }
            b.append(full, i, end);
            if (!b.isEmpty()) out.append(Component.literal(b.toString()).withStyle(style.apply(partStyle)));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private Censor() {}
}
