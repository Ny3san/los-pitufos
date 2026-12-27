package dev.pitufos.client.modules.visual;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.misc.AntiBot;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.Setting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** Who the player renders show, and the colours that say who it is. Each of them adds the same rows. */
final class PlayerFilter {
    private static final Minecraft mc = Minecraft.getInstance();

    private final BoolSetting friends = new BoolSetting("Friends", true).desc("Players in your Friends list, in their own color.");
    private final ColorSetting friendColor = new ColorSetting("Friend Color", "#64D2FF");
    private final BoolSetting team = new BoolSetting("Teammates", true);
    private final ColorSetting teamColor = new ColorSetting("Team Color", "#67F893");
    private final BoolSetting invisible = new BoolSetting("Invisible Players", true);

    final List<Setting<?>> rows = List.of(friends, friendColor, team, teamColor, invisible);

    PlayerFilter() {
        friendColor.visibleWhen(friends::on);
        teamColor.visibleWhen(team::on);
    }

    boolean shows(Player p) {
        if (p == mc.player || !p.isAlive() || p.isSpectator() || p.isInvisible() && !invisible.on()) return false;
        if (Friends.has(p)) return friends.on();
        return !AntiBot.isBot(p) && (team.on() || !mc.player.isAlliedTo(p));
    }

    static final String[] SAMPLES = {"Enemy", "Friend", "Teammate"};

    /** The colour of one of the {@link #SAMPLES} in a preview, 0 when this filter hides it. */
    int sample(int i, int other) { return i == 0 ? other : i == 1 ? friends.on() ? friendColor.argb() : 0 : team.on() ? teamColor.argb() : 0; }

    int color(Player p, int other) {
        return Friends.has(p) ? friendColor.argb() : mc.player.isAlliedTo(p) ? teamColor.argb() : other;
    }
}
