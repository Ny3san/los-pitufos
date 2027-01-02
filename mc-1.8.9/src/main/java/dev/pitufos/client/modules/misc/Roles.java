package dev.pitufos.client.modules.misc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/** Role names in the text of a server: finds, cleans and sorts them, and writes another one before a name. The server can send anything, so every length has a limit. */
final class Roles {
    record Role(String name, Formatting color, List<Style> glyphs, boolean brackets) {
        Text label() {
            if (glyphs.isEmpty()) return new LiteralText(name).setStyle(new Style().setColor(color));
            Line line = new Line(new LiteralText(""));
            line.insert(0, 0, this, new Style(), "");
            return line.write();
        }

        Role(String name) { this(name, COLORS[tier(name)], List.of(), false); }
    }

    static final int MAX = 24, LENGTH = 20, MAX_LOOK = 8192;
    /** How far before a name its role is looked for. */
    private static final int REACH = 96;

    /** Highest first. Names that fit nowhere are ranks for sale most of the time: {@link #OTHER}, after VIP. */
    private static final String[] TIERS = {
        "owner|dono|dona|founder|fundador|fundadora|ceo",
        "admin|adm|administrator|administrador|administradora|manager|gerente|director|diretor|diretora",
        "mod|moderator|moderador|moderadora",
        "helper|ajudante|suporte|support|staff|trainee|trial",
        "vip|mvp|premium|booster|sponsor|donator|doador",
        "membro|member|player|jogador|jogadora",
        "default|padrao|padr\u00E3o|guest|visitante"};
    private static final int OTHER = 5;
    private static final Formatting[] COLORS = {Formatting.RED, Formatting.GOLD, Formatting.GREEN, Formatting.AQUA, Formatting.LIGHT_PURPLE, Formatting.WHITE, Formatting.GRAY, Formatting.GRAY};
    private static final String START = "(?<![\\p{L}\\p{N}])", LEAD = "(?:(?:co|sub|vice|head|chief|senior|sr|junior|jr|trial|super)[ ._-]?)?";
    private static final Pattern[] TIER = Stream.of(TIERS).map(t -> Pattern.compile(START + LEAD + "(?:" + t + ")s?(?!\\p{L})")).toArray(Pattern[]::new);

