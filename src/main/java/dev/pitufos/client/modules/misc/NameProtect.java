package dev.pitufos.client.modules.misc;

import com.mojang.authlib.GameProfile;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.TextSetting;
import dev.pitufos.client.text.Censor;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;

/**
 * Shows other names while text is being drawn. The real text stays untouched, so switching it off brings
 * everything back, chat history included.
 */
public final class NameProtect extends Module {
    private static final int MAX_WORDS = 4096;
    /** Colour codes, or a run of letters between them. */
    private static final Pattern PIECE = Pattern.compile("\u00A7.|\\w+");
    private static NameProtect instance;

    private final TextSetting alias = add(new TextSetting("Your Alias", "You", 32)).desc("Shown instead of your name");
    private final TextSetting extra = add(new TextSetting("Extra Names", 200)).desc("More names to hide as yours, with commas between them");
    private final ModeSetting others = add(new ModeSetting("Others", "Keep", "Keep", "Same Label", "Numbered")
        .desc("Names of the other players: leave them, one label for all, or a number for each."));
    private final ModeSetting label = add(new ModeSetting("Others Label", "Player", "Player", "Anonymous", "Unknown"));
    private final BoolSetting friends = add(new BoolSetting("Exclude Friends", false).desc("Your friends keep their names."));

    /** Real name to shown name. Players who left stay, so old chat lines stay hidden. */
    private final Map<String, String> names = new HashMap<>();
    /** Words chat and signs already drew as they are: a player with one of these names means drawing them again. */
    private final Set<String> drawn = new HashSet<>();
    private int players, version;
    private String state = "";

    public NameProtect() {
        super("Name Protect", "Hides your name, and if you want every other name, on your own screen.", Category.MISC, "Privacy");
        label.visibleWhen(() -> !others.is("Keep"));
        friends.visibleWhen(() -> !others.is("Keep"));
        instance = this;
    }

    /** The module it replaced: who had that one on stays hidden. */
    @Override public String configKey() { return "Streamer Mode"; }

    // ---- who is hidden

    @Override public void onEnable() { rebuild(); }

    @Override public void onDisable() {
        names.clear();
        redraw();
    }

    @Override public void onTick() { if (!state().equals(state)) rebuild(); }

    private String state() {
        return alias.get() + "|" + extra.get() + "|" + others.get() + "|" + label.get() + "|"
            + (friends.on() ? Friends.ALL.stream().map(f -> f.name).filter(Friends::has).toList() : "") + "|" + System.identityHashCode(mc.getConnection());
    }

    private void rebuild() {
        state = state();
        names.clear();
        players = 0;
        names.put(mc.getUser().getName(), alias.get());
        for (String name : extra.get().split(",")) if (!name.isBlank()) names.put(name.strip(), alias.get());
        if (mc.getConnection() != null) for (var info : mc.getConnection().getOnlinePlayers()) learn(info.getProfile());
        redraw();
    }

    /** True when the name was already on the screen. */
    private boolean learn(GameProfile player) {
        // servers list their NPCs as players with a version 2 id
        if (others.is("Keep") || player.id().version() == 2) return false;
        String name = player.name().replaceFirst("^\\W+", "");
        if (name.length() < 3 || name.chars().noneMatch(Character::isLetter) || names.containsKey(name)
            || friends.on() && Friends.has(name)) return false;
        names.put(name, others.is("Numbered") ? label.get() + " " + ++players : label.get());
        return drawn.contains(name);
    }

    /** Before the next message: chat lines are laid out when they arrive. */
    @Override public void onPacketApplied(Packet<?> packet) {
        if (!(packet instanceof ClientboundPlayerInfoUpdatePacket update)) return;
        boolean late = false;
        for (var entry : update.newEntries()) if (entry.profile() != null) late |= learn(entry.profile());
        if (late) redraw();
    }

    /** Chat and text displays lay their text out once. */
    private void redraw() {
        version++;
        drawn.clear();
        if (mc.level != null) mc.gui.hud.getChat().rescaleChat();
    }

    public static int version() { return instance == null ? 0 : instance.version; }

    // ---- hooks

    private static boolean off() { return instance == null || !instance.isEnabled(); }

    public static String censor(String text) { return off() || text == null ? text : replace(text, instance.names); }

    public static Component censor(Component text) {
        return text == null || off() || !instance.hides(text.getString(), false) ? text
            : Censor.replace(text, Censor.WORD, m -> shown(m.group(), instance.names), s -> s);
    }

    /** For text that is laid out once. Chat also shows names on hover, and in the input box after a click. */
    public static Component censorChat(Component text) {
        if (text == null || off()) return text;
        instance.hides(text.getString(), true);
        return Censor.replace(text, Censor.WORD, m -> shown(m.group(), instance.names), instance::cleanStyle);
    }

    private Style cleanStyle(Style style) {
        if (style.getHoverEvent() instanceof HoverEvent.ShowText(Component value))
            style = style.withHoverEvent(new HoverEvent.ShowText(censorChat(value)));
        if (style.getHoverEvent() instanceof HoverEvent.ShowEntity(HoverEvent.EntityTooltipInfo entity)
            && (entity.uuid.equals(mc.getUser().getProfileId()) || entity.name.isPresent() && hides(entity.name.get().getString(), false)))
            style = style.withHoverEvent(null);
        if (style.getInsertion() != null && hides(style.getInsertion(), false)) style = style.withInsertion(null);
        if (style.getClickEvent() instanceof ClickEvent.SuggestCommand(String command) && hides(command, false)) style = style.withClickEvent(null);
        return style;
    }

    private boolean hides(String text, boolean remember) {
        boolean found = false;
        for (Matcher m = Censor.WORD.matcher(text); m.find(); ) {
            String word = m.group();
            if (!shown(word, names).equals(word)) {
                found = true;
                if (!remember) return true;
            } else if (remember) {
                if (drawn.size() >= MAX_WORDS) drawn.clear(); // the lines they came from have long left the history
                drawn.add(plain(word));
            }
        }
        return found;
    }

    private static String plain(String word) { return word.indexOf('\u00A7') < 0 ? word : word.replaceAll("\u00A7.", ""); }

    static String replace(String text, Map<String, String> names) {
        return Censor.WORD.matcher(text).replaceAll(m -> Matcher.quoteReplacement(shown(m.group(), names)));
    }

    private static String shown(String word, Map<String, String> names) {
        String whole = names.get(plain(word));
        if (whole != null) return whole;
        if (word.indexOf('\u00A7') < 0) return word;
        // two words that touch, each in its own colour
        return PIECE.matcher(word).replaceAll(m -> Matcher.quoteReplacement(names.getOrDefault(m.group(), m.group())));
    }
}
