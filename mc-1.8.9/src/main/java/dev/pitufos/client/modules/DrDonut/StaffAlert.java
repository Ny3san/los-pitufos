package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.ClickGuiScreen;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.TextSetting;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.CommandSuggestionsC2SPacket;
import net.minecraft.network.packet.s2c.play.CommandSuggestionsS2CPacket;
import net.minecraft.scoreboard.team.Team;
import net.minecraft.text.Formatting;
import net.minecraft.world.WorldSettings.GameMode;

/** Lists the staff on the server and warns when one of them comes close or hides. */
public final class StaffAlert extends Module {
    private static final String STAFF = "FluffyMaster07, archivePedro, Munkerlich, Frenk_Btw, Napooo_, auzzitech, CryptoDaveYT, W1zox_, ZEEF69, "
        + "showered, CaptainMoose35, BobIsFound, NoahvdAa, 0GSummer, LzouzMP5, Pastagamer08, u_vv, Owen1212055, Splaterd, Fallerfly, Bloodspulse";
    private static final String TAGS = "Owner, Dono, Admin, Mod+, Mod+ Trial, Helper, Ajudante";
    /** Staff ranks as servers call them, for text in plain small letters. Ranks with other names are found by their place, see {@link #above}. */
    private static final Pattern ROLE = Pattern.compile("(?<![a-z0-9])(?:(?:co|sub|vice|head|chief|lead|senior|sr|junior|jr|super|trial|t)[ ._-]?)?(?:"
        + "owner|dono|dona|dueno|founder|co-?founder|fundador|fundadora|ceo|director|diretor|diretora|gerente|manager|coordinator|coordenador|coordenadora|coord|"
        + "admin|adm|administrator|administrador|administradora|mod|moderator|moderador|moderadora|helper|ajudante|ayudante|suporte|soporte|support|"
        + "staff|supervisor|supervisora|developer|desenvolvedor|dev|game ?master|trainee|trial|estagiario|estagiaria)s?(?![a-z])");
    /** Ranks that are for sale or for guests: whoever stands below them in the tab list is not staff because of the place. */
    private static final Pattern GUEST = Pattern.compile("(?<![a-z0-9])(?:vip|mvp|midia|media|youtuber?|yt|streamer|tiktok(?:er)?|creator|influencer|partner|parceiro|booster|sponsor|member|membro|player|jogador)s?(?![a-z])");
    /** Tab list plugins fill empty rows with fake players, whose names no player can have. */
    private static final Pattern PLAYER = Pattern.compile("\\.?\\w{2,16}");
    private static final int SCAN = 10, SETTLE = 60, PROBE = 100, ROWS = 8;
    /** Ticks: a body alarms again only after it was gone for this long, "nearby" lasts this long, an answer may take this long. */
    private static final int BODY_GAP = 200, NEAR = 12000, ANSWER = 60;
    /** Scans a name may be missing before it counts as gone. */
    private static final int MISSING = 2;

    enum State {
        ONLINE("online", 0xFF8FE39A), SPECTATOR("spectator", 0xFFFFC555), VANISHED("vanished", 0xFFFF6B6B);
        final String label;
        final int color;
        State(String label, int color) { this.label = label; this.color = color; }
    }

    private static final class Staff {
        final String name;
        State state;
        /** The tag as the server writes it, null for staff known by name only. */
        String tag;
        int missing, nearUntil, lastBodyAt = -BODY_GAP;
        /** -1 without a body in view. */
        int distance = -1;
        Staff(String name) { this.name = name; }
        String title() { return tag == null ? name : "[" + tag + "] " + name; }
    }

    private final HeaderSetting hStaff = add(new HeaderSetting("Staff"));
    private final TextSetting names = add(new TextSetting("Staff Names", STAFF, 2000).desc("Names, separated by commas"));
    private final TextSetting tags = add(new TextSetting("Staff Tags", TAGS, 500).desc("Only a help: staff is found by itself. Tags of this server that it misses, separated by commas"));
    private final HeaderSetting hAlerts = add(new HeaderSetting("Alerts"));
    private final BoolSetting near = add(new BoolSetting("Near Alert", true).desc("Alarm when a staff member shows up around you."));
    private final BoolSetting sound = add(new BoolSetting("Alarm Sound", true).desc("Plays a loud sound with the alarm."));
    private final BoolSetting chat = add(new BoolSetting("Chat Messages", true).desc("Writes when staff joins, leaves, hides or goes into spectator."));
    private final TextSetting webhook = add(Donut.webhookSetting());
    private final HeaderSetting hVanish = add(new HeaderSetting("Vanish"));
    private final BoolSetting probe = add(new BoolSetting("Ask Server", false)
        .desc("Every 5 seconds asks the server which names /msg completes, which can show hidden staff. The server sees these requests."));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final BoolSetting hud = add(new BoolSetting("Staff List", true).desc("Shows the staff on the server on your screen."));
    private final NumberSetting left = add(new NumberSetting("Position X", 1, 0, 100, 1).suffix("%"));
    private final NumberSetting top = add(new NumberSetting("Position Y", 40, 0, 100, 1).suffix("%"));

