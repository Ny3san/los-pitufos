package dev.pitufos.client.modules.misc;

import dev.pitufos.client.modules.DrDonut.DonutText;
import dev.pitufos.client.nativelib.Native;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.scores.TeamColor;

/** Role names in the text of a server: finds, cleans and sorts them, and writes another one before a name. The server can send anything, so every length has a limit. */
final class Roles {
    record Role(String name, int color, List<Style> glyphs, boolean brackets) {
        Role(String name, int color) { this(name, color, List.of(), false); }

        Component label() {
            if (glyphs.isEmpty()) return Component.literal(name).withStyle(Style.EMPTY.withColor(color));
            Line line = new Line(Component.empty());
            line.insert(0, 0, this, Style.EMPTY, "");
            return line.write();
        }

        Role(String name) { this(name, COLORS[tier(name)]); }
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
    private static final int[] COLORS = {0xFF5555, 0xFFAA00, 0x55FF55, 0x55FFFF, 0xFF55FF, 0xFFFFFF, 0xAAAAAA, 0xAAAAAA};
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

    private static final boolean NATIVE = Native.available();
    static final List<Role> DEFAULTS = Stream.of("Owner", "Admin", "Helper", "Moderador", "VIP", "Membro").map(Role::new)
        .sorted(Comparator.comparingInt(r -> tier(r.name))).toList();

    // ---- names

    static int tier(String name) {
        String plain = DonutText.letters(name);
        // Pass short ranks by value, without pinning or copying a Java string through JNI.
        if (NATIVE && plain.length() <= 16) {
            long first = 0, second = 0;
            for (int i = 0; i < plain.length(); i++) {
                long ch = plain.charAt(i);
                if (ch > 127 || ch == 0) return tierJava(plain);
                if (i < 8) first |= ch << (i * 8);
                else second |= ch << ((i - 8) * 8);
            }
            int result = Native.roleTier(first, second);
            if (result >= 0) return result;
        }
        return tierJava(plain);
    }

    static int tierJava(String plain) {
        for (int i = 0; i < TIER.length; i++) if (TIER[i].matcher(plain).find()) return i < OTHER ? i : i + 1;
        return OTHER;
    }

    /** What makes two roles the same: letters, digits and "+". */
    static String key(String name) { return DonutText.letters(name).replaceAll("[^\\p{L}\\p{N}+]", ""); }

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
    static String save(Role role) { return ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, role.label()).getOrThrow().toString(); }

