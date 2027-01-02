package dev.pitufos.client.modules.misc;

/**
 * A role as the players of the client show it to their friends. {@code look} has seven hex digits for each letter, its
 * styles and its color, after a "[" for a role in brackets; empty for a plain one. The same class in every version.
 */
public record SharedRole(String name, int color, String look) {
    static final int BOLD = 1, ITALIC = 2, UNDERLINED = 4, STRUCK = 8;

    static String letter(int styles, int rgb) { return String.format("%x%06x", styles, rgb & 0xFFFFFF); }

    boolean brackets() { return look.startsWith("["); }

    /** Styles above the color of each letter; empty when the look does not fit the name. */
    int[] letters() {
        String digits = brackets() ? look.substring(1) : look;
        if (digits.length() != name.length() * 7 || !digits.matches("[0-9a-f]*")) return new int[0];
        int[] all = new int[name.length()];
        for (int i = 0; i < all.length; i++) all[i] = Integer.parseInt(digits.substring(i * 7, i * 7 + 7), 16);
        return all;
    }
}