    private final Map<String, Staff> staff = new HashMap<>();
    private final List<Staff> rows = new ArrayList<>();
    private final Set<String> suggested = new HashSet<>();
    private Set<String> watched = Set.of();
    /** Players seen with a staff tag, and that tag. Kept after they leave, to find them again when they hide. */
    private final Map<String, String> tagged = new HashMap<>();
    /** Those of {@link #tagged} that only their place in the tab list gives away; the place can change. */
    private final Set<String> placed = new HashSet<>();
    /** The lowest place of a known staff rank seen here, null before the first one. */
    private Row floor;
    private Pattern words;
    private String parsed;
    private ClientWorld level;
    private int tick, askedAt = -1;

    public StaffAlert() {
        super("StaffAlert", "Lists the staff on the server and warns when one is near you or hidden.", Category.DRDONUT, "Staff");
        sound.visibleWhen(near::on);
        left.visibleWhen(hud::on);
        top.visibleWhen(hud::on);
    }

    private void clear() {
        staff.clear();
        rows.clear();
        suggested.clear();
        tagged.clear();
        placed.clear();
        floor = null;
        level = null;
        tick = 0;
        askedAt = -1;
    }

    @Override public void onEnable() { clear(); }
    @Override public void onDisable() { clear(); }

    @Override public void onTick() {
        if (mc.world == null || mc.player == null || mc.getNetworkHandler() == null) return;
        if (mc.world != level) { // another shard: everyone there is new to us
            clear();
            level = mc.world;
        }
        String lists = names.get() + "\n" + tags.get();
        if (!lists.equals(parsed)) {
            parsed = lists;
            watched = Donut.names(names);
            words = words(tags.get());
            tagged.entrySet().removeIf(e -> !placed.contains(e.getKey()) && tag(words, e.getValue(), "") == null && !isRole(e.getValue()));
            staff.keySet().removeIf(name -> !isStaff(name));
        }
        tick++;
        if (!probe.on()) suggested.clear();
        else if (tick >= SETTLE && tick % PROBE == 0 && mc.screen == null) { // the answers have no number: not while the player may ask too
            askedAt = tick;
            mc.getNetworkHandler().sendPacket(new CommandSuggestionsC2SPacket("/msg "));
        }
        if (tick >= SETTLE && tick % SCAN == 0) scan();
    }

    private void scan() {
        boolean first = tick == SETTLE;
        Map<String, PlayerInfo> online = new HashMap<>();
        List<Row> tab = new ArrayList<>();
        for (PlayerInfo info : mc.getNetworkHandler().getOnlinePlayers()) {
            // version 2 is an NPC of the server
            if (info.getProfile().getId().version() == 2) continue;
            String name = info.getProfile().getName();
            online.put(name.toLowerCase(Locale.ROOT), info);
            if (FakeRole.me(info)) continue; // your role may be a fake one
            Team team = info.getTeam();
            String prefix = team == null ? "" : team.getPrefix(), shown = info.getDisplayName() == null ? null : info.getDisplayName().getFormattedString();
            if (team != null) look(name, prefix + name);
            if (shown != null) look(name, shown);
            if (!PLAYER.matcher(name).matches()) continue;
            tab.add(new Row(name.toLowerCase(Locale.ROOT), rank(shown == null ? prefix + name : shown, name), team == null ? "" : team.getName()));
        }
        place(tab);
        Map<String, PlayerEntity> bodies = new HashMap<>();
        for (PlayerEntity other : mc.world.players) {
            if (other == mc.player || other.getUuid().version() == 2) continue;
            String name = other.getGameProfile().getName();
            bodies.put(name.toLowerCase(Locale.ROOT), other);
            // some servers draw their own name tag, a text that rides on the player
            for (Entity rider = other.rider; rider != null; rider = rider.rider) if (rider.hasCustomName()) look(name, rider.getCustomName());
        }
        staff.keySet().removeIf(name -> !isStaff(name));
        Set<String> all = new HashSet<>(watched);
        all.addAll(tagged.keySet());
        for (String name : all) {
            PlayerInfo info = online.get(name);
            PlayerEntity body = bodies.get(name);
            if (info != null && info.getProfile().getId().equals(mc.player.getUuid())) continue;
            Staff one = staff.get(name);
            State now = info == null ? unlisted(false, body != null, one == null ? Integer.MAX_VALUE : tick - one.lastBodyAt, suggested.contains(name))
                : info.getGameMode() == GameMode.SPECTATOR ? State.SPECTATOR : State.ONLINE;
            if (one == null) {
                if (now == null) continue;
                staff.put(name, one = new Staff(info != null ? info.getProfile().getName() : body != null ? body.getGameProfile().getName() : name));
            }
            one.tag = tagged.get(name);
            update(one, now, first);
            seen(one, body);
        }
        staff.values().removeIf(one -> one.state == null);
        rows.clear();
        rows.addAll(staff.values());
        rows.sort(Comparator.<Staff>comparingInt(one -> one.distance >= 0 ? one.distance : isNear(one) ? 1000 : 2000 - one.state.ordinal())
            .thenComparing(one -> one.name));
        if (!first || !chat.on()) return;
        String here = rows.stream().filter(one -> one.tag != null && one.state == State.ONLINE).map(Staff::title).collect(Collectors.joining("§f, §e"));
        if (!here.isEmpty()) Donut.say("Staff online: §e" + here + "§f.");
    }

