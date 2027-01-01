package dev.pitufos.client.module;

import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.Setting;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.HitResult;

/** One row of the menu. */
public abstract class Module {
    protected static final Minecraft mc = Minecraft.getInstance();

    /** The names players know from Prestige, where it has the same module under another one. Profiles and commands keep {@link #name}. */
    private static final Map<String, String> PRESTIGE = Map.ofEntries(
        Map.entry("AntiMisclick", "Anti Action"),
        Map.entry("AntiTrap", "AntiTrap"),
        Map.entry("AutoClick", "Auto Clicker"),
        Map.entry("AutoCobweb", "Cobweb Placer"),
        Map.entry("AutoPotRefill", "Potion Refill"),
        Map.entry("Eagle", "Fast Bridge"),
        Map.entry("Fast Use", "Fast Place"),
        Map.entry("Hit Particles", "Hit Effect"),
        Map.entry("HitSwap", "Swap Hit"),
        Map.entry("JumpReset", "Auto Jump Reset"),
        Map.entry("KbDisplacement", "Hit Flick"),
        Map.entry("Name Protect", "Name Hider"),
        Map.entry("Nametags", "Name Tags"),
        Map.entry("PlayerESP", "ESP"),
        Map.entry("SilentAura", "Kill Aura"),
        Map.entry("Toggle Sprint", "Sprint"),
        Map.entry("WTap", "W Tap"));

    public final String name;
    public final String displayName;
    public final String description;
    public final Category category;
    /** Section title shown in the list (one of {@code ClickGuiScreen.GROUP_ORDER}). */
    public final String group;
    public final KeybindSetting bind = new KeybindSetting("Bind", -1);
    private boolean enabled;
    /** Off for now, see {@link ModuleManager#guard}. {@code enabled} stays as the player left it, so the config keeps it. */
    private boolean paused;
    /** Null when the key always toggles, or runs the module in its own way. */
    private ModeSetting bindMode;
    /** On only while the key is down. */
    private boolean held;
    public final List<Setting<?>> settings = new ArrayList<>();

    protected Module(String name, String description, Category category, String group) {
        this.name = name;
        this.displayName = PRESTIGE.getOrDefault(name, name.replaceAll("([a-z])([A-Z])", "$1 $2"));
        this.description = description;
        this.category = category;
        this.group = group;
    }

    protected <S extends Setting<?>> S add(S s) { settings.add(s); return s; }

    /** Heading for the rows Prestige does not have. Never the first row: that would turn the headings into pages. */
    protected final void addExtras() { add(new HeaderSetting("Extras")); }

    /** Lets the player choose that the module only runs while its key is held. */
    protected final void addBindMode() { addBindMode("Toggle"); }

    protected final void addBindMode(String start) {
        bindMode = add(new ModeSetting("Bind Mode", start, "Hold", "Toggle")
            .desc("Hold: on while the bind is held. Toggle: the bind switches the module on and off."));
    }

    public boolean isEnabled() { return enabled && !paused; }

    final boolean paused() { return paused; }

    final void pause(boolean on) {
        if (on == paused) return;
        paused = on;
        if (enabled) if (on) onDisable(); else onEnable();
    }

    public void setEnabled(boolean on) {
        held = false;
        if (on == enabled) return;
        enabled = on;
        if (paused) return;
        if (on) onEnable(); else onDisable();
    }

    public void toggle() { if (!paused) setEnabled(!enabled); }

    public void onEnable() {}
    public void onDisable() {}
    /** End of the client tick. */
    public void onTick() {}
    /** Once per tick after the game read the keys and before it handles the clicks, so also before the movement packet. */
    public void onPreTick() {}
    /** The player hits {@code target}, by hand or through a module. The packet is not out yet. */
    public void onAttack(Entity target) {}
    /** The player's own right click with {@code held} (or null) on the block {@code hit}. True: the block does not get it. */
    public boolean onUseBlock(ItemStack held, HitResult hit) { return false; }
    /** Command suggestions or a chunk arrived, on the game thread before the game reads them. True: the game does not get them. */
    public boolean onPacket(Packet<?> packet) { return false; }
    /** The game has just read a chunk packet. */
    public void onPacketApplied(Packet<?> packet) {}
    /** The game sends {@code packet}. Returns what goes out in its place, null for nothing. */
    public Packet<?> onSend(Packet<?> packet) { return packet; }
    /** Every frame after the world, for {@code Render3D}. */
    public void onRender3d() {}

    /** Every frame under the HUD of the game. Call {@code UiAtlas.prepare} first. */
    public void onRenderHud(Canvas c) {}

    /** Above the settings of the open module: its height (0: none), its drawing and a click in it, relative to its corner. */
    public int previewHeight() { return 0; }
    public void drawPreview(Canvas c, int x, int y, int width, int mouseX, int mouseY) {}
    public void previewClick(int x, int y, int width) {}

    /** The module's bind was pressed. Runs even while the module is disabled. */
    public void onKeybind() {
        if (bindMode == null || bindMode.is("Toggle")) {
            dev.pitufos.client.gui.ClickGuiScreen.playSound("toggle");
            toggle();
            return;
        }
        setEnabled(true);
        held = enabled; // onEnable may refuse
    }

    /** Bind Mode Hold: the key is up again. */
    final boolean released() { return held && !bind.isDown(); }

    /** False for a module that must not be on when the game starts. */
    protected boolean startsWithGame() { return true; }

    /** Name of this module's entry in the config file. */
    public String configKey() { return name; }

    public void save(JsonObject o) {
        o.addProperty("enabled", enabled && !held); // the next start has no key down
        o.add("bind", bind.save());
        JsonObject s = new JsonObject();
        for (Setting<?> st : settings) {
            var el = st.save();
            if (el != null && !el.isJsonNull()) s.add(st.name, el);
        }
        o.add("settings", s);
    }

    public void load(JsonObject o) {
        bind.load(o.get("bind"));
        if (o.has("settings") && o.get("settings").isJsonObject()) {
            JsonObject s = o.getAsJsonObject("settings");
            for (Setting<?> st : settings) {
                if (!s.has(st.name)) continue;
                try {
                    st.load(s.get(st.name));
                } catch (RuntimeException e) { // one bad value keeps its default, the others still load
                    PitufosClient.LOGGER.error("Could not load {} of {}", st.name, name, e);
                    st.reset();
                }
            }
        }
        if (o.has("enabled")) setEnabled(o.get("enabled").getAsBoolean() && (enabled || startsWithGame()));
    }

    public void resetSettings() { for (Setting<?> s : settings) s.reset(); }
}