    /** The role back from there, or null. Without its font: that may be in the resource pack of another backend. */
    static Role load(String look) {
        if (look.isEmpty() || look.length() > MAX_LOOK) return null;
        try {
            Line line = new Line(ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(look)).getOrThrow());
            line.styles.replaceAll(style -> style.withFont(null));
            return line.read(line.role(0, line.text.length(), ""));
        } catch (RuntimeException e) {
            return null; // a shared config can have anything there
        }
    }

    /** What friends see of a role, null for nothing. */
    static SharedRole share(Role role) {
        String name = typed(role.name.replaceAll("\\p{Cf}", ""));
        if (name.isEmpty()) return null;
        StringBuilder look = new StringBuilder(role.brackets ? "[" : "");
        if (name.length() == role.glyphs.size()) for (Style s : role.glyphs)
            look.append(SharedRole.letter((s.isBold() ? SharedRole.BOLD : 0) | (s.isItalic() ? SharedRole.ITALIC : 0) | (s.isUnderlined() ? SharedRole.UNDERLINED : 0)
                | (s.isStrikethrough() ? SharedRole.STRUCK : 0), s.getColor() == null ? role.color : s.getColor().getValue()));
        return new SharedRole(name, role.color & 0xFFFFFF, look.toString());
    }

    /** The role of a friend, null for none. */
    static Role shared(SharedRole from) {
        String name = typed(from.name());
        if (name.isEmpty()) return null;
        List<Style> glyphs = new ArrayList<>();
        if (name.equals(from.name())) for (int letter : from.letters()) {
            int on = letter >> 24;
            Style style = Style.EMPTY.withColor(letter & 0xFFFFFF);
            if ((on & SharedRole.BOLD) != 0) style = style.withBold(true);
            if ((on & SharedRole.ITALIC) != 0) style = style.withItalic(true);
            if ((on & SharedRole.UNDERLINED) != 0) style = style.withUnderlined(true);
            if ((on & SharedRole.STRUCK) != 0) style = style.withStrikethrough(true);
            glyphs.add(style);
        }
        return new Role(name, from.color(), glyphs, from.brackets());
    }

    /** The team colour closest to a role's. */
    static TeamColor near(int rgb) {
        return TeamColor.VALUES.stream().min(Comparator.comparingInt(c -> distance(c.rgb(), rgb))).orElseThrow();
    }

    private static int distance(int a, int b) {
        int red = (a >> 16 & 255) - (b >> 16 & 255), green = (a >> 8 & 255) - (b >> 8 & 255), blue = (a & 255) - (b & 255);
        return red * red + green * green + blue * blue;
    }

    // ---- text of the server

    /** Text without colour codes, and the style of each of its characters. */
    private static final class Line {
        final StringBuilder text = new StringBuilder();
        final List<Style> styles = new ArrayList<>();

        Line(Component from) {
            from.visit((style, part) -> {
                StringDecomposer.iterateFormatted(part, style, (at, own, letter) -> {
                    text.appendCodePoint(letter);
                    while (styles.size() < text.length()) styles.add(own);
                    return true;
                });
                return Optional.empty();
            }, Style.EMPTY);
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
                    || LEVEL.matcher(DonutText.letters(name)).matches()) continue;
                if (last == null || tier(name) != OTHER || tier(text.substring(last[0], last[1])) == OTHER) last = new int[] {m.start(), to};
            }
            return last;
        }

        Role read(int[] span) {
            if (span == null) return null;
            var color = styles.get(span[0]).getColor();
            return new Role(text.substring(span[0], span[1]), color == null ? 0xFFFFFF : color.getValue(),
                styles.subList(span[0], span[1]).stream()
                    .map(s -> s.withClickEvent(null).withHoverEvent(null).withInsertion(null)).toList(), inBrackets(span) && text.charAt(span[0] - 1) == '[');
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
                && styles.get(span[0]).getColor() != null && !PRIVATE.matcher(DonutText.letters(word)).matches();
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
            for (int i = start; i < end; i++) styles.set(i, styles.get(i).withColor(role.color));
        }

        // Keep only the local name's interactions, never those of the player we sampled.
        void decorate(int start, Role role, Style local) {
            for (int i = 0; i < role.glyphs.size(); i++)
                styles.set(start + i, role.glyphs.get(i).withClickEvent(local.getClickEvent())
                    .withHoverEvent(local.getHoverEvent()).withInsertion(local.getInsertion()));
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

        MutableComponent write() {
            MutableComponent out = Component.empty();
            for (int from = 0, to; from < text.length(); from = to) {
                Style style = styles.get(from);
                to = from + 1;
                while (to < text.length() && styles.get(to).equals(style)) to++;
                out.append(Component.literal(text.substring(from, to)).withStyle(style));
            }
            return out;
        }
    }

    /** The role a server wrote before this name. Without the name in the text (a nickname) only a sure one. */
    static Role before(Component text, String name) {
        Line line = new Line(text);
        int at = name.isEmpty() ? -1 : line.text.indexOf(name);
        return line.read(at < 0 ? line.sure((String) null) : line.role(0, at, name));
    }

    /** The value of a sidebar line such as "Rank: VIP", or null. */
    static Role labelled(Component text) {
        Line line = new Line(text);
        return line.read(value(line));
    }

    private static int[] value(Line line) {
        Matcher label = LABEL.matcher(DonutText.letters(line.text.toString()));
        if (!label.find()) return null;
        Matcher value = PIECE.matcher(line.text).region(label.end(), line.text.length());
        return value.lookingAt() ? line.role(label.end(), value.end(), "") : null;
    }

    /** The role of whoever wrote a chat line. */
    static Role spoken(Component text, Predicate<String> online) {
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
        String names = Stream.concat(roles.stream().map(r -> DonutText.letters(r.name)).sorted(Comparator.comparingInt(String::length).reversed()).map(Pattern::quote),
            Stream.of(LEAD + "(?:" + String.join("|", TIERS) + ")s?")).collect(Collectors.joining("|"));
        return Pattern.compile(START + "(?:" + names + ")\\+*" + REST);
    }

    /** The text with the role before the name everywhere, in the place of the one that is there. {@code text} itself when the name is not in it. */
    static Component write(Component text, String name, Role role, Pattern tags) {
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
            String before = DonutText.letters(line.text.substring(from, at));
            Matcher old = tags.matcher(before), picture = PICTURE.matcher(before);
            if (old.find()) next = line.swap(from + old.start(), from + old.end(), role);
            else if (picture.find()) line.insert(next = from + picture.start(), from + picture.end(), role, line.styles.get(at), "");
            else line.insert(at, at, role, line.styles.get(at), " ");
        }
        return found ? line.write() : text;
    }

    /** The prefix of a team with the role in the place of the one that is there. */
    static Component prefix(Component old, String name, Role role, Pattern tags) {
        Line line = new Line(write(Component.empty().append(old).append(name), name, role, tags));
        line.put(line.text.length() - name.length(), line.text.length(), "", Style.EMPTY);
        return line.write();
    }

    /** For text that is yours without your account name in it, as a server with nicknames shows it. */
    static Component mine(Component text, String real, Role role) {
        Line line = new Line(text);
        int[] old = line.sure(real);
        int start = old == null ? 0 : old[1];
        while (start < line.text.length() && !line.word(start)) start++;
        int end = start;
        while (end < line.text.length() && line.word(end)) end++;
        line.tint(start, end, role);
        if (old != null) line.swap(old[0], old[1], role);
        else line.insert(0, 0, role, Style.EMPTY, " ");
        return line.write();
    }

    /** A sidebar line: "Rank: VIP", or your real role alone. {@code text} itself for any other line. */
    static Component line(Component text, String real, Role role) {
        Line line = new Line(text);
        int[] old = value(line);
        if (old == null && real != null && key(line.text.toString()).equals(key(real))) old = line.role(0, line.text.length(), "");
        if (old == null) return text;
        line.swap(old[0], old[1], role);
        return line.write();
    }

    /** The clicks of the name without its font, which may only have pictures. */
    private static Style plain(Style name, Role role) {
        return Style.EMPTY.withColor(role.color).withClickEvent(name.getClickEvent()).withHoverEvent(name.getHoverEvent()).withInsertion(name.getInsertion());
    }

    private Roles() {}
}