    private boolean isStaff(String name) { return watched.contains(name) || tagged.containsKey(name); }

    private void look(String name, String text) {
        if (words == null || !PLAYER.matcher(name).matches()) return;
        String tag = tag(words, text, name), rank = rank(text, name);
        if (tag == null && isRole(rank)) tag = rank;
        if (tag == null) return;
        tagged.put(name.toLowerCase(Locale.ROOT), tag);
        placed.remove(name.toLowerCase(Locale.ROOT));
    }

    /** Adds the players whose rank has a name of its own, but stands among the staff ranks. */
    private void place(List<Row> tab) {
        for (Row row : tab) if (isRole(row.rank) && (floor == null || row.compareTo(floor) > 0)) floor = row;
        Map<String, String> found = new HashMap<>();
        for (Row row : above(floor, tab)) if (!tagged.containsKey(row.name) || placed.contains(row.name)) found.put(row.name, row.rank);
        placed.removeIf(name -> tab.stream().anyMatch(row -> row.name.equals(name)) && !found.containsKey(name) && tagged.remove(name) != null);
        tagged.putAll(found);
        placed.addAll(found.keySet());
    }

    /** A player in the tab list; sorts the way the game does. The rank is the text before the name, "" without one. */
    record Row(String name, String rank, String team) implements Comparable<Row> {
        @Override public int compareTo(Row o) { return team.compareTo(o.team); }
    }

    /**
     * The players with a rank above {@code floor}, the lowest known staff rank: servers sort the tab list by rank, staff first.
     * Somebody without a rank or with one of {@link #GUEST} ends it, and so does a server that has "staff" all over the list.
     */
    static List<Row> above(Row floor, List<Row> tab) {
        if (floor == null) return List.of();
        Row guest = null;
        for (Row row : tab) if ((row.rank.isEmpty() || GUEST.matcher(row.rank.toLowerCase(Locale.ROOT)).find()) && !isRole(row.rank) && (guest == null || row.compareTo(guest) < 0)) guest = row;
        List<Row> found = new ArrayList<>();
        for (Row row : tab) if (!row.rank.isEmpty() && row.compareTo(floor) < 0 && (guest == null || row.compareTo(guest) < 0)) found.add(row);
        return found.size() <= Math.max(3, tab.size() / 10) ? found : List.of();
    }

    static boolean isRole(String rank) { return ROLE.matcher(rank.toLowerCase(Locale.ROOT)).find(); }

    /** The rank before the name, in plain letters: "MOD" for "\u00A75\u00A7l[\u1D0D\u1D0F\u1D05] Steve [CLAN]". What comes after the name is a clan. "?" for a rank that is only a picture. */
    static String rank(String text, String name) {
        text = Formatting.strip(text).strip();
        int at = text.toLowerCase(Locale.ROOT).lastIndexOf(name.toLowerCase(Locale.ROOT));
        if (at < 0) at = Math.max(0, text.indexOf(' ')); // a nickname
        String before = text.substring(0, at).strip();
        if (before.isEmpty()) return "";
        String plain = StringUtils.replaceChars(before, Donut.SMALL, Donut.PLAIN);
        plain = Normalizer.normalize(plain, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "").replaceAll("[^\\p{L}\\p{N}+]+", " ").strip();
        return plain.isEmpty() ? "?" : StringUtils.left(plain, 20);
    }