    /** Words between brackets, bars and other signs. */
    private static final Pattern PIECE = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} ._'+-]*");
    private static final Pattern LEVEL = Pattern.compile("(?:lv|lvl|level|nivel|n\u00EDvel)\\b.*");
    /** "Rank: " in a line of the sidebar. */
    private static final Pattern LABEL = Pattern.compile("^[^\\p{L}\\p{N}]*(?:rank|cargo|role|grupo|group|tag)\\s*[:\u00BB\u203A>|=-][^\\p{L}\\p{N}]{0,6}");
    /** Coloured words before a name that are a private message, not a role. */
    private static final Pattern PRIVATE = Pattern.compile("(?:from|to|de|para|you|me|voc\u00EA|voce|eu|msg|pm|dm|tell|whisper|reply)");
    private static final Pattern WORD = Pattern.compile("\\w{3,16}");
    /** What may stand between a role and the name: signs, and other tags in brackets. */
    private static final String GAP = "[^\\p{L}\\p{N}.,!?;:]{0,6}", REST = "(?=" + GAP + "(?:[\\[(][^\\])]{1,20}[\\])]" + GAP + ")*$)";
    /** Ranks that are a picture in the font of the server. */
    private static final Pattern PICTURE = Pattern.compile("[\uE000-\uF8FF]+(?=[^\\p{L}\\p{N}]{0,6}$)");
    /** After the name of whoever writes in the chat: another tag, then the sign before the message. */
    private static final Pattern SPEAKS = Pattern.compile("^\\s{0,2}(?:[\\[(][^\\])]{1,20}[\\])]\\s?)?[\\])]?\\s?[:\u00BB\u203A>\u2192\u279C|]");

    static final List<Role> DEFAULTS = Stream.of("Owner", "Admin", "Helper", "Moderador", "VIP", "Membro").map(Role::new)
        .sorted(Comparator.comparingInt(r -> tier(r.name))).toList();

    // ---- names

    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘʀꜱѕᴛᴜᴠᴡʏᴢ", PLAIN = "abcdefghijklmnoprsstuvwyz";

    /** Lower case with normal letters. Every character keeps its place. */
    private static String letters(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            int at = SMALL.indexOf(text.charAt(i));
            out.append(at < 0 ? Character.toLowerCase(text.charAt(i)) : PLAIN.charAt(at));
        }
        return out.toString();
    }

    static int tier(String name) {
        String plain = letters(name);
        for (int i = 0; i < TIER.length; i++) if (TIER[i].matcher(plain).find()) return i < OTHER ? i : i + 1;
        return OTHER;
    }

    /** What makes two roles the same: letters, digits and "+". */
    static String key(String name) { return letters(name).replaceAll("[^\\p{L}\\p{N}+]", ""); }

    /** Text from the settings, which the player or a shared config wrote. */
    static String typed(String text) {
        text = text.replaceAll("\u00A7.?|\\p{Cntrl}", "").strip();
        return text.length() > LENGTH ? text.substring(0, LENGTH).strip() : text;
    }

    /** Each role once, the highest first; the usual ones when the server shows none. */
    static List<Role> order(Collection<Role> found) {
        Map<String, Role> unique = new LinkedHashMap<>();
        for (Role role : found) unique.putIfAbsent(key(role.name), role);
        if (unique.isEmpty()) return DEFAULTS;
        return unique.values().stream().sorted(Comparator.<Role>comparingInt(r -> tier(r.name)).thenComparing(r -> key(r.name))).limit(MAX).toList();
    }

    /** The look of a role, for the settings. */
    static String save(Role role) { return Text.Serializer.toJson(role.label()); }

    /** The role back from there, or null. */
    static Role load(String look) {
        if (look.isEmpty() || look.length() > MAX_LOOK) return null;
        try {
            Line line = new Line(Text.Serializer.fromJson(look));
            return line.read(line.role(0, line.text.length(), ""));
        } catch (RuntimeException e) {
            return null; // a shared config can have anything there
        }
    }

    private static int rgb(Formatting color) { return Minecraft.getInstance().textRenderer.getColor(color.toString().charAt(1)); }

    /** What friends see of a role, null for nothing. */
    static SharedRole share(Role role) {
        String name = typed(role.name.replaceAll("\\p{Cf}", ""));
        if (name.isEmpty()) return null;
        StringBuilder look = new StringBuilder(role.brackets ? "[" : "");
        if (name.length() == role.glyphs.size()) for (Style s : role.glyphs)
            look.append(SharedRole.letter((s.isBold() ? SharedRole.BOLD : 0) | (s.isItalic() ? SharedRole.ITALIC : 0) | (s.isUnderlined() ? SharedRole.UNDERLINED : 0)
                | (s.isStrikethrough() ? SharedRole.STRUCK : 0), rgb(s.getColor() == null ? role.color : s.getColor())));
        return new SharedRole(name, rgb(role.color) & 0xFFFFFF, look.toString());
    }

    /** The role of a friend, null for none. */
    static Role shared(SharedRole from) {
        String name = typed(from.name());
        if (name.isEmpty()) return null;
        List<Style> glyphs = new ArrayList<>();
        if (name.equals(from.name())) for (int letter : from.letters()) {
            int on = letter >> 24;
            glyphs.add(new Style().setColor(near(letter & 0xFFFFFF)).setBold((on & SharedRole.BOLD) != 0).setItalic((on & SharedRole.ITALIC) != 0)
                .setUnderlined((on & SharedRole.UNDERLINED) != 0).setStrikethrough((on & SharedRole.STRUCK) != 0));
        }
        return new Role(name, near(from.color()), glyphs, from.brackets());
    }

    /** The colour code closest to a colour. */
    private static Formatting near(int rgb) {
        Formatting best = Formatting.WHITE;
        int least = Integer.MAX_VALUE;
        for (Formatting f : Formatting.values()) if (f.isColor()) {
            int c = rgb(f), r = (c >> 16 & 255) - (rgb >> 16 & 255), g = (c >> 8 & 255) - (rgb >> 8 & 255), b = (c & 255) - (rgb & 255);
            if (r * r + g * g + b * b < least) {
                least = r * r + g * g + b * b;
                best = f;
            }
        }
        return best;
    }

    /** The colour behind a code, or the style; null for a letter that is none. */
    private static Formatting code(char letter) {
        for (Formatting f : Formatting.values()) if (f.toString().charAt(1) == Character.toLowerCase(letter)) return f;
        return null;
    }

    /** A colour ends the bold and the other styles before it, as when the game draws the text. */
    private static Style styled(Style before, Formatting f, Style start) {
        Style next = (f == Formatting.RESET ? start : before).deepCopy();
        switch (f) {
            case RESET -> {}
            case BOLD -> next.setBold(true);
            case ITALIC -> next.setItalic(true);
            case UNDERLINE -> next.setUnderlined(true);
            case STRIKETHROUGH -> next.setStrikethrough(true);
            case OBFUSCATED -> next.setObfuscated(true);
            default -> next.setColor(f).setBold(null).setItalic(null).setUnderlined(null).setStrikethrough(null).setObfuscated(null);
        }
        return next;
    }

    // ---- text of the server

    /** Text without colour codes, and the style of each of its characters. */
    private static final class Line {
        final StringBuilder text = new StringBuilder();
        final List<Style> styles = new ArrayList<>();

        Line(Text from) {
            for (Text part : from) {
                Style start = part.getStyle().deepCopy(), style = start;
                String raw = part.getContent();
                for (int i = 0; i < raw.length(); i++) {
                    if (raw.charAt(i) != '\u00A7') {
                        text.append(raw.charAt(i));
                        styles.add(style);
                    } else if (++i < raw.length()) {
                        Formatting f = code(raw.charAt(i));
                        if (f != null) style = styled(style, f, start);
                    }
                }
            }
        }

        /** The last role before {@code end}, a known one first: from and to, or null. */
        int[] role(int from, int end, String self) {
            from = Math.max(from, end - REACH);
            int[] last = null;
            for (Matcher m = PIECE.matcher(text).region(from, end); m.find(); ) {
                int to = m.end();
                while (!Character.isLetterOrDigit(text.charAt(to - 1)) && text.charAt(to - 1) != '+') to--;
                String name = text.substring(m.start(), to);
                if (name.length() > LENGTH || name.equalsIgnoreCase(self) || name.codePoints().filter(Character::isLetter).count() < 2
                    || LEVEL.matcher(letters(name)).matches()) continue;
                if (last == null || tier(name) != OTHER || tier(text.substring(last[0], last[1])) == OTHER) last = new int[] {m.start(), to};
            }
            return last;
        }

        Role read(int[] span) {
            if (span == null) return null;
            Formatting color = styles.get(span[0]).getColor();
            return new Role(text.substring(span[0], span[1]), color == null ? Formatting.WHITE : color,
                styles.subList(span[0], span[1]).stream()
                    .map(s -> s.deepCopy().setClickEvent(null).setHoverEvent(null).setInsertion(null)).toList(), inBrackets(span) && text.charAt(span[0] - 1) == '[');
        }

        boolean inBrackets(int[] span) {
            return span[0] > 0 && span[1] < text.length() && "[({<".indexOf(text.charAt(span[0] - 1)) >= 0 && "])}>".indexOf(text.charAt(span[1])) >= 0;
        }

        /** Any word can stand before a name ("From Steve:"), so a role is a known one or one in brackets. */
        boolean sure(int[] span) { return span != null && (inBrackets(span) || tier(text.substring(span[0], span[1])) != OTHER); }

        /** A role nobody knows, without brackets: the first thing in the line, one word, in a colour of its own. */
        boolean opens(int[] span) {
            String word = span == null ? "" : text.substring(span[0], span[1]);
            return !word.isEmpty() && word.indexOf(' ') < 0 && text.substring(0, span[0]).codePoints().noneMatch(Character::isLetterOrDigit)
                && styles.get(span[0]).getColor() != null && !PRIVATE.matcher(letters(word)).matches();
        }

        /** The last sure one, or the one the server gives you, in text without your name. */
        int[] sure(String real) {
            for (int end = text.length(); end > 0; ) {
                int[] span = role(0, end, "");
                if (span == null || sure(span) || real != null && key(text.substring(span[0], span[1])).equals(key(real))) return span;
                end = span[0];
            }
            return null;
        }

        void put(int from, int to, String with, Style style) {
            text.replace(from, to, with);
            styles.subList(from, to).clear();
            styles.addAll(from, Collections.nCopies(with.length(), style));
        }

        int swap(int from, int to, Role role) {
            Style local = styles.get(from);
            if (from > 0 && to < text.length() && text.charAt(from - 1) == '[' && text.charAt(to) == ']') {
                from--;
                to++;
            }
            insert(from, to, role, local, "");
            return from;
        }

        void tint(int start, int end, Role role) {
            for (int i = start; i < end; i++) styles.set(i, styles.get(i).deepCopy().setColor(role.color));
        }

        // Keep only the local name's interactions, never those of the player we sampled.
        void decorate(int start, Role role, Style local) {
            for (int i = 0; i < role.glyphs.size(); i++)
                styles.set(start + i, role.glyphs.get(i).deepCopy().setClickEvent(local.getClickEvent())
                    .setHoverEvent(local.getHoverEvent()).setInsertion(local.getInsertion()));
        }

        void insert(int from, int to, Role role, Style local, String space) {
            String prefix = role.brackets ? "[" + role.name + "]" : role.name;
            put(from, to, prefix + space, plain(local, role));
            decorate(from + (role.brackets ? 1 : 0), role, local);
        }

        /** Not a part of a longer name. A colour of its own also sets it apart: "VIP\u00A7aSteve". */
        boolean whole(int at, int length) {
            int end = at + length;
            return (at == 0 || !word(at - 1) || !styles.get(at - 1).equals(styles.get(at))) && (end == text.length() || !word(end));
        }

        private boolean word(int at) { return Character.isLetterOrDigit(text.charAt(at)) || text.charAt(at) == '_'; }

        Text write() {
            Text out = new LiteralText("");
            for (int from = 0, to; from < text.length(); from = to) {
                Style style = styles.get(from);
                to = from + 1;
                while (to < text.length() && styles.get(to).equals(style)) to++;
                out.append(new LiteralText(text.substring(from, to)).setStyle(style));
            }
            return out;
        }
    }

    /** The role a server wrote before this name. Without the name in the text (a nickname) only a sure one. */
    static Role before(Text text, String name) {
        Line line = new Line(text);
        int at = name.isEmpty() ? -1 : line.text.indexOf(name);
        return line.read(at < 0 ? line.sure((String) null) : line.role(0, at, name));
    }

    /** The value of a sidebar line such as "Rank: VIP", or null. */
    static Role labelled(Text text) {
        Line line = new Line(text);
        return line.read(value(line));
    }

    private static int[] value(Line line) {
        Matcher label = LABEL.matcher(letters(line.text.toString()));
        if (!label.find()) return null;
        Matcher value = PIECE.matcher(line.text).region(label.end(), line.text.length());
        return value.lookingAt() ? line.role(label.end(), value.end(), "") : null;
    }

    /** The role of whoever wrote a chat line. */
    static Role spoken(Text text, Predicate<String> online) {
        Line line = new Line(text);
        for (Matcher m = WORD.matcher(line.text).region(0, Math.min(REACH, line.text.length())); m.find(); ) {
            if (!online.test(m.group())) continue;
            int[] span = SPEAKS.matcher(line.text.substring(m.end())).find() ? line.role(0, m.start(), m.group()) : null;
            return line.sure(span) || line.opens(span) ? line.read(span) : null;
        }
        return null;
    }

    // ---- writing

    /** Finds one of these roles, or a usual one, at the end of the text before a name. */
    static Pattern tags(Collection<Role> roles) {
        String names = Stream.concat(roles.stream().map(r -> letters(r.name)).sorted(Comparator.comparingInt(String::length).reversed()).map(Pattern::quote),
            Stream.of(LEAD + "(?:" + String.join("|", TIERS) + ")s?")).collect(Collectors.joining("|"));
        return Pattern.compile(START + "(?:" + names + ")\\+*" + REST);
    }

    /** The text with the role before the name everywhere, in the place of the one that is there. {@code text} itself when the name is not in it. */
    static Text write(Text text, String name, Role role, Pattern tags) {
        String raw = text.getString();
        if (raw.indexOf('\u00a7') < 0 && !raw.contains(name)) return text;
        Line line = new Line(text);
        boolean found = false;
        for (int at = line.text.lastIndexOf(name), next; at >= 0; at = next == 0 ? -1 : line.text.lastIndexOf(name, next - 1)) {
            next = at;
            if (!line.whole(at, name.length())) continue;
            found = true;
            line.tint(at, at + name.length(), role);
            int from = Math.max(0, at - REACH);
            String before = letters(line.text.substring(from, at));
            Matcher old = tags.matcher(before), picture = PICTURE.matcher(before);
            if (old.find()) next = line.swap(from + old.start(), from + old.end(), role);
            else if (picture.find()) line.insert(next = from + picture.start(), from + picture.end(), role, line.styles.get(at), "");
            else line.insert(at, at, role, line.styles.get(at), " ");
        }
        return found ? line.write() : text;
    }

    /** For text that is yours without your account name in it, as a server with nicknames shows it. */
    static Text mine(Text text, String real, Role role) {
        Line line = new Line(text);
        int[] old = line.sure(real);
        int start = old == null ? 0 : old[1];
        while (start < line.text.length() && !line.word(start)) start++;
        int end = start;
        while (end < line.text.length() && line.word(end)) end++;
        line.tint(start, end, role);
        if (old != null) line.swap(old[0], old[1], role);
        else line.insert(0, 0, role, new Style(), " ");
        return line.write();
    }

    /** A sidebar line: "Rank: VIP", or your real role alone. {@code text} itself for any other line. */
    static Text line(Text text, String real, Role role) {
        Line line = new Line(text);
        int[] old = value(line);
        if (old == null && real != null && key(line.text.toString()).equals(key(real))) old = line.role(0, line.text.length(), "");
        if (old == null) return text;
        line.swap(old[0], old[1], role);
        return line.write();
    }

    /** The clicks of the name in the colour of the role. */
    private static Style plain(Style name, Role role) {
        return new Style().setColor(role.color).setClickEvent(name.getClickEvent()).setHoverEvent(name.getHoverEvent()).setInsertion(name.getInsertion());
    }

    private Roles() {}
}
