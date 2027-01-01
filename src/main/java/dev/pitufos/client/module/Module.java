package dev.pitufos.client.module;

import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.Setting;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.protocol.Packet;

public abstract class Module {
    protected static final Minecraft mc = Minecraft.getInstance();

    /** The names players know from Prestige, where it has the same module under another one. Profiles and commands keep {@link #name}. */
    private static final Map<String, String> PRESTIGE = Map.ofEntries(
        Map.entry("AntiMisclick", "Anti Action"),
        Map.entry("AntiTrap", "AntiTrap"),
        Map.entry("AutoCobweb", "Cobweb Placer"),
        Map.entry("AutoPotRefill", "Potion Refill"),
        Map.entry("DTap", "Spear Mace Double Tap"),
        Map.entry("DoubleHand", "Predict Double Hand"),
        Map.entry("Fast Use", "Fast Place"),
        Map.entry("Hit Particles", "Hit Effect"),
        Map.entry("HitSwap", "Swap Hit"),
        Map.entry("InstaCart", "Auto Cart"),
        Map.entry("JumpReset", "Auto Jump Reset"),
        Map.entry("KbDisplacement", "Hit Flick"),
        Map.entry("LungeSwap", "Instant Lunge"),
        Map.entry("Name Protect", "Name Hider"),
        Map.entry("Nametags", "Name Tags"),
        Map.entry("Over Totem", "Auto Totem"),
        Map.entry("PearlCatch", "Auto Pearl Catch"),
        Map.entry("PlayerESP", "ESP"),
        Map.entry("SafeCart", "Auto Safe Cart"),
        Map.entry("SilentAura", "Kill Aura"),
        Map.entry("Toggle Sprint", "Sprint"),
        Map.entry("WTap", "W Tap"));

    public final String name;
    public final String displayName;
    public final String description;
    public final Category category;
    /** Section title shown in the list (a key of {@code ClickGuiScreen.GROUPS}). */
    public final String group;
    public final KeybindSetting bind;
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
        this.bind = new KeybindSetting("Bind", -1, this, this::onKeybind);
    }

    protected <S extends Setting<?>> S add(S s) { settings.add(s); return s; }

    /** Heading for the rows Prestige does not have. Never the first row: that would turn the headings into pages. */
    protected final void addExtras() { add(new HeaderSetting("Extras")); }

    /** Lets the player choose that the module only runs while its key is held. */
    protected final void addBindMode() { addBindMode("Toggle"); }

    protected final void addBindMode(String mode) {
        bindMode = add(new ModeSetting("Bind Mode", mode, "Hold", "Toggle")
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

    public boolean bindDown() { return bind.isDown(); }

    public void onEnable() {}
    public void onDisable() {}
    public void onTick() {}
    /** Start of the client tick, before vanilla reads clicks and picks the crosshair target. */
    public void onPreTick() {}
    /** The module's bind was pressed. Runs even while the module is disabled. */
    public void onKeybind() {
        if (bindMode == null || bindMode.is("Toggle")) {
            dev.pitufos.client.gui.ClickGuiScreen.playSound(dev.pitufos.client.gui.ClickGuiScreen.TOGGLE);
            toggle();
            return;
        }
        setEnabled(true);
        held = enabled; // onEnable may refuse
    }

    /** Bind Mode Hold: the key is up again. */
    final boolean released() { return held && !bindDown(); }

    public void onRender3d(LevelRenderContext ctx) {}

    /** A packet from the server, on the game thread, before the game applies it. True drops it. */
    public boolean onPacket(Packet<?> packet) { return false; }
    /** The same packet, once the game has applied it. */
    public void onPacketApplied(Packet<?> packet) {}
    /** A packet about to leave from the game thread. Return another one to replace it, null to drop it. */
    public Packet<?> onSend(Packet<?> packet) { return packet; }

    /** Height of the picture above this module's settings; 0 = none. */
    public int previewHeight(HeaderSetting page) { return 0; }
    public void drawPreview(GuiGraphicsExtractor gui, int x, int y, int width, int mouseX, int mouseY) {}
    /** A click inside the preview, relative to its top-left corner. */
    public void previewClick(int mouseX, int mouseY, int width) {}

    /** False for modules that must never be on by themselves after a start: they walk, spend money or leave the server. */
    protected boolean startsWithGame() { return true; }

    /** Name of this module's entry in the config file. */
    public String configKey() { return name; }

    public void save(JsonObject o) {
        o.addProperty("enabled", enabled && !held && startsWithGame()); // the next start has no key down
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
        if (o.has("enabled")) setEnabled(o.get("enabled").getAsBoolean() && startsWithGame());
    }

    public void resetSettings() { for (Setting<?> s : settings) s.reset(); }
}