    /** Finds whole tags in any case; the longest comes first, or "Mod+" would hide "Mod+ Trial". Null without tags. */
    static Pattern words(String list) {
        String any = Arrays.stream(list.split("[,;]")).map(String::trim).filter(tag -> !tag.isEmpty())
            .sorted(Comparator.comparingInt(String::length).reversed()).map(Pattern::quote).collect(Collectors.joining("|"));
        return any.isEmpty() ? null : Pattern.compile("(?<!\\w)(?:" + any + ")(?!(?<=\\w)\\w)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    }

    /** The tag in a text such as "[Admin] Steve", or null. The name itself does not count, anyone can be called "Admin", nor what comes after it: that is a clan. */
    static String tag(Pattern words, String text, String name) {
        if (words == null) return null;
        text = Formatting.strip(text);
        int at = name.isEmpty() ? -1 : text.toLowerCase(Locale.ROOT).lastIndexOf(name.toLowerCase(Locale.ROOT));
        if (at >= 0) text = text.substring(0, at);
        Matcher found = words.matcher(StringUtils.replaceChars(text, Donut.SMALL, Donut.PLAIN));
        return found.find() ? found.group() : null;
    }

    /**
     * The state of somebody the tab list does not show; null when they left. Servers with a tab list for each world take staff of
     * the other worlds out of it too, so only a body here, or one that was here up to {@link #BODY_GAP} ticks ago, means vanish.
     */
    static State unlisted(boolean known, boolean body, int bodyGone, boolean suggested) {
        if (body) return State.VANISHED;
        if (known) return State.ONLINE;
        return !suggested ? null : bodyGone <= BODY_GAP ? State.VANISHED : State.ONLINE;
    }

    private void update(Staff one, State now, boolean first) {
        // one empty scan happens while the server resends the tab list
        if (now == null ? ++one.missing < MISSING : now == one.state) {
            if (now != null) one.missing = 0;
            return;
        }
        State before = one.state;
        one.state = now;
        one.missing = 0;
        if (first && now == State.ONLINE) return; // the list on the screen shows them
        String text = now == null ? "left" : now != State.ONLINE ? "is in " + (now == State.VANISHED ? "vanish" : "spectator")
            : before == null ? "joined" : "is back to normal";
        if (chat.on()) Donut.say("Staff §e" + one.title() + "§f " + text + ".");
        if (now == State.VANISHED) Donut.webhook(webhook, "Staff " + one.title() + " " + text + ".");
    }

    private void seen(Staff one, PlayerEntity body) {
        one.distance = body == null ? -1 : (int) body.distanceTo(mc.player);
        if (body == null) return;
        boolean back = tick - one.lastBodyAt >= BODY_GAP;
        one.lastBodyAt = tick;
        one.nearUntil = tick + NEAR;
        if (back) alarm(one, "is " + one.distance + " m from you" + (body.isInvisible() ? ", invisible" : ""));
    }

    private boolean isNear(Staff one) { return tick < one.nearUntil; }

    private void alarm(Staff one, String text) {
        if (!near.on()) return;
        Donut.say("§c§lSTAFF NEAR! §e" + one.title() + "§f " + text + ".");
        if (sound.on()) Donut.sound("mob.guardian.curse");
        Donut.webhook(webhook, "STAFF NEAR: " + one.title() + " " + text + ".");
    }

    @Override public boolean onPacket(Packet<?> packet) {
        if (!(packet instanceof CommandSuggestionsS2CPacket answer) || askedAt < 0) return false;
        boolean late = tick - askedAt > ANSWER;
        askedAt = -1;
        if (late) return false;
        suggested.clear();
        for (String name : answer.getSuggestions()) if (isStaff(name.toLowerCase(Locale.ROOT))) suggested.add(name.toLowerCase(Locale.ROOT));
        return true;
    }

    @Override public void onRenderHud(Canvas c) {
        if (!hud.on() || rows.isEmpty() || mc.screen != null || mc.player == null) return;
        UiAtlas.prepare();
        String title = "Staff  " + rows.size();
        int shown = Math.min(ROWS, rows.size()), w = UiAtlas.width(title, 1.1f);
        for (int i = 0; i < shown; i++) w = Math.max(w, UiAtlas.width(NameProtect.censor(rows.get(i).title()), 1) + 12 + UiAtlas.width(note(rows.get(i)), 1));
        w += 14;
        int h = 18 + shown * 11 + 3;
        int x = Math.round((c.width - w) * left.flt() / 100), y = Math.round((c.height - h) * top.flt() / 100);
        ClickGuiScreen.roundedSurface(c, x, y, w, h, 6, 0xB0101420, 0xB0101420);
        UiAtlas.text(c, title, x + 7, y + 5, 0xFFF2F5FF, 1.1f);
        for (int i = 0; i < shown; i++) {
            Staff one = rows.get(i);
            String note = note(one);
            int row = y + 18 + i * 11;
            UiAtlas.text(c, NameProtect.censor(one.title()), x + 7, row, 0xFFE4E8F2, 1);
            UiAtlas.text(c, note, x + w - 7 - UiAtlas.width(note, 1), row, isNear(one) || one.distance >= 0 ? 0xFFFF4040 : one.state.color, 1);
        }
    }

    private String note(Staff one) {
        return one.distance >= 0 ? one.distance + " m" : isNear(one) ? "near, " + one.state.label : one.state.label;
    }
}
