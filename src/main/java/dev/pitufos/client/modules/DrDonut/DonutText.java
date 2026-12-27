package dev.pitufos.client.modules.DrDonut;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Reads what DonutSMP writes: small caps, colour codes and prices like $1.5M. */
public final class DonutText {
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘʀꜱѕᴛᴜᴠᴡʏᴢ", PLAIN = "abcdefghijklmnoprsstuvwyz";
    private static final Pattern CODES = Pattern.compile("§.");
    private static final Pattern MONEY = Pattern.compile("\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmbt])?(?![a-z])");
    private static final Pattern WAIT = Pattern.compile("you need to wait another ([\\d.]+) seconds?");
    private static final Pattern TIME = Pattern.compile("(\\d+)\\s*([dhm])");
    private static final String[] ROMAN = {"i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x"};

    private DonutText() {}

    /** Lower case, without colours, with normal letters and single spaces. */
    public static String plain(String raw) {
        return letters(CODES.matcher(raw).replaceAll("")).replaceAll("\\s+", " ").trim();
    }

    /** Lower case with normal letters. Every character keeps its place. */
    public static String letters(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            int at = SMALL.indexOf(text.charAt(i));
            out.append(at < 0 ? Character.toLowerCase(text.charAt(i)) : PLAIN.charAt(at));
        }
        return out.toString();
    }

    static String plain(Component text) { return plain(text.getString()); }

    /** Only letters and digits, to compare names. */
    static String key(String raw) { return plain(raw).replaceAll("[^a-z0-9]", ""); }

    /** The first amount in {@code raw}; -1 without one. */
    public static double money(String raw) {
        Matcher m = MONEY.matcher(plain(raw));
        return m.find() ? value(m) : -1;
    }

    /** A price the player typed: nothing but the amount. */
    public static long typed(String raw) {
        Matcher m = MONEY.matcher(plain(raw));
        return m.matches() ? Math.round(value(m)) : -1;
    }

    private static double value(Matcher m) {
        double scale = m.group(2) == null ? 1 : switch (m.group(2)) {
            case "k" -> 1e3;
            case "m" -> 1e6;
            case "b" -> 1e9;
            default -> 1e12;
        };
        return Double.parseDouble(m.group(1).replace(",", "")) * scale;
    }

    /** How much the last shown digit of the first amount is worth: $1.5M hides up to 100k. */
    public static double step(String raw) {
        Matcher m = MONEY.matcher(plain(raw));
        if (!m.find()) return 1;
        int dot = m.group(1).indexOf('.'), decimals = dot < 0 ? 0 : m.group(1).length() - dot - 1;
        return Math.max(1, value(m) / Double.parseDouble(m.group(1).replace(",", "")) / Math.pow(10, decimals));
    }

    /** For the chat. */
    public static String shorten(double value) {
        double by = value >= 1e9 ? 1e9 : value >= 1e6 ? 1e6 : value >= 1e3 ? 1e3 : 1;
        String text = String.format(Locale.ROOT, "%.2f", value / by).replaceAll("\\.?0+$", "");
        return "$" + text + (by == 1e9 ? "b" : by == 1e6 ? "m" : by == 1e3 ? "k" : "");
    }

    static List<String> lore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) out.add(plain(line));
        return out;
    }

    /** The price of a stack in the auction house; -1 without one. */
    static double listing(ItemStack stack) { return price(stack, "price", "cost", "buy"); }

    /** What an order pays for each item; -1 without a price. */
    static double order(ItemStack stack) { return price(stack, "price", "each", "per item", "pay"); }

    private static double price(ItemStack stack, String... words) {
        double any = -1;
        for (String line : lore(stack)) {
            int at = line.indexOf('$');
            if (at < 0) continue;
            double value = money(line.substring(at));
            for (String word : words) if (line.contains(word)) return value;
            if (any < 0) any = value;
        }
        return any;
    }

    /** Milliseconds the server asks to wait before the next command; 0 when {@code line} is something else. */
    public static long wait(String line) {
        Matcher m = WAIT.matcher(line);
        return m.find() ? (long) Math.ceil(Double.parseDouble(m.group(1)) * 1000) + 100 : 0;
    }

    /** Minutes in a text like "2d 3h 10m"; -1 without any. */
    public static int minutes(String line) {
        Matcher m = TIME.matcher(line);
        int out = -1;
        while (m.find()) {
            int by = switch (m.group(2)) { case "d" -> 1440; case "h" -> 60; default -> 1; };
            out = Math.max(out, 0) + Integer.parseInt(m.group(1)) * by;
        }
        return out;
    }

    /** An enchantment level written as 3 or III; 0 when it is neither. */
    public static int level(String raw) {
        String text = plain(raw);
        for (int i = 0; i < ROMAN.length; i++) if (ROMAN[i].equals(text) || text.equals(Integer.toString(i + 1))) return i + 1;
        return 0;
    }
}
