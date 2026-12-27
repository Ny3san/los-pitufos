package dev.pitufos.client.modules.misc;

import java.util.Map;

/** Name Protect finds whole names only, whatever colour codes do to them. */
public final class NameCheck {
    private static final Map<String, String> NAMES = Map.of("Steve", "You", "Alex_1", "Player 1");

    public static void run() {
        check("<You> hi Steve2, Stevens and You.", "<Steve> hi Steve2, Stevens and Steve.");
        check("\u00A7aYou\u00A7r: Player 1", "\u00A7aSteve\u00A7r: Alex_1");
        check("Rank You", "Rank Ste\u00A74ve");
        check("[VIP]You killed Player 1!", "[VIP]Steve killed Alex_1!");
        check("You\u00A7cwon", "Steve\u00A7cwon");
        check("1,234 at 12:30", "1,234 at 12:30");
    }

    private static void check(String expected, String text) {
        String actual = NameProtect.replace(text, NAMES);
        if (!expected.equals(actual)) throw new AssertionError("expected " + expected + " but got " + actual);
    }
}
