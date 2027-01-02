package dev.pitufos.client.gui;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.ConfigManager;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.config.Lang;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.config.PublicConfigs;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.module.ModuleManager;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.visual.Cosmetics;
import dev.pitufos.client.modules.visual.Disguise;
import dev.pitufos.client.modules.visual.Online;
import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** In-game module browser and settings drawers. */
public class ClickGuiScreen extends Screen {
    enum Drawer { MODULE, COSMETICS, CONFIGS, KEYBINDS, APPEARANCE, FRIENDS, SETTINGS }
    enum Field { SEARCH, FRIEND, PROFILE, ABOUT, CONFIGS, KEYS, ROLES }

    static final int TEXT = 0xFFFAFAFA;
    static final int TEXT_SOFT = 0xFFE2E3E5;
    static final int TEXT_DIM = 0xFFB9BABE;
    static final int TEXT_FAINT = 0xFFA9ABAF;
    /** What the second menu paints differently. */
    int border = 0x19FFFFFF, borderSelected = 0x50FFFFFF;
    /** Set by each menu before it draws. */
    int card, cardHover, cardSelected, input, inputIdle, inputHot, list, track, switchOff, combo, comboHot, comboEdge;
    /** Accents brighter than this get a dark knob on their switches. */
    int brightAccent = 1250;
    private static final int PANEL_RADIUS = 8, ROW_RADIUS = 6;
    private static final int WINDOW_W = 740, WINDOW_H = 418;
    static final int STAFF_W = 34;
    /** What the staff wants a blocked player to read, in every language. */
    public static final String BLOCKED = "Que isso fortin";
    private static final DateTimeFormatter END = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());
    private static final int SWITCH_W = 18, SWITCH_H = 9;
    /** {@code sounds.json}. A resource pack can replace {@code pitufosclient/sounds/click.ogg}. */
    private static final SoundEvent CLICK = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "click"));
    public static final SoundEvent TOGGLE = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "toggle"));
    public static final SoundEvent CONFIG = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "config"));
    private static final Identifier AVATAR = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "textures/gui/avatar.png");

    /** The sections of the list, in order: the {@code group} of the modules and an item to spot it by. Combat goes by game mode. */
    private static final Map<String, Item> GROUPS = new LinkedHashMap<>();
    static {
        GROUPS.put("Crystal", Items.END_CRYSTAL);
        GROUPS.put("Cart", Items.TNT_MINECART);
        GROUPS.put("Spear x Mace", Items.MACE);
        GROUPS.put("UHC", Items.GOLDEN_APPLE);
        GROUPS.put("Nether Pot", Items.SPLASH_POTION);
        GROUPS.put("Sword", Items.DIAMOND_SWORD);
        GROUPS.put("Air", Items.FEATHER);
        GROUPS.put("Ground", Items.LEATHER_BOOTS);
        GROUPS.put("Players", Items.PLAYER_HEAD);
        GROUPS.put("Chat", Items.WRITABLE_BOOK);
        GROUPS.put("Privacy", Items.CARVED_PUMPKIN);
        GROUPS.put("ESP", Items.ENDER_EYE);
        GROUPS.put("World", Items.GRASS_BLOCK);
        GROUPS.put("Items", Items.DIAMOND_PICKAXE);
        GROUPS.put("Screen", Items.PAINTING);
        GROUPS.put("Appearance", Items.ARMOR_STAND);
        GROUPS.put("Bases", Items.CHEST);
        GROUPS.put("Spawners", Items.SPAWNER);
        GROUPS.put("Ores", Items.ANCIENT_DEBRIS);
        GROUPS.put("Map", Items.FILLED_MAP);
        GROUPS.put("Staff", Items.SHIELD);
        GROUPS.put("Player", Items.ELYTRA);
        GROUPS.put("Macros", Items.COMMAND_BLOCK);
    }
    static final List<String> GROUP_ORDER = List.copyOf(GROUPS.keySet());

    private static Category category = Category.COMBAT;
    static Drawer drawer = Drawer.MODULE;
    static Module selected;

    private final Map<String, ItemStack> groupIcons = new HashMap<>();
    Backdrop backdrop;
    float openAnim;
    private String keyFilter = "", roleFilter = "";
    String search = "", friendInput = "", profileInput = "", aboutInput = "", configFilter = "";
    /** The Configs page shows the form for a new one. */
    enum ConfigTab { MINE, PUBLIC, CREATE }
    private ConfigTab configTab = ConfigTab.MINE;
    /** The new config is for everyone. */
    private boolean forAll;
    /** The config whose card shows Update and Delete. */
    private String editing = "";
    private final Set<String> newTags = new HashSet<>();
    List<Module> results;
    /** The list shows the active modules of every category; the counter in the search field switches it. */
    boolean activeOnly;
    ColorSetting palette;
    private final List<NumberSetting> channels = List.of(
        new NumberSetting("Red", 0, 0, 255, 1), new NumberSetting("Green", 0, 0, 255, 1),
        new NumberSetting("Blue", 0, 0, 255, 1), new NumberSetting("Alpha", 255, 0, 255, 1),
        new NumberSetting("Rainbow speed", 1, 0.1, 5, 0.1).suffix("x"));
    HeaderSetting page;
    long resetUntil, armedUntil;
    /** What {@link #confirm} waits for a second click on. */
    private String armed = "";
    Object focus;
    private MenuEdit edit;
    private boolean invalid;
    /** The key in the settings drawer that waits for its new value. */
    KeybindSetting listening;
    ModeSetting dropdown;
    int menuX, menuY, menuW, menuCursor = -1;
    double listScroll, drawerScroll;
    double listMax, drawerMax; // scroll limits measured while drawing the last frame
    String status = "", hint = "";

    private record Hit(int x1, int y1, int x2, int y2, Runnable click, Runnable rightClick, DoubleConsumer drag,
                       Object field, int textX) {
        boolean contains(double x, double y) { return x >= x1 && x < x2 && y >= y1 && y < y2; }
    }
    final List<Hit> hits = new ArrayList<>();
    Hit activeDrag;
    private PlayerESP rotating;
    /** Value of the range end that stays put during a drag; null until the first drag event picks one. */
    private Integer dragAnchor;
    int listX, listY, listBottom;
    private boolean scrolling;
    private double scrollGrab;
    int clipY1, clipY2;
    private final Map<Object, Float> anims = new HashMap<>();
    private final Map<Object, Float> highlights = new HashMap<>();
    boolean still, pressed;
    private long lastNanos = System.nanoTime();
    float dt;
    int mouseX, mouseY;
    int dX1, dX2, dY1, dY2; // drawer scroll region
    float uiScale = 1f;
    int vw, vh; // virtual (pre-scale) screen size

    public ClickGuiScreen() {
        super(Component.literal(PitufosClient.NAME));
        GROUPS.forEach((name, item) -> groupIcons.put(name, new ItemStack(item)));
        filter("");
        if (selected == null) selected = results.getFirst();
        HeadCache.prefetch(Friends.ALL.stream().map(f -> f.name).toList());
        startEdit(Field.SEARCH);
    }

    /** The menu the player chose. */
    public static ClickGuiScreen open() { return GuiSettings.V2.on() ? new PitufosV2Screen() : new ClickGuiScreen(); }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void removed() {
        pressed = false;
        finishEdit(false);
        writeTheme();
        ConfigManager.save();
        if (backdrop != null) backdrop.close();
        backdrop = null;
        Layers.release(Layers.Layer.HEADS);
        Layers.release(Layers.Layer.GUI);
    }

    void setDrawer(Drawer d) {
        if (d != drawer && (d == Drawer.COSMETICS || drawer == Drawer.COSMETICS)) listScroll = listMax = 0; // the shelves and the list share it
        writeTheme(); // the configs page reads the files
        if (drawer == Drawer.FRIENDS && d != Drawer.FRIENDS) Layers.release(Layers.Layer.HEADS);
        drawer = d;
        drawerScroll = drawerMax = 0;
        page = null;
        palette = null;
        resetUntil = 0;
        status = "";
    }

    // ------------------------------------------------------------------ helpers

    void rr(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color) {
        roundedSurface(c, x, y, w, h, r, color, color, 0);
    }

    public static void roundedSurface(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int top, int bottom, int shadeStart) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) { UiAtlas.fill(c, x, y, x + w, y + h, top); return; }
        if (w == h && w == r * 2) {
            UiAtlas.sprite(c, Icons.DISC.ordinal(), x, y, w, top);
            return;
        }
        if (shadeStart <= r && MenuBatch.on(c)) {
            MenuBatch.round(x, y, w, h, r, top, bottom);
            return;
        }
        if (h > r * 2) {
            int start = y + Math.max(r, shadeStart);
            if (start > y + r) UiAtlas.fill(c, x, y + r, x + w, start, top);
            UiAtlas.gradient(c, x, start, x + w, y + h - r, top, bottom);
        }
        if (w > r * 2) {
            UiAtlas.fill(c, x + r, y, x + w - r, y + r, top);
            UiAtlas.fill(c, x + r, y + h - r, x + w - r, y + h, bottom);
        }
        UiAtlas.corner(c, x, y, r, false, false, top);
        UiAtlas.corner(c, x + w - r, y, r, true, false, top);
        UiAtlas.corner(c, x, y + h - r, r, false, true, bottom);
        UiAtlas.corner(c, x + w - r, y + h - r, r, true, true, bottom);
    }

    /** A part of a texture of the game. */
    static void blit(GuiGraphicsExtractor c, Identifier texture, int x, int y, int u, int v, int w, int h, int uw, int vh, int tw, int th) {
        MenuBatch.flush(c);
        c.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, uw, vh, tw, th);
    }

    void panel(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        roundedSurface(c, x, y + 2, w, h, PANEL_RADIUS, 0x12000000, 0x36000000, 0);
        roundedSurface(c, x, y, w, h, PANEL_RADIUS, 0x19FFFFFF, 0x07FFFFFF, 0);
        int bottom = Colors.alpha(GuiSettings.panelBottom(), 180);
        roundedSurface(c, x + 1, y + 1, w - 2, h - 2, PANEL_RADIUS - 1, GuiSettings.gradientTop(Colors.alpha(GuiSettings.panelTop(), 105), bottom), bottom, 0);
    }

    private void card(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int fill, int border) {
        rr(c, x, y, w, h, r, border);
        rr(c, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
    }

    void text(GuiGraphicsExtractor c, String s, int x, int y, int color) {
        textScaled(c, s, x, y, color, 1f);
    }

    void textScaled(GuiGraphicsExtractor c, String s, int x, int y, int color, float scale) {
        if (UiAtlas.supports(s)) {
            UiAtlas.text(c, s, x, y, color, scale);
            return;
        }
        // Keep the game's Unicode fonts for input outside the menu atlas.
        var m = c.pose();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(scale, scale);
        MenuBatch.flush(c);
        c.text(font, s, 0, 0, color, false);
        m.popMatrix();
    }

    int tw(String s) { return tws(s, 1f); }
    int tws(String s, float scale) {
        return UiAtlas.supports(s) ? UiAtlas.width(s, scale) : Math.round(font.width(s) * scale);
    }

    String trim(String s, int maxW) {
        if (UiAtlas.supports(s)) return UiAtlas.fit(s, maxW, 1);
        if (tw(s) <= maxW) return s;
        int end = s.length();
        while (end > 0 && tw(s.substring(0, end) + "...") > maxW) end = s.offsetByCodePoints(end, -1);
        return s.substring(0, end) + "...";
    }

    float anim(Object key, boolean on) {
        float target = on ? 1f : 0;
        float value = ease(anims.getOrDefault(key, target), target);
        anims.put(key, value);
        return value;
    }

    float ease(float from, float to) {
        if (still || Math.abs(to - from) < 0.005f) return to;
        return to + (from - to) * (float) Math.exp(-dt * 19);
    }

    float highlight(Object key, boolean hot) {
        if (!hot && !highlights.containsKey(key)) return 0;
        float value = hot && pressed ? 1 : ease(highlights.getOrDefault(key, 0f), hot ? 1 : 0);
        if (value == 0) highlights.remove(key);
        else highlights.put(key, value);
        return value;
    }

    void hit(int x, int y, int w, int h, Runnable click) { hit(x, y, w, h, click, null, null); }

    void hit(int x, int y, int w, int h, Runnable click, Runnable right, DoubleConsumer drag) {
        if (y + h <= clipY1 || y >= clipY2) return;
        hits.add(new Hit(x, Math.max(y, clipY1), x + w, Math.min(y + h, clipY2), click, right, drag, null, 0));
    }

    /** Keep module keys quiet while the editor owns keyboard input. */
    public boolean typing() { return focus != null || listening != null || dropdown != null; }

    boolean hover(int x, int y, int w, int h) {
        return dropdown == null && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && mouseY >= clipY1 && mouseY < clipY2;
    }

    int accent() { return GuiSettings.accent(GuiSettings.THEME.index()); }

    /** A grey of the menu in the colours of the theme: the darkest is the panel itself, the alpha stays. */
    static int surface(int grey) {
        return Colors.lerp(GuiSettings.panel(), GuiSettings.accent(GuiSettings.THEME.index()), (grey & 255) / 255f) & 0xFFFFFF | grey & 0xFF000000;
    }

    void toggleSwitch(GuiGraphicsExtractor c, int x, int y, Object key, boolean on) {
        float t = anim(key, on);
        int color = accent();
        int brightness = (color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255);
        if (t > 0 && t < 1) rr(c, x - 2, y - 2, SWITCH_W + 4, SWITCH_H + 4, 6, Colors.alpha(color, Math.round(100 * t * (1 - t))));
        rr(c, x, y, SWITCH_W, SWITCH_H, 4, Colors.lerp(switchOff, color, t));
        int kx = x + 1 + Math.round(t * (SWITCH_W - SWITCH_H));
        rr(c, kx, y + 1, 7, 7, 3, Colors.lerp(0xFFD0D1D3, brightness < brightAccent ? TEXT : 0xFF090A0C, t));
    }

    // ------------------------------------------------------------------ render

    @Override
    public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        still = GuiSettings.reducedMotion();
        openAnim = still ? 1 : Math.min(1f, openAnim + dt / 0.19f);
        float ease = 1f - (float) Math.pow(1f - openAnim, 3);
        UiAtlas.prepare();
        uiScale = scale();
        vw = Math.round(width / uiScale); vh = Math.round(height / uiScale);
        int px = (int) (mx / uiScale), py = (int) (my / uiScale);
        if (dropdown != null && (mouseX != px || mouseY != py) && optionAt(px, py) >= 0) menuCursor = -1;
        mouseX = px; mouseY = py;
        menuW = 0;
        hits.clear();
        clipY1 = 0; clipY2 = vh;

        if (backdrop == null) backdrop = new Backdrop();
        MenuBatch.begin(c);
        background(c);

        var m = c.pose();
        m.pushMatrix();
        m.scale(uiScale, uiScale);
        float sc = 0.984f + 0.016f * ease;
        m.translate(vw / 2f, vh / 2f);
        m.scale(sc, sc);
        m.translate(-vw / 2f, -vh / 2f);

        hint = "";
        drawMenu(c, ease);
        if (Online.sanction() != null) drawBlock(c, Online.sanction());
        // Draw last, outside the drawer scissor, without moving the other settings.
        if (menuW > 0) drawDropdown(c);
        else dropdown = null;
        m.popMatrix();
        MenuBatch.end();
        clipY1 = 0; clipY2 = vh;
        if (openAnim < 1f) hits.clear(); // ignore clicks while the open animation plays
    }

    /** Why every module is off, over both menus, and the way to answer. */
    private void drawBlock(GuiGraphicsExtractor c, Online.Sanction block) {
        String end = block.until() == 0 ? Lang.tr("for good") : Lang.tr("until") + " " + END.format(Instant.ofEpochMilli(block.until()));
        String why = (block.reason().isEmpty() ? "" : block.reason() + "  \u00B7  ") + end, answer = Lang.tr("Appeal");
        boolean appeal = !block.id().isEmpty();
        int bw = appeal ? tws(answer, 0.9f) + 20 : -8, w = Math.min(vw - 20, Math.max(tws(BLOCKED, 1.1f), tws(why, 0.85f)) + bw + 36), x = (vw - w) / 2, y = 4;
        MenuBatch.alpha = 1;
        rr(c, x, y, w, 30, 8, 0xF0A03038);
        rr(c, x + 1, y + 1, w - 2, 28, 7, surface(0xFF1B1C1E));
        textScaled(c, BLOCKED, x + 10, y + 5, 0xFFFF8086, 1.1f);
        textScaled(c, trim(why, (int) ((w - bw - 28) / 0.85f)), x + 10, y + 18, TEXT_SOFT, 0.85f);
        if (!appeal) return;
        int bx = x + w - bw - 7;
        rr(c, bx, y + 7, bw, 16, 6, hover(bx, y + 7, bw, 16) ? 0xFFC04850 : 0xFFA03038);
        textScaled(c, answer, bx + 10, y + 12, TEXT, 0.9f);
        hit(bx, y + 7, bw, 16, Online::openAppeal);
    }

    /** Opens the staff panel in the browser. Only drawn for the accounts on its list. */
    void staffButton(GuiGraphicsExtractor c, int x, int y) {
        float over = highlight("staff", hover(x, y, STAFF_W, 17));
        rr(c, x, y, STAFF_W, 17, 6, Colors.lerp(surface(0xFF38393C), accent(), 0.35f + 0.3f * over));
        textScaled(c, "Staff", x + (STAFF_W - tws("Staff", 0.86f)) / 2, y + 5, TEXT, 0.86f);
        hit(x, y, STAFF_W, 17, Online::openStaff);
    }

    /** Size of a menu pixel in gui pixels. */
    float scale() {
        float fit = Math.min((float) width / (WINDOW_W + 24), (float) height / (WINDOW_H + 24));
        return Math.min(fit, Math.max(1.45f, 2.55f / minecraft.getWindow().getGuiScale()));
    }

    /** The whole screen, in gui pixels. */
    void background(GuiGraphicsExtractor c) { Backdrop.dim(c, width, height); }

    void drawMenu(GuiGraphicsExtractor c, float ease) {
        int ww = WINDOW_W, wh = WINDOW_H;
        int wx = (vw - ww) / 2, wy = (vh - wh) / 2;
        Backdrop.glass(c, wx, wy, ww, wh);
        borderSelected = Colors.alpha(accent(), 124);
        card = Colors.alpha(GuiSettings.panel(), 156);
        cardSelected = Colors.alpha(Colors.lerp(GuiSettings.panel(), accent(), 0.28f), 215);
        cardHover = surface(0xDB303235);
        input = surface(0xFF171819); inputIdle = surface(0xAB111214); inputHot = surface(0xED252628);
        list = surface(0xFF161719); track = surface(0xFF606164); switchOff = surface(0xFF494B4E);
        combo = surface(0xBB18191B); comboHot = surface(0xFF303133); comboEdge = surface(0xFF393A3C);
        Backdrop.mesh(c, vw, vh, accent(), GuiSettings.DIM.flt() / 90 * ease);
        backdrop.render(c, vw, vh, still ? 0 : dt, ease);
        int pad = 7;
        int ix = wx + 4, iy = wy + 4, iw = ww - 8;
        int hh = 31, bodyY = iy + hh + 6, bodyH = wy + wh - 4 - bodyY;
        int sw = 164;
        drawSidebar(c, ix, bodyY, sw, bodyH);

        int cx = ix + sw + pad;
        int drawerW = 204, mainW = iw - sw - drawerW - pad * 2;
        int dx = cx + mainW + pad;
        dX1 = dx; dX2 = dx + drawerW;
        listX = cx; listY = bodyY; listBottom = bodyY + bodyH;
        if (drawer == Drawer.COSMETICS) drawCosmetics(c, cx, bodyY, mainW + pad + drawerW, bodyH);
        else {
            drawModules(c, cx, bodyY, mainW, bodyH);
            drawDrawer(c, dx, bodyY, drawerW, bodyH);
        }
        drawHeader(c, ix, iy, iw, hh);
    }

    void drawDrawer(GuiGraphicsExtractor c, int dx, int bodyY, int drawerW, int bodyH) {
        if (palette != null && drawer != Drawer.COSMETICS) drawPalette(c, dx, bodyY, drawerW, bodyH, palette);
        else switch (drawer) {
            case MODULE -> drawModuleDrawer(c, dx, bodyY, drawerW, bodyH, selected);
            case COSMETICS -> drawCosmetics(c, dx, bodyY, drawerW, bodyH);
            case CONFIGS -> drawConfigs(c, dx, bodyY, drawerW, bodyH);
            case FRIENDS -> drawFriends(c, dx, bodyY, drawerW, bodyH);
            case APPEARANCE -> drawAppearance(c, dx, bodyY, drawerW, bodyH);
            case SETTINGS -> drawClientSettings(c, dx, bodyY, drawerW, bodyH);
            case KEYBINDS -> drawKeybinds(c, dx, bodyY, drawerW, bodyH);
        }
    }

    private void drawHeader(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        int center = y + h / 2;
        roundedSurface(c, x, y, w, h, PANEL_RADIUS, 0x19FFFFFF, 0x08FFFFFF, 0);
        roundedSurface(c, x + 1, y + 1, w - 2, h - 2, PANEL_RADIUS - 1, surface(0x990A0B0C), surface(0xD9010203), 0);
        UiAtlas.sprite(c, Icons.LOGO.ordinal(), x + 9, center - 9, 18, TEXT);
        textScaled(c, PitufosClient.NAME, x + 32, center - 5, TEXT, 1.14f);

        if (hint.isEmpty()) {
            int active = PitufosClient.modules().activeCount();
            String mid = active + " ACTIVE";
            int left = x + (w - tws(mid, 0.86f) - 10) / 2;
            UiAtlas.sprite(c, Icons.DISC.ordinal(), left, center - 2, 4, active > 0 ? accent() : TEXT_DIM);
            textScaled(c, mid, left + 10, center - 3, TEXT_DIM, 0.86f);
        } else {
            String line = trim(hint, (int) ((w - 260) / 0.88f));
            textScaled(c, line, x + (w - tws(line, 0.88f)) / 2, center - 4, TEXT_SOFT, 0.88f);
        }

        if (GuiSettings.SHOW_PERF.on()) {
            Minecraft mc = Minecraft.getInstance();
            String perf = "FPS: " + mc.getFps() + "   \u00B7   VSync: " + (mc.options.enableVsync().get() ? "On" : "Off");
            textScaled(c, perf, x + w - tws(perf, 0.85f) - 12, center - 3, TEXT_DIM, 0.85f);
        }
    }

    private void drawSidebar(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        panel(c, x, y, w, h);
        int px = x + 6, pw = w - 12;
        textScaled(c, "Client categories", px + 5, y + 9, TEXT_FAINT, 0.83f);
        int cy = y + 23;
        Category open = global() || drawer == Drawer.COSMETICS ? null : category;
        for (Category cat : Category.values()) {
            sideButton(c, px, cy, pw, 25, cat.label, Icons.valueOf(cat.name()), open == cat, open == cat ? results.size() : 0, cat, () -> {
                    category = cat;
                    activeOnly = false;
                    filter("");
                    selectModule(selected.category == cat ? selected : results.getFirst());
                });
            cy += 29;
        }
        String user = NameProtect.censor(Minecraft.getInstance().getUser().getName());
        int uy = y + h - 42;

        // Settings block sits at the bottom, just above the user card.
        int sy = uy - 156;
        UiAtlas.fill(c, px + 5, sy - 3, px + pw - 5, sy - 2, 0x13FFFFFF);
        textScaled(c, "Settings", px + 5, sy + 4, TEXT_FAINT, 0.83f);
        cy = sy + 40;
        pageButton(c, px, cy - 22, pw, "Cosmetics", Icons.COSMETICS, Drawer.COSMETICS);
        pageButton(c, px, cy, pw, "Configs", Icons.CONFIGS, Drawer.CONFIGS);
        pageButton(c, px, cy + 22, pw, "Keybinds", Icons.KEYBINDS, Drawer.KEYBINDS);
        pageButton(c, px, cy + 44, pw, "Appearance", Icons.APPEARANCE, Drawer.APPEARANCE);
        pageButton(c, px, cy + 66, pw, "Friends", Icons.FRIENDS, Drawer.FRIENDS);
        pageButton(c, px, cy + 88, pw, "Settings", Icons.SETTINGS, Drawer.SETTINGS);

        card(c, px, uy, pw, 35, 8, card, border);
        if (!DiscordAvatar.draw(c, x + 14, uy + 7, 22))
            blit(c, AVATAR, x + 14, uy + 7, 0, 0, 22, 22, 34, 34, 34, 34);
        textScaled(c, trim(user, w - (Online.staff() ? 96 : 67)), x + 43, uy + 8, TEXT_SOFT, 0.98f);
        textScaled(c, PitufosClient.NAME + " user", x + 43, uy + 20, TEXT_FAINT, 0.81f);
        if (Online.staff()) staffButton(c, x + w - 13 - STAFF_W, uy + 9);
        else UiAtlas.sprite(c, Icons.DISC.ordinal(), x + w - 17, uy + 9, 3, 0xFFAAADAF);
    }

    void openDrawer(Drawer d) {
        setDrawer(drawer == d ? Drawer.MODULE : d);
        if (drawer == Drawer.CONFIGS) { Profiles.refresh(); previews.clear(); }
    }

    private void pageButton(GuiGraphicsExtractor c, int x, int y, int w, String label, Icons icon, Drawer target) {
        sideButton(c, x, y, w, 20, label, icon, drawer == target, -1, target, () -> openDrawer(target));
    }

    /** One half of a two-way switch. */
    private void segment(GuiGraphicsExtractor c, int x, int y, int w, Icons icon, String label, boolean on, Runnable click) {
        float t = Math.max(anim("seg:" + label, on), highlight("seg:" + label, hover(x, y, w, 17)) * 0.4f);
        if (t > 0) card(c, x, y, w, 17, 6, Colors.mulAlpha(surface(0xE52E3032), t), Colors.mulAlpha(0x50FFFFFF, t));
        int color = Colors.lerp(TEXT_DIM, TEXT, t), left = x + (w - 13 - tws(label, 0.86f)) / 2;
        Icons.draw(c, icon, left, y + 4, color);
        textScaled(c, label, left + 13, y + 5, color, 0.86f);
        hit(x, y, w, 17, click);
    }

    private void sideButton(GuiGraphicsExtractor c, int x, int y, int w, int h, String label, Icons icon, boolean sel, int count, Object key, Runnable click) {
        boolean hov = hover(x, y, w, h);
        float t = anim(key, sel), over = highlight(key, hov);
        if (over > 0) rr(c, x, y, w, h, h / 2, Colors.alpha(TEXT, Math.round((pressed ? 32 : 15) * over)));
        if (t > 0.01f) {
            if (count >= 0) {
                // Turn the surface so the highlight fades from the icon towards the count.
                var matrix = c.pose();
                matrix.pushMatrix();
                matrix.translate(x, y + h);
                matrix.rotate(-(float) Math.PI / 2);
                roundedSurface(c, 0, 0, h, w, h / 2, Colors.mulAlpha(0x38FFFFFF, t), Colors.mulAlpha(0x20FFFFFF, t), 0);
                roundedSurface(c, 1, 1, h - 2, w - 2, h / 2 - 1, Colors.mulAlpha(surface(0x6B252627), t), Colors.mulAlpha(surface(0xBE151617), t), 0);
                matrix.popMatrix();
            } else rr(c, x, y, w, h, h / 2, Colors.mulAlpha(0x1FFFFFFF, t));
        }
        int color = Colors.lerp(TEXT_DIM, TEXT, Math.max(t, over));
        UiAtlas.sprite(c, icon.ordinal(), x + 9, y + (h - 12) / 2, 12, color);
        textScaled(c, label, x + 28, y + (h - 9) / 2, color, 1f);
        if (count >= 0 && sel) {
            String n = Integer.toString(count);
            int bw = Math.max(12, tws(n, 0.76f) + 5);
            int bx = x + w - bw - 7;
            rr(c, bx, y + (h - 12) / 2, bw, 12, 6, 0xFFF9FAFA);
            textScaled(c, n, bx + (bw - tws(n, 0.76f)) / 2, y + (h - 6) / 2, 0xFF0A0B0B, 0.76f);
        }
        hit(x, y, w, h, click);
    }

    // ---- module list

    void filter(String query) {
        search = query;
        updateResults();
        listScroll = listMax = 0;
    }

    private void updateResults() {
        List<Module> modules = PitufosClient.modules().all();
        if (activeOnly) modules = modules.stream().filter(Module::isEnabled).toList();
        results = activeOnly && search.isBlank() ? modules : ModuleManager.filter(modules, category, search);
        if (!global()) results = results.stream().filter(m -> !onShelf(m)).sorted(Comparator.comparingInt(m -> GROUP_ORDER.indexOf(m.group))).toList();
    }

    /** The list is not limited to the current category. */
    boolean global() { return activeOnly || !search.isBlank(); }

    /** Modules can also be switched by their keys while the menu is open. */
    @Override public void tick() {
        if (activeOnly) updateResults();
        if (!pressed && System.currentTimeMillis() >= themeDue) writeTheme();
    }

    void selectModule(Module m) {
        if (onShelf(m)) {
            setDrawer(Drawer.COSMETICS);
            openShelf(m instanceof Disguise ? NAME : 0);
            return;
        }
        selected = m;
        category = m.category;
        setDrawer(Drawer.MODULE);
    }

    private void drawModules(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        panel(c, x, y, w, h);
        int px = x + 8, pw = w - 18, fy = y + 9;
        boolean global = global();
        field(c, Field.SEARCH, px, fy, pw, 25, 26, 56, search, "Search all modules...");
        Icons.draw(c, Icons.SEARCH, px + 9, fy + 8, focus == Field.SEARCH ? TEXT : TEXT_DIM);
        String count = Integer.toString(results.size());
        int right = px + pw - (search.isEmpty() ? 6 : 23);
        int badge = Math.max(15, tws(count, 0.86f) + 8);
        boolean badgeHot = hover(right - badge, fy + 5, badge, 15);
        if (badgeHot) hint = activeOnly ? "Click to show every module" : "Click to show only the active modules";
        rr(c, right - badge, fy + 5, badge, 15, 7, activeOnly ? 0xFFF9FAFA : badgeHot ? 0x38FFFFFF : 0x10FFFFFF);
        textScaled(c, count, right - (badge + tws(count, 0.86f)) / 2, fy + 9, activeOnly ? 0xFF0A0B0B : TEXT_SOFT, 0.86f);
        hit(right - badge, fy + 5, badge, 15, () -> {
            activeOnly = !activeOnly;
            filter(search);
        });
        if (!search.isEmpty()) clearButton(c, px + pw - 20, fy + 4, Field.SEARCH);

        boolean grid = GuiSettings.GRID.on();
        int ty = fy + 31, view = px + pw - 104;
        rr(c, view, ty, 104, 17, 6, 0x10FFFFFF);
        segment(c, view, ty, 52, Icons.GRID, "Grid", grid, () -> { GuiSettings.GRID.set(true); listScroll = 0; });
        segment(c, view + 52, ty, 52, Icons.LIST, "List", !grid, () -> { GuiSettings.GRID.set(false); listScroll = 0; });

        int ly1 = fy + 55, ly2 = y + h - 7;
        clipY1 = ly1; clipY2 = ly2;
        MenuBatch.clip(c, px - 2, ly1, px + pw + 2, ly2);
        int rowH = GuiSettings.SHOW_DESC.on() ? 40 : 27;
        int start = ly1 - (int) listScroll, cy = start;
        if (results.isEmpty()) {
            String msg = activeOnly && search.isBlank() ? "No active modules" : "No matches in any category";
            text(c, msg, px + (pw - tw(msg)) / 2, ly1 + 30, TEXT_DIM);
            actionButton(c, px + (pw - 78) / 2, ly1 + 46, 78, 18, activeOnly ? "Show all" : "Clear search", () -> {
                activeOnly = false;
                filter("");
            });
        }
        int cols = grid ? 2 : 1, cardW = (pw - 6 * (cols - 1)) / cols, col = 0;
        Category last = null;
        String lastGroup = null;
        for (Module module : results) {
            Category in = module.category;
            if (col > 0 && (global ? last != in : !module.group.equals(lastGroup))) { // a new header starts a new row
                cy += rowH + 6;
                col = 0;
            }
            if (!global() && !module.group.equals(lastGroup)) {
                if (lastGroup != null) cy += 6;
                lastGroup = module.group;
                groupHeader(c, lastGroup, px, cy, pw);
                cy += 21;
            }
            if (global && last != in) {
                last = in;
                Icons.draw(c, Icons.valueOf(last.name()), px + 6, cy + 5, TEXT_DIM);
                textScaled(c, last.label, px + 21, cy + 6, TEXT_DIM, 0.9f);
                cy += 19;
            }
            if (cy + rowH > ly1 && cy < ly2) drawModuleCard(c, module, px + col * (cardW + 6), cy, cardW, rowH);
            if (++col == cols) {
                cy += rowH + 6;
                col = 0;
            }
        }
        if (col > 0) cy += rowH + 6;
        int contentH = cy - start;
        MenuBatch.unclip(c);
        clipY1 = 0; clipY2 = vh;
        listMax = Math.max(0, contentH - (ly2 - ly1));
        listScroll = Math.clamp(listScroll, 0, listMax);
        if (listMax > 0) scrollbar(c, x + w - 5, ly1, ly2, listScroll, listMax, contentH, v -> listScroll = v);
    }

    private void groupHeader(GuiGraphicsExtractor c, String name, int x, int y, int w) {
        ItemStack icon = groupIcons.get(name);
        if (icon != null) {
            MenuBatch.flush(c);
            c.item(icon, x + 2, y);
        }
        text(c, name, x + 23, y + 4, TEXT);
        int count = 0, on = 0;
        for (Module m : results) if (m.group.equals(name)) {
            count++;
            if (m.isEnabled()) on++;
        }
        String state = on + " / " + count + " on";
        int right = x + w - tws(state, 0.8f) - 3, line = x + 30 + tw(name);
        textScaled(c, state, right, y + 5, on > 0 ? TEXT_SOFT : TEXT_FAINT, 0.8f);
        UiAtlas.fill(c, line, y + 8, right - 7, y + 9, 0x2CFFFFFF);
    }

    private void drawModuleCard(GuiGraphicsExtractor c, Module m, int x, int y, int w, int h) {
        boolean sel = drawer == Drawer.MODULE && m == selected;
        boolean hov = hover(x, y, w - 34, h), switchHot = hover(x + w - 34, y, 34, h);
        float st = anim("mc:" + m.name, sel);
        float over = highlight(m.name, hov || switchHot);
        int edge = Math.round(16 + 12 * over + 51 * st);
        int fill = Colors.lerp(surface(0x830F1012), surface(0xE52E3032), st);
        int hoverFill = Colors.lerp(surface(0xCC242527), surface(0xED383A3C), st);
        card(c, x, y, w, h, ROW_RADIUS, Colors.lerp(fill, pressed && hov ? surface(0xEF424446) : hoverFill, over), Colors.alpha(TEXT, edge));
        boolean showDesc = GuiSettings.SHOW_DESC.on();
        int nameY = showDesc ? y + 9 : y + (h - 8) / 2;
        String bind = m.bind.get() >= 0 ? "[" + m.bind.keyName() + "]" : "";
        int maxW = w - 49;
        String name = trim(m.displayName, maxW - tws(bind, 0.8f) - 3);
        text(c, name, x + 11, nameY - 1, sel || hov || m.isEnabled() ? TEXT : TEXT_SOFT);
        if (!bind.isEmpty()) textScaled(c, bind, x + 13 + tw(name), nameY + 1, TEXT_DIM, 0.8f);
        if (showDesc) {
            float scale = 0.87f;
            String detail = trim(Lang.tr(m.description), (int) (maxW / scale));
            if (hov && !detail.equals(Lang.tr(m.description))) hint = Lang.tr(m.description);
            textScaled(c, detail, x + 11, y + 22, sel || hov ? TEXT_DIM : TEXT_FAINT, scale);
        }
        if (switchHot) rr(c, x + w - 31, y + (h - 17) / 2, 26, 17, 8, 0x21FFFFFF);
        toggleSwitch(c, x + w - SWITCH_W - 9, y + (h - SWITCH_H) / 2, "tg:" + m.name, m.isEnabled());
        Runnable toggle = () -> { playSound(TOGGLE); m.toggle(); ConfigManager.save(); };
        hit(x + w - 34, y, 34, h, toggle, toggle, null);
        hit(x, y, w - 34, h, () -> {
            if (!sel || palette != null) selectModule(m);
        }, toggle, null);
    }

    void scrollbar(GuiGraphicsExtractor c, int x, int y1, int y2, double scroll, double max, int content, DoubleConsumer to) {
        int trackH = y2 - y1;
        int thumbH = Math.max(14, (int) (trackH * (trackH / (double) content)));
        int ty = y1 + (int) ((trackH - thumbH) * (scroll / max));
        boolean hot = hover(x - 3, y1, 7, trackH);
        rr(c, x, ty, 3, thumbH, 1, hot || scrolling ? 0xEFFFFFFF : 0x79FFFFFF);
        hit(x - 3, y1, 7, trackH, () -> {
            scrolling = true;
            scrollGrab = mouseY >= ty && mouseY < ty + thumbH ? mouseY - ty : thumbH / 2.0;
        }, null, mx -> {
            to.accept(Math.clamp((mouseY - y1 - scrollGrab) / (trackH - thumbH), 0, 1) * max);
        });
    }

    // ---- drawers

    /** Draws drawer card + title block; returns the y where scrollable content starts. */
    private int drawerFrame(GuiGraphicsExtractor c, int x, int y, int w, int h, String title, String subtitle, Runnable reset) {
        panel(c, x, y, w, h);
        int px = x + 12;
        textScaled(c, trim(title, (int) ((w - 68) / 1.13f)), px, y + 11, TEXT, 1.13f);
        textScaled(c, trim(subtitle, (int) ((w - 28) / 0.87f)), px, y + 26, TEXT_DIM, 0.87f);
        if (reset != null) resetButton(c, x + w - 9, y + 9, title, reset);
        UiAtlas.fill(c, px, y + 41, x + w - 12, y + 42, 0x14FFFFFF);
        return y + 47;
    }

    void resetButton(GuiGraphicsExtractor c, int right, int gy, String title, Runnable reset) {
        boolean armed = resetUntil > System.currentTimeMillis();
        int bw = armed ? 43 : 19, gx = right - bw;
        boolean hot = hover(gx, gy, bw, 19);
        float over = highlight(Icons.GEAR, hot || armed);
        rr(c, gx, gy, bw, 19, 6, Colors.lerp(0x0DFFFFFF, 0x36FFFFFF, over));
        if (armed) textScaled(c, Lang.tr("Confirm"), gx + 6, gy + 6, TEXT, 0.9f);
        else Icons.draw(c, Icons.GEAR, gx + 5, gy + 5, hot ? TEXT : TEXT_DIM);
        if (hot) hint = Lang.tr("Reset to defaults") + ": " + title;
        hit(gx, gy, bw, 19, () -> {
            if (resetUntil > System.currentTimeMillis()) {
                reset.run();
                resetUntil = 0;
                ConfigManager.save();
            } else resetUntil = System.currentTimeMillis() + 2500;
        });
    }

    void beginScroll(GuiGraphicsExtractor c, int x, int y1, int w, int y2) {
        dX1 = x; dX2 = x + w; dY1 = y1; dY2 = y2;
        clipY1 = y1; clipY2 = y2;
        MenuBatch.clip(c, x + 2, y1, x + w - 2, y2);
    }

    void endScroll(GuiGraphicsExtractor c, int x, int w, int contentH) {
        MenuBatch.unclip(c);
        clipY1 = 0; clipY2 = vh;
        double max = Math.max(0, contentH - (dY2 - dY1));
        drawerMax = max;
        drawerScroll = Math.max(0, Math.min(max, drawerScroll));
        if (max > 0) scrollbar(c, x + w - 5, dY1, dY2, drawerScroll, max, contentH, v -> drawerScroll = v);
    }

    private void drawModuleDrawer(GuiGraphicsExtractor c, int x, int y, int w, int h, Module m) {
        int top = drawerFrame(c, x, y, w, h, m.displayName, m.category.label + "  /  " + m.group,
            m.settings.isEmpty() ? null : () -> resetModule(m));
        int px = x + 12, pw = w - 24;
        textScaled(c, Lang.tr("General"), px, top + 4, TEXT_FAINT, 0.86f);
        top = rowToggle(c, px, top + 15, pw, Lang.tr("Enabled"), m, m.isEnabled(), () -> { playSound(TOGGLE); m.toggle(); ConfigManager.save(); });
        top = rowBind(c, px, top, pw, Lang.tr("Toggle Bind"), m.bind) + 2;
        if (m.category == Category.VISUAL || m.category == Category.DRDONUT)
            top = drawTabs(c, px, top, pw, m.settings);
        beginScroll(c, x, top, w, y + h - 6);
        int start = top - (int) drawerScroll;
        endScroll(c, x, w, drawModuleBody(c, px, start, pw, m) - start + 4);
    }

    void resetModule(Module m) {
        m.resetSettings();
        drawerScroll = 0;
    }

    /** The preview and the rows of a module; returns where they end. */
    int drawModuleBody(GuiGraphicsExtractor c, int px, int cy, int pw, Module m) {
        if (m instanceof FakeRole roles) roles.filterRoles(roleFilter);
        int preview = m.previewHeight(page);
        if (preview > 0) {
            if (!(m instanceof FakeRole)) {
                rr(c, px - 2, cy - 2, pw + 4, preview, 9, Colors.alpha(accent(), 68));
                rr(c, px - 1, cy - 1, pw + 2, preview - 2, 8, GuiSettings.panel());
            }
            int previewY = cy;
            int inside = hover(px, cy, pw, preview) ? mouseY - cy : -1;
            MenuBatch.outside(c, () -> m.drawPreview(c, px, previewY, pw, mouseX - px, inside));
            hit(px, cy, pw, preview, () -> { m.previewClick(mouseX - px, mouseY - previewY, pw); ConfigManager.save(); });
            if (m instanceof FakeRole) {
                field(c, Field.ROLES, px, cy, pw, 20, 8, 20, roleFilter, Lang.tr("Search roles"));
                if (!roleFilter.isEmpty()) clearButton(c, px + pw - 19, cy + 2, Field.ROLES);
            }
            if (m instanceof PlayerESP esp) hit(px, cy, pw, preview - 4, () -> rotating = esp);
            cy += preview;
        } else cy = summary(c, px, cy, pw, m);
        if (m.settings.isEmpty()) {
            cy = description(c, Lang.tr(m.description), px, cy + 6, pw);
        } else cy = drawSettingRows(c, px, cy, pw, m.settings);
        return cy;
    }

    /** A live readout for modules without a rendered scene. */
    private int summary(GuiGraphicsExtractor c, int x, int y, int w, Module m) {
        boolean visible = page == null;
        int rows = 0;
        for (Setting<?> setting : m.settings) {
            if (setting instanceof HeaderSetting header) {
                visible = page == null || page == header;
                continue;
            }
            if (!visible || !setting.isVisible() || setting instanceof TextSetting || setting instanceof KeybindSetting) continue;
            if (rows == 0) {
                rr(c, x, y, w, 2, 1, borderSelected);
                y += 5;
            }
            String value;
            if (setting instanceof NumberSetting n) {
                value = n.display();
                rr(c, x + w / 2, y + 6, w / 5, 3, 1, track);
                rr(c, x + w / 2, y + 6, (int) Math.round(w / 5 * Math.clamp(n.progress(), 0, 1)), 3, 1, accent());
            } else if (setting instanceof BoolSetting b) {
                value = b.on() ? "ON" : "OFF";
                rr(c, x + w - 30, y + 5, 5, 5, 2, b.on() ? accent() : TEXT_FAINT);
            } else if (setting instanceof ColorSetting color) {
                value = color.hex();
                rr(c, x + w - 55, y + 3, 10, 9, 3, color.argb());
            } else if (setting instanceof ModeSetting mode) value = Lang.tr(mode.get());
            else if (setting instanceof RangeSetting range) value = range.display();
            else if (setting instanceof ItemListSetting items) value = String.valueOf(items.get().size());
            else continue;
            int space = setting instanceof NumberSetting ? w * 3 / 10 - 4 : w / 2 - 4;
            String v = trim(value, (int) (space / 0.82f));
            textScaled(c, trim(Lang.tr(setting.displayName), (int) ((w / 2 - 6) / 0.82f)), x + 2, y + 4, TEXT_DIM, 0.82f);
            textScaled(c, v, x + w - tws(v, 0.82f) - 2, y + 4, TEXT_SOFT, 0.82f);
            y += 15;
            if (++rows == 3) break;
        }
        if (rows == 0) return y;
        rr(c, x, y + 3, w, 1, 1, border);
        return y + 9;
    }

    /** Keep the section selector in view even when a page has a long list of controls. */
    int drawTabs(GuiGraphicsExtractor c, int x, int y, int w, List<Setting<?>> settings) {
        if (settings.isEmpty() || !(settings.getFirst() instanceof HeaderSetting)) return y;
        int count = 0, space = w - 4;
        float scale = 0.82f;
        for (Setting<?> s : settings) {
            if (!(s instanceof HeaderSetting header) || !s.isVisible()) continue;
            if (page == null || !page.isVisible()) page = header;
            space -= tws(Lang.tr(header.name), scale);
            count++;
        }
        if (count == 0) return y;
        rr(c, x, y, w, 22, 6, 0x0CFFFFFF);
        int left = x + 2;
        for (Setting<?> s : settings) {
            if (!(s instanceof HeaderSetting header) || !s.isVisible()) continue;
            int tw = tws(Lang.tr(header.name), scale), extra = space / count;
            int bw = tw + extra;
            boolean active = page == header;
            boolean hot = hover(left, y, bw, 22);
            float glow = Math.max(anim(header, active), highlight(header, hot) * 0.55f);
            if (glow > 0) rr(c, left, y + 2, bw, 18, 5, Colors.alpha(TEXT, Math.round(glow * 45)));
            textScaled(c, Lang.tr(header.name), left + extra / 2, y + 7, active || hot ? TEXT : TEXT_DIM, scale);
            hit(left, y, bw, 22, () -> { page = header; drawerScroll = drawerMax = 0; });
            left += bw;
            space -= extra;
            count--;
        }
        return y + 27;
    }

    private void drawCape(GuiGraphicsExtractor c, Disguise d, int index, int x, int y, int w, int h) {
        Identifier texture = d.capeTexture(index);
        if (texture != null) blit(c, texture, x, y, 1, 1, w, h, 10, 16, 64, 32);
        else if (d.capeFailed(index)) text(c, "!", x + w / 2 - 2, y + (h - 8) / 2, TEXT_DIM);
        else for (int i = -1; i <= 1; i++) {
            float pulse = still ? 0 : (float) Math.cos(lastNanos * 0.000000007 - i * 1.35);
            rr(c, x + w / 2 - 1 + i * 4, y + h / 2 - 1, 2, 2, 1, Colors.alpha(TEXT, Math.round(163 + pulse * 88)));
        }
    }

    private void choice(GuiGraphicsExtractor c, int x, int y, int w, String label, boolean active, Runnable click) {
        boolean hot = hover(x, y, w, 17);
        float t = Math.max(anim(label, active), highlight(label, hot) * 0.65f);
        card(c, x, y, w, 17, 5, Colors.lerp(card, cardSelected, t), Colors.lerp(border, borderSelected, t));
        text(c, label, x + (w - tw(label)) / 2, y + 4, active || hot ? TEXT : TEXT_DIM);
        hit(x, y, w, 17, click);
    }

    // ---- cosmetics

    private static final int CAPES = 4, NAME = CAPES + 1, SHELF_COLS = 4, FRONT = -20, BEHIND = 160;
    /** The shelves of Cosmetics, one per slot, and those of Disguise. */
    private static final int[][] SHELVES = {{0, 1, 2, 3}, {NAME, CAPES}};
    /** The open shelf. */
    private static int shelf;
    /** Degrees your player is turned by, as chosen and as drawn. */
    private float turnTo = side(), turned = turnTo, grabbed;

    /** Modules that live on the Cosmetics page instead of in the lists. */
    static boolean onShelf(Module m) { return m instanceof Cosmetics || m instanceof Disguise; }

    private void openShelf(int to) {
        shelf = to;
        listScroll = drawerScroll = 0;
        turnTo = side();
    }

    /** The side of your player that shows what is on the shelf. */
    private static float side() { return shelf == 2 || shelf == CAPES ? BEHIND : FRONT; }

    /** Cosmetics and Disguise, one at a time: its shelves at the left, your player and the rest of its settings at the right. */
    private void drawCosmetics(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        Cosmetics cosmetics = Cosmetics.get();
        Disguise disguise = Disguise.get();
        boolean disguised = shelf >= CAPES;
        Module owner = disguised ? disguise : cosmetics;
        int side = 204, left = w - side - 7;
        panel(c, x, y, left, h);
        int px = x + 8, pw = left - 18, group = (pw - 5) / 2;
        drawGroup(c, px, y + 8, group, cosmetics, !disguised, 0);
        drawGroup(c, px + pw - group, y + 8, group, disguise, disguised, NAME);
        int[] shelves = SHELVES[disguised ? 1 : 0];
        int tab = (pw - 3 * (shelves.length - 1)) / shelves.length;
        for (int i = 0; i < shelves.length; i++) {
            int to = shelves[i];
            choice(c, px + i * (tab + 3), y + 40, tab, Lang.tr(to == NAME ? "Name & Skin" : to == CAPES ? "Capes" : cosmetics.slots.get(to).displayName), shelf == to, () -> openShelf(to));
        }
        int top = y + 64, bottom = y + h - 7;
        if (shelf == NAME) {
            listMax = 0;
            drawDisguise(c, px, top, pw, disguise);
        } else drawShelf(c, px, top, pw, bottom, shelf == CAPES ? disguise.cape : cosmetics.slots.get(shelf), owner);

        int dx = x + left + 7;
        if (palette != null) {
            drawPalette(c, dx, y, side, h, palette);
            return;
        }
        panel(c, dx, y, side, h);
        int rx = dx + 12, rw = side - 24, ph = disguised ? h - 125 : h / 2; // Disguise has few rows
        turned = ease(turned, turnTo);
        roundedSurface(c, rx, y + 9, rw, ph, 7, surface(0xFF2B2D33), surface(0xFF141518), 0);
        MenuBatch.outside(c, () -> cosmetics.drawPlayer(c, rx, y + 9, rw, ph, turned));
        String alias = Disguise.alias();
        if (!alias.isEmpty()) {
            String tag = trim(alias, rw - 64);
            int tagW = tw(tag) + 12;
            rr(c, rx + (rw - tagW) / 2, y + 15, tagW, 14, 4, 0x80000000);
            text(c, tag, rx + (rw - tagW) / 2 + 6, y + 18, TEXT);
        }
        hit(rx, y + 9, rw, ph, () -> grabbed = mouseX - turnTo, null, mx -> turnTo = (float) mx - grabbed);
        resetButton(c, rx + rw - 5, y + 14, owner.displayName, () -> resetModule(owner));
        int cy = y + ph + 14, half = (rw - 4) / 2;
        boolean front = Math.cos(Math.toRadians(turnTo)) > 0;
        choice(c, rx, cy, half, Lang.tr("Front"), front, () -> turnTo = FRONT);
        choice(c, rx + rw - half, cy, half, Lang.tr("Behind"), !front, () -> turnTo = BEHIND);
        cy += 22;
        beginScroll(c, dx, cy, side, y + h - 6);
        int from = cy - (int) drawerScroll;
        cy = drawSettingRows(c, rx, from, rw, cosmetics.rows(shelf));
        cy = rowBind(c, rx, cy, rw, Lang.tr("Toggle Bind"), owner.bind);
        endScroll(c, dx, side, cy - from + 4);
    }

    /** One of the two modules of the page: a click opens its shelves, the switch turns it on. */
    private void drawGroup(GuiGraphicsExtractor c, int x, int y, int w, Module m, boolean open, int to) {
        boolean hot = hover(x, y, w, 26);
        float t = anim(m.getClass(), open), over = highlight(m.getClass(), hot);
        card(c, x, y, w, 26, ROW_RADIUS, Colors.lerp(Colors.lerp(card, cardHover, over), cardSelected, t), Colors.lerp(Colors.lerp(border, borderSelected, over), accent(), t));
        text(c, m.displayName, x + 10, y + 9, open || hot ? TEXT : TEXT_SOFT);
        int sx = x + w - SWITCH_W - 9;
        toggleSwitch(c, sx, y + 9, m, m.isEnabled());
        hit(x, y, w, 26, () -> { clickSound(); openShelf(to); });
        hit(sx - 6, y, SWITCH_W + 15, 26, () -> { playSound(TOGGLE); m.toggle(); ConfigManager.save(); });
    }

    /** The name and the skin of Disguise, each with who sees it. */
    private void drawDisguise(GuiGraphicsExtractor c, int x, int y, int w, Disguise d) {
        int ix = x + 10, iw = w - 20;
        card(c, x, y, w, 62, ROW_RADIUS, card, border);
        rowText(c, ix, y + 6, iw, d.alias);
        textScaled(c, Lang.tr("Only you see this name"), ix, y + 47, TEXT_FAINT, 0.82f);
        y += 67;
        card(c, x, y, w, 102, ROW_RADIUS, card, border);
        rowText(c, ix, y + 6, iw, d.skin);
        textScaled(c, trim(Lang.tr(d.skinStatus()), (int) (iw / 0.82f)), ix, y + 47, TEXT_SOFT, 0.82f);
        text(c, Lang.tr(d.arms.displayName), ix, y + 66, TEXT_SOFT);
        int arm = (iw * 2 / 3 - 6) / 3;
        for (int i = 0; i < 3; i++) {
            String mode = d.arms.modes[i];
            choice(c, ix + iw - (3 - i) * (arm + 3) + 3, y + 62, arm, Lang.tr(mode), d.arms.index() == i, () -> { clickSound(); d.arms.set(mode); ConfigManager.save(); });
        }
        description(c, Lang.tr("Friends who use this client see the skin too, unless it is a PNG of your own."), ix, y + 86, iw);
    }

    /** What there is to wear in one place, as cards. */
    private void drawShelf(GuiGraphicsExtractor c, int px, int top, int pw, int bottom, ModeSetting shown, Module owner) {
        Cosmetics cosmetics = Cosmetics.get();
        Disguise disguise = Disguise.get();
        String note = shelf != CAPES ? "" : cosmetics.isEnabled() || cosmetics.ownCape.get().isBlank() ? cosmetics.capeNote() : "Turn Cosmetics on to wear your Own Cape";
        if (!note.isEmpty()) {
            textScaled(c, trim(Lang.tr(note), (int) (pw / 0.82f)), px + 1, top, 0xFFFFDAA0, 0.82f);
            top += 13;
        }
        clipY1 = top; clipY2 = bottom;
        MenuBatch.clip(c, px - 2, top, px + pw + 2, bottom);
        int cw = (pw - 5 * (SHELF_COLS - 1)) / SHELF_COLS, ch = cw + 12, start = top - (int) listScroll;
        for (int i = 0; i < shown.modes.length; i++) {
            int cx = px + i % SHELF_COLS * (cw + 5), cy = start + i / SHELF_COLS * (ch + 5);
            if (cy + ch <= top || cy >= bottom) continue; // a cape loads when it comes into view
            int index = i;
            boolean on = owner.isEnabled() && shown.index() == i;
            float worn = anim(shown.name + i, on), over = highlight(shown.name + i, hover(cx, cy, cw, ch));
            card(c, cx, cy, cw, ch, ROW_RADIUS, Colors.lerp(Colors.lerp(card, cardHover, over), cardSelected, worn), Colors.lerp(Colors.lerp(border, borderSelected, over), accent(), worn));
            if (i == 0) text(c, "×", cx + (cw - tw("×")) / 2, cy + cw / 2 - 4, TEXT_DIM);
            else if (shelf == CAPES) drawCape(c, disguise, i, cx + (cw - 35) / 2, cy + (cw - 56) / 2 + 2, 35, 56);
            else drawModel(c, shown.modes[i], cx + 4, cy + 4, cw - 8);
            String name = trim(Lang.tr(shown.modes[i]), (int) ((cw - 8) / 0.82f));
            textScaled(c, name, cx + (cw - tws(name, 0.82f)) / 2, cy + ch - 12, on ? TEXT : TEXT_SOFT, 0.82f);
            hit(cx, cy, cw, ch, () -> {
                clickSound();
                shown.set(shown.modes[index]);
                if (index > 0 && !owner.isEnabled()) owner.toggle();
                ConfigManager.save();
            });
        }
        MenuBatch.unclip(c);
        clipY1 = 0; clipY2 = vh;
        int content = Math.ceilDiv(shown.modes.length, SHELF_COLS) * (ch + 5) - 5;
        listMax = Math.max(0, content - (bottom - top));
        listScroll = Math.clamp(listScroll, 0, listMax);
        if (listMax > 0) scrollbar(c, px + pw + 5, top, bottom, listScroll, listMax, content, v -> listScroll = v);
    }

    /** The picture of a cosmetic from cosmeticos/cosmetics/pictures.py. */
    private void drawModel(GuiGraphicsExtractor c, String name, int x, int y, int size) {
        int cell = Cosmetics.picture(name), px = Cosmetics.PICTURE;
        blit(c, Cosmetics.PICTURES, x, y, cell % Cosmetics.COLUMNS * px, cell / Cosmetics.COLUMNS * px, size, size, px, px, Cosmetics.COLUMNS * px, Cosmetics.ROWS * px);
    }

    private static final List<Setting<?>> LANGUAGE = List.of(GuiSettings.LANGUAGE);

    private void drawClientSettings(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        int top = drawerFrame(c, x, y, w, h, "Client settings", PitufosClient.NAME + " interface", () -> { for (Setting<?> s : GuiSettings.GENERAL) s.reset(); });
        int px = x + 12, pw = w - 24;
        beginScroll(c, x, top, w, y + h - 6);
        int cy = top - (int) drawerScroll, start = cy;
        actionButton(c, px, cy + 2, pw, 26, GuiSettings.V2.on() ? "Switch to classic menu" : "Switch to Pitufos v2", () -> {
            GuiSettings.V2.toggle();
            minecraft.gui.setScreen(open());
        });
        cy += 34;
        cy = drawSettingRows(c, px, cy, pw, LANGUAGE);
        cy = drawSettingRows(c, px, cy, pw, GuiSettings.GENERAL);
        actionButton(c, px, cy + 4, pw, 26, "Sync Discord", DiscordAvatar::sync);
        cy += 34;
        if (!DiscordAvatar.status().isEmpty()) {
            text(c, trim(DiscordAvatar.status(), pw), px, cy, TEXT_SOFT);
            cy += 12;
        }
        // what Online sends, said where the Discord account is
        for (String line : new String[] {"While the game is open, the staff of the client", "sees your name, Discord and time online."}) {
            textScaled(c, Lang.tr(line), px, cy + 4, TEXT_FAINT, 0.78f);
            cy += 10;
        }
        endScroll(c, x, w, cy - start + 6);
    }

    private void drawAppearance(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        int top = drawerFrame(c, x, y, w, h, "Appearance", "Theme and background", () -> {
            for (Setting<?> s : GuiSettings.LOOK) s.reset();
            for (Setting<?> s : List.of(GuiSettings.PANEL, GuiSettings.THEME)) s.reset();
        });
        int px = x + 12, pw = w - 24;
        beginScroll(c, x, top, w, y + h - 6);
        int start = top - (int) drawerScroll, cy = themes(c, px, start, pw);
        cy = drawSettingRows(c, px, cy, pw, GuiSettings.LOOK);
        endScroll(c, x, w, cy - start + 6);
    }

    /** Every module with its key, the ones in use first. Keys are set here like in the module's own settings. */
    private final Map<Integer, Integer> keyUses = new HashMap<>();
    private final Map<String, Optional<Profiles.Preview>> previews = new HashMap<>();
    private int liveAccent, livePanel;
    private boolean themeColour(Object field) {
        return field == GuiSettings.PANEL;
    }

    /** When the new look goes to the disk, 0 if it is there. That takes several frames, so it waits until the user is done choosing. */
    private long themeDue;

    private void saveTheme() {
        themeDue = System.currentTimeMillis() + 1000;
    }

    private void writeTheme() {
        if (themeDue == 0) return;
        themeDue = 0;
        previews.clear();
        if (!Profiles.saveTheme()) status = Lang.tr("Could not save theme");
    }

    private int fadeColour(int current, int target) {
        if (still || current == 0 || current == target) return target;
        int next = Colors.lerp(current, target, 1 - (float) Math.exp(-dt * 15));
        return next == current ? target : next;
    }

    private void drawKeybinds(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        int top = drawerFrame(c, x, y, w, h, "Keybinds", Lang.tr("Module and key"), null);
        int px = x + 12, pw = w - 24;
        field(c, Field.KEYS, px, top, pw, 22, 22, 20, keyFilter, Lang.tr("Search modules"));
        Icons.draw(c, Icons.SEARCH, px + 7, top + 7, TEXT_DIM);
        if (!keyFilter.isEmpty()) clearButton(c, px + pw - 19, top + 3, Field.KEYS);
        top += 28;
        beginScroll(c, x, top, w, y + h - 6);
        int cy = top - (int) drawerScroll, start = cy;
        String query = keyFilter.strip().toLowerCase(Locale.ROOT);
        keyUses.clear();
        for (Module m : PitufosClient.modules().all()) {
            if (m.bind.get() >= 0) keyUses.merge(m.bind.get(), 1, Integer::sum);
            for (Setting<?> setting : m.settings)
                if (setting instanceof KeybindSetting k && k != m.bind && k.get() >= 0) keyUses.merge(k.get(), 1, Integer::sum);
        }
        for (int pass = 0; pass < 2; pass++) {
            boolean used = pass == 0;
            textScaled(c, Lang.tr(used ? "In use" : "Not set"), px + 1, cy + 5, TEXT_DIM, 0.85f);
            cy += 18;
            int first = cy;
            for (Module m : PitufosClient.modules().all()) {
                if (!query.isEmpty() && !m.displayName.toLowerCase(Locale.ROOT).contains(query)) continue;
                if ((m.bind.get() >= 0) == used) cy = keyCard(c, px, cy, pw, m.displayName, m.bind);
                if (used) for (Setting<?> setting : m.settings)
                    if (setting instanceof KeybindSetting k && k != m.bind && k.get() >= 0)
                        cy = keyCard(c, px, cy, pw, m.displayName + " " + Lang.tr(k.displayName), k);
            }
            if (cy == first && used) {
                glassCard(c, px, cy, pw, 30, border);
                Icons.draw(c, Icons.KEYBINDS, px + 9, cy + 11, TEXT_DIM);
                textScaled(c, Lang.tr(keyFilter.isEmpty() ? "No shortcuts yet" : "No matching shortcuts"), px + 25, cy + 11, TEXT_DIM, 0.87f);
                cy += 34;
            }
        }
        endScroll(c, x, w, cy - start + 4);
    }

    private void glassCard(GuiGraphicsExtractor c, int x, int y, int w, int h, int edge) {
        rr(c, x, y + 2, w, h, 9, 0x28000000);
        rr(c, x, y, w, h, 9, edge);
        int panel = GuiSettings.panel();
        roundedSurface(c, x + 1, y + 1, w - 2, h - 2, 8,
            Colors.alpha(Colors.lerp(panel, 0xFFFFFFFF, 0.06f), 225),
            Colors.alpha(Colors.lerp(panel, 0xFF000000, 0.28f), 237), 0);
    }

    private int keyCard(GuiGraphicsExtractor c, int x, int y, int w, String label, KeybindSetting k) {
        if (y + 30 < clipY1 || y > clipY2) return y + 34;
        boolean bound = k.get() >= 0, conflict = keyUses.getOrDefault(k.get(), 0) > 1;
        String value = listening == k ? Lang.tr("Press a key...") : bound ? k.keyName() : Lang.tr("None");
        int pw = Math.clamp(tws(value, 0.85f) + 16, 38, w / 2), px = x + w - pw - (bound ? 22 : 6);
        boolean hot = hover(px, y + 5, pw, 20);
        float lift = highlight(k, hot), scale = still ? 1 : 1 - 0.02f * anim(k, hot && pressed);
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x + w / 2f, y + 15 - (still ? 0 : lift));
        pose.scale(scale, scale);
        pose.translate(-x - w / 2f, -y - 15);
        int edge = conflict ? 0x99FFBC82 : Colors.lerp(borderSelected, accent(), lift);
        glassCard(c, x, y, w, 30, edge);
        textScaled(c, trim(label, (int) ((px - x - 14) / 0.9f)), x + 9, y + 11, TEXT_SOFT, 0.9f);
        rr(c, px, y + 5, pw, 20, 10, conflict ? 0x44FFAC65 : Colors.alpha(accent(), listening == k ? 120 : 55));
        String key = trim(value, (int) ((pw - 8) / 0.85f));
        textScaled(c, key, px + (pw - tws(key, 0.85f)) / 2, y + 11, TEXT, 0.85f);
        if (conflict && hover(x, y, w, 30)) hint = Lang.tr("Shared shortcut");
        hit(px, y + 5, pw, 20, () -> listening = k, () -> bindTo(k, -1), null);
        if (bound) {
            text(c, "×", x + w - 15, y + 11, TEXT_DIM);
            hit(x + w - 21, y + 5, 20, 20, () -> bindTo(k, -1));
        }
        pose.popMatrix();
        return y + 34;
    }

    private void flower(GuiGraphicsExtractor c, int x, int y, int color) {
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 0.4;
            rr(c, x - 2 + (int) Math.round(4 * Math.sin(a)), y - 2 - (int) Math.round(4 * Math.cos(a)), 5, 5, 2, color);
        }
        rr(c, x - 1, y - 1, 3, 3, 1, TEXT);
    }

    private int themes(GuiGraphicsExtractor c, int x, int y, int w) {
        var theme = GuiSettings.THEME;
        text(c, "Themes", x, y + 4, TEXT);
        String save = Lang.tr("Applies instantly · saved to your config");
        textScaled(c, save, x, y + 18, TEXT_DIM, 0.79f);
        y += 14;
        textScaled(c, Lang.tr("Flowers"), x, y + 21, TEXT_SOFT, 0.86f);
        y += 34;
        int cw = (w - 10) / 3;
        for (int i = 0; i < theme.modes.length; i++) {
            int left = x + i % 3 * (cw + 5), top = y + i / 3 * 53, width = i == 6 ? w : cw;
            String name = theme.modes[i];
            int a = GuiSettings.accent(i), b = GuiSettings.panel(i);
            boolean chosen = theme.is(name);
            if (chosen) rr(c, left - 2, top - 2, width + 4, 52, 10, Colors.alpha(a, 50));
            glassCard(c, left, top, width, 48, chosen ? a : hover(left, top, width, 48) ? borderSelected : border);
            rr(c, left + 4, top + 4, width - 8, 26, 6, b);
            flower(c, left + 14, top + 16, a);
            rr(c, left + 23, top + 12, i == 6 ? width - 56 : width - 30, 2, 1, TEXT_SOFT);
            rr(c, left + 23, top + 18, (i == 6 ? width - 56 : width - 30) * 2 / 3, 3, 1, a);
            if (i == 6) card(c, left + width - 25, top + 9, 16, 16, 8, GuiSettings.PANEL.argb() | 0xFF000000, borderSelected);
            float scale = Math.min(0.85f, (width - 17f) / tw(name));
            textScaled(c, name, left + 4, top + 36, TEXT_SOFT, scale);
            rr(c, left + width - 11, top + 35, 7, 7, 3, chosen ? a : borderSelected);
            if (chosen) rr(c, left + width - 9, top + 37, 3, 3, 1, TEXT);
            hit(left, top, width, 48, () -> { theme.set(name); saveTheme(); });
        }
        y += 161;
        if (theme.is("Custom")) {
            textScaled(c, Lang.tr("Custom Colour"), x, y + 4, TEXT_SOFT, 0.88f);
            y = colour(c, x, y + 18, w, GuiSettings.PANEL);
        }
        return y + 8;
    }

    private int colour(GuiGraphicsExtractor c, int x, int y, int w, ColorSetting cs) {
        glassCard(c, x, y, w, 29, border);
        rr(c, x + 7, y + 6, 17, 17, 5, cs.argb());
        textScaled(c, Lang.tr("Background"), x + 30, y + 11, TEXT, 0.85f);
        hit(x + 4, y + 3, 68, 23, () -> { palette = cs; resetUntil = 0; });
        field(c, cs, x + w - 78, y + 5, 72, 19, 6, 4, cs.hex(), "#RRGGBB");
        return y + 34;
    }

    void configsTab(ConfigTab to) {
        finishEdit(false);
        configTab = to;
        previews.clear();
        if (to == ConfigTab.PUBLIC) PublicConfigs.refresh();
        editing = status = armed = "";
        drawerScroll = 0;
    }

    private void drawConfigs(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        int top = drawerFrame(c, x, y, w, h, "Configs", Lang.tr("Active config") + ": " + Profiles.active(), () -> {
            ConfigManager.resetAll();
            status = Lang.tr("Everything is off and back to default.");
        });
        int px = x + 12, pw = w - 24, half = (pw - 4) / 2, third = (pw - 8) / 3;
        choice(c, px, top, third, Lang.tr("Mine"), configTab == ConfigTab.MINE, () -> configsTab(ConfigTab.MINE));
        choice(c, px + third + 4, top, third, Lang.tr("Public"), configTab == ConfigTab.PUBLIC, () -> configsTab(ConfigTab.PUBLIC));
        choice(c, px + pw - third, top, third, Lang.tr("Create"), configTab == ConfigTab.CREATE, () -> configsTab(ConfigTab.CREATE));
        top += 23;
        if (configTab == ConfigTab.CREATE) {
            beginScroll(c, x, top, w, y + h - 6);
            int start = top - (int) drawerScroll;
            endScroll(c, x, w, drawNewConfig(c, px, start, pw, half) - start + 4);
            return;
        }
        field(c, Field.CONFIGS, px, top, pw, 22, 22, 20, configFilter, Lang.tr("Search configs"));
        Icons.draw(c, Icons.SEARCH, px + 7, top + 7, TEXT_DIM);
        if (!configFilter.isEmpty()) clearButton(c, px + pw - 19, top + 3, Field.CONFIGS);
        top += 27;
        if (configTab == ConfigTab.PUBLIC) PublicConfigs.show(configFilter.strip());
        String line = !status.isEmpty() ? status : configTab == ConfigTab.MINE ? Lang.tr("Edit updates, shares or deletes") : PublicConfigs.status();
        textScaled(c, trim(line.isEmpty() ? Lang.tr("Names and webhooks are never shared") : line, (int) (pw / 0.82f)), px + 1, top, TEXT_DIM, 0.82f);
        top += 13;
        beginScroll(c, x, top, w, y + h - 6);
        int cy = top - (int) drawerScroll, start = cy;
        if (configTab == ConfigTab.PUBLIC) {
            for (PublicConfigs.Entry e : List.copyOf(PublicConfigs.found())) {
                int ch = 56 + (e.about().isEmpty() ? 0 : 12) + (e.tags().isEmpty() ? 0 : 16);
                if (cy + ch >= top && cy <= y + h) publicCard(c, px, cy, pw, ch, e);
                cy += ch + 5;
            }
            if (PublicConfigs.more()) {
                actionButton(c, px, cy, pw, 20, Lang.tr("Show more"), PublicConfigs::next);
                cy += 25;
            }
            if (cy == start) textScaled(c, Lang.tr("No matching configs"), px + 1, cy + 4, TEXT_DIM, 0.87f);
            endScroll(c, x, w, cy - start);
            return;
        }
        liveAccent = fadeColour(liveAccent, accent());
        livePanel = fadeColour(livePanel, GuiSettings.panel());
        String query = configFilter.strip().toLowerCase(Locale.ROOT);
        for (String name : Profiles.names()) {
            Profiles.Preview saved = previews.computeIfAbsent(name, key -> Optional.ofNullable(Profiles.preview(key))).orElse(null);
            String about = saved == null ? "" : saved.description(), tags = saved == null ? "" : saved.tags();
            if (!(name + "\n" + about + "\n" + tags).toLowerCase(Locale.ROOT).contains(query)) continue;
            int ch = 75 + (about.isEmpty() ? 0 : 12) + (tags.isEmpty() ? 0 : 16) + (editing.equals(name) ? 22 : 0);
            if (cy + ch >= top && cy <= y + h) configCard(c, px, cy, pw, ch, name, saved);
            cy += ch + 5;
        }
        if (cy == start) textScaled(c, Lang.tr("No matching configs"), px + 1, cy + 4, TEXT_DIM, 0.87f);
        endScroll(c, x, w, cy - start);
    }

    private void configCard(GuiGraphicsExtractor c, int px, int cy, int pw, int h, String name, Profiles.Preview saved) {
        boolean active = name.equals(Profiles.active());
        glassCard(c, px, cy, pw, h, Colors.lerp(border, accent(), anim(name, active)));
        Profiles.Preview snap = active ? null : saved;
        int a = active ? liveAccent : snap == null ? TEXT_DIM : snap.accent();
        int b = active ? livePanel : snap == null ? card : snap.panel();
        int count = snap == null ? PitufosClient.modules().activeCount() : snap.enabled();
        String nick = snap == null ? Disguise.alias() : snap.nick();
        if (nick.isBlank()) nick = NameProtect.censor(minecraft.getUser().getName());
        int mx = px + pw - 81;
        rr(c, mx, cy + 5, 76, 41, 7, b);
        flower(c, mx + 65, cy + 16, a);
        if (minecraft.player != null) {
            var skin = minecraft.player.getSkin().body().texturePath();
            blit(c, skin, mx + 5, cy + 10, 8, 8, 12, 12, 8, 8, 64, 64);
            blit(c, skin, mx + 5, cy + 10, 40, 8, 12, 12, 8, 8, 64, 64);
        }
        textScaled(c, trim(nick, 54), mx + 19, cy + 13, TEXT, 0.68f);
        for (int i = 0; i < 3; i++)
            rr(c, mx + 7, cy + 28 + 4 * i, 62 - 12 * i, 2, 1, i < count ? a : borderSelected);
        text(c, trim(name, pw - 94), px + 8, cy + 8, TEXT);
        if (saved != null) textScaled(c, saved.date(), px + 8, cy + 21, TEXT_DIM, 0.75f);
        rr(c, px + 8, cy + 34, 10, 10, 5, a);
        rr(c, px + 21, cy + 34, 10, 10, 5, b);
        textScaled(c, count + " on", px + 37, cy + 36, TEXT_DIM, 0.78f);

        int left = px + 8, width = pw - 16, y = cy + 51;
        if (saved != null) y = aboutConfig(c, left, y, width, saved.description(), saved.tags(), a);
        int accented = Colors.alpha(accent(), 70);
        Runnable load = () -> {
            playSound(CONFIG);
            status = Lang.tr(Profiles.load(name) ? "Loaded" : "Could not load") + " " + name;
        };
        if (name.equals(Profiles.DEFAULT)) { // it saves itself and always stays
            cardButton(c, left, y, width, name, "Load", accented, load);
        } else if (editing.equals(name)) {
            int third = (width - 8) / 3;
            cardButton(c, left, y, third, name, "Cancel", card, () -> editing = armed = "");
            cardButton(c, left + third + 4, y, third, name, "Update", accented, () -> {
                if (!confirm("Update " + name)) return;
                previews.clear();
                editing = "";
                status = Lang.tr(Profiles.save(name) ? "Updated" : "Could not save") + " " + name;
            });
            cardButton(c, left + width - third, y, third, name, "Delete", 0xC0BF3636, () -> {
                if (!confirm("Delete " + name)) return;
                previews.clear();
                editing = "";
                status = Lang.tr(Profiles.delete(name) ? "Deleted" : "Could not delete") + " " + name;
            });
            cardButton(c, left, y + 22, width, name, "Share with everyone", card, () -> {
                if (!confirm("Share with everyone " + name)) return;
                editing = "";
                PublicConfigs.publish(name, told -> status = told);
            });
        } else {
            int half = (width - 4) / 2;
            cardButton(c, left, y, half, name, "Load", accented, load);
            cardButton(c, left + width - half, y, half, name, "Edit", card, () -> { editing = name; armed = ""; });
        }
    }

    /** Description and tags of a config; returns where the card goes on. */
    private int aboutConfig(GuiGraphicsExtractor c, int left, int y, int width, String about, String tags, int colour) {
        if (!about.isEmpty()) {
            textScaled(c, trim(about, (int) (width / 0.82f)), left, y, TEXT_SOFT, 0.82f);
            if (hover(left, y - 2, width, 12)) hint = about;
            y += 12;
        }
        if (tags.isEmpty()) return y;
        int tx = left;
        for (String tag : tags.split(" *, *")) {
            int tagW = tws(tag, 0.75f) + 10;
            if (tx + tagW > left + width) break;
            rr(c, tx, y, tagW, 12, 4, Colors.alpha(colour, 50));
            textScaled(c, tag, tx + 5, y + 3, TEXT_SOFT, 0.75f);
            tx += tagW + 4;
        }
        return y + 16;
    }

    /** A config somebody shares with everyone. */
    private void publicCard(GuiGraphicsExtractor c, int px, int cy, int pw, int h, PublicConfigs.Entry e) {
        glassCard(c, px, cy, pw, h, border);
        int left = px + 8, width = pw - 16;
        String count = e.downloads() + " " + Lang.tr("downloads");
        int countW = tws(count, 0.75f);
        text(c, trim(e.name(), width - countW - 6), left, cy + 8, TEXT);
        textScaled(c, count, left + width - countW, cy + 9, TEXT_DIM, 0.75f);
        textScaled(c, trim(NameProtect.censor(e.author()) + "  /  " + e.date(), (int) (width / 0.75f)), left, cy + 21, TEXT_DIM, 0.75f);
        int y = aboutConfig(c, left, cy + 32, width, e.about(), e.tags(), accent()), half = e.mine() ? (width - 4) / 2 : width;
        cardButton(c, left, y, half, e.id(), "Download", Colors.alpha(accent(), 70), () -> {
            playSound(CONFIG);
            PublicConfigs.download(e, told -> status = told);
        });
        if (e.mine()) cardButton(c, left + width - half, y, half, e.id(), "Delete", 0xC0BF3636, () -> {
            if (confirm("Delete " + e.id())) PublicConfigs.delete(e, told -> status = told);
        });
    }

    /** A button on the card of a config; one that {@link #confirm} waits for asks first. */
    private void cardButton(GuiGraphicsExtractor c, int x, int y, int w, String config, String label, int fill, Runnable click) {
        String shown = Lang.tr(armed(label + " " + config) ? "Confirm" : label);
        float over = highlight(label + " " + config, hover(x, y, w, 18));
        card(c, x, y, w, 18, 6, Colors.lerp(fill, cardHover, over * 0.4f), Colors.lerp(border, borderSelected, over));
        textScaled(c, shown, x + (w - tws(shown, 0.85f)) / 2, y + 6, TEXT, 0.85f);
        hit(x, y, w, 18, click);
    }

    private int drawNewConfig(GuiGraphicsExtractor c, int px, int cy, int pw, int half) {
        cy = configField(c, px, cy, pw, Field.PROFILE, "Config name", profileInput, 20, "e.g. Crystal PvP");
        cy = configField(c, px, cy, pw, Field.ABOUT, "Description (optional)", aboutInput, 50, "What the config does");
        textScaled(c, "Tags", px + 1, cy, TEXT_SOFT, 0.86f);
        cy += 12;
        List<String> tags = Profiles.tags();
        for (int i = 0; i < tags.size(); i++) {
            String tag = tags.get(i);
            choice(c, i % 2 == 0 ? px : px + pw - half, cy + i / 2 * 21, half, tag, newTags.contains(tag), () -> { if (!newTags.remove(tag)) newTags.add(tag); });
        }
        cy += (tags.size() + 1) / 2 * 21 + 5;
        choice(c, px, cy, half, Lang.tr("Only me"), !forAll, () -> forAll = false);
        choice(c, px + pw - half, cy, half, Lang.tr("Everyone"), forAll, () -> forAll = true);
        cy += 23;
        actionButton(c, px, cy, pw, 22, Lang.tr("Create config"), this::createConfig);
        cy += 30;
        cy = requirement(c, px, cy, profileInput, "Name needs 3-20 characters");
        textScaled(c, trim(status, (int) (pw / 0.82f)), px + 1, cy + 2, TEXT, 0.82f);
        return cy + 13;
    }

    private int configField(GuiGraphicsExtractor c, int x, int y, int w, Field key, String label, String value, int max, String example) {
        String count = value.length() + "/" + max;
        textScaled(c, Lang.tr(label), x + 1, y, TEXT_SOFT, 0.86f);
        textScaled(c, count, x + w - tws(count, 0.78f) - 1, y + 1, TEXT_DIM, 0.78f);
        field(c, key, x, y + 12, w, 21, 8, 8, value, Lang.tr(example));
        return y + 40;
    }

    private int requirement(GuiGraphicsExtractor c, int x, int y, String value, String label) {
        boolean met = value.strip().length() >= 3;
        rr(c, x + 2, y + 1, 6, 6, 3, met ? accent() : borderSelected);
        textScaled(c, Lang.tr(label), x + 13, y, met ? TEXT : TEXT_DIM, 0.82f);
        return y + 13;
    }

    /** Saves the live settings as a new config; one that exists changes only through its card. */
    private void createConfig() {
        String name = profileInput.strip(), about = aboutInput.strip();
        Profiles.refresh();
        if (name.length() < 3) status = Lang.tr("Name needs 3-20 characters");
        else if (Profiles.exists(name)) status = Lang.tr("This name exists: use Edit on its card");
        else if (!Profiles.save(name)) status = Lang.tr("Start the name with a letter or digit");
        else {
            boolean described = Profiles.describe(name, about, String.join(", ", Profiles.tags().stream().filter(newTags::contains).toList()));
            configsTab(ConfigTab.MINE);
            profileInput = aboutInput = configFilter = "";
            newTags.clear();
            status = Lang.tr(described ? "Created" : "Could not save the description of") + " " + name;
            if (forAll) PublicConfigs.publish(name, told -> status = told);
            forAll = false;
        }
    }

    private boolean armed(String action) { return armed.equals(action) && armedUntil > System.currentTimeMillis(); }

    /** True on the second click within 2.5 seconds. */
    private boolean confirm(String action) {
        boolean sure = armed(action);
        armed = sure ? "" : action;
        armedUntil = System.currentTimeMillis() + 2500;
        return sure;
    }

    void actionButton(GuiGraphicsExtractor c, int x, int y, int w, int h, String label, Runnable click) {
        boolean hov = hover(x, y, w, h);
        float over = highlight(label, hov);
        card(c, x, y, w, h, ROW_RADIUS, Colors.lerp(card, pressed && hov ? cardSelected : cardHover, over),
            Colors.lerp(border, borderSelected, over));
        text(c, label, x + (w - tw(label)) / 2, y + (h - 8) / 2, TEXT);
        hit(x, y, w, h, click);
    }

    private void drawFriends(GuiGraphicsExtractor c, int x, int y, int w, int h) {
        int top = drawerFrame(c, x, y, w, h, "Friends", "Shift + middle click adds or removes", null);
        int px = x + 10, pw = w - 20;
        int ch = 69;
        float over = highlight(Icons.USER_ADD, hover(px, top, pw, 36));
        card(c, px, top, pw, ch, PANEL_RADIUS, card, Colors.lerp(border, borderSelected, over));
        card(c, px + 8, top + 8, 24, 24, 7, Colors.lerp(surface(0xFF2B2C2F), surface(0xFF404145), over), borderSelected);
        UiAtlas.sprite(c, Icons.USER_ADD.ordinal(), px + 13, top + 13, 14, TEXT_SOFT);
        text(c, "Add new friend", px + 40, top + 10, TEXT);
        textScaled(c, status.isEmpty() ? "Type a name and press Enter" : status, px + 40, top + 22,
            status.isEmpty() ? TEXT_DIM : 0xFFFFBAA8, 0.8f);
        hit(px, top, pw, 36, () -> startEdit(Field.FRIEND));
        int fy = top + 41, fh = 21;
        field(c, Field.FRIEND, px + 6, fy, pw - 12, fh, 8, 24, friendInput, "Player name");
        Icons.draw(c, Icons.ENTER, px + pw - 22, fy + 6, hover(px + pw - 28, fy, 22, fh) ? TEXT : TEXT_DIM);
        hit(px + pw - 28, fy, 22, fh, this::submitFriend);

        int ly = rowToggle(c, px + 2, top + ch + 4, pw - 4, "Use Friends", Friends.USE, Friends.USE.on(),
            () -> { Friends.USE.toggle(); ConfigManager.save(); }) + 6;
        beginScroll(c, x, ly, w, y + h - 6);
        drawerScroll = Math.min(drawerScroll, Math.max(0, Friends.ALL.size() * 34 + 6 - (dY2 - ly)));
        int cy = ly - (int) drawerScroll, start = cy;
        if (Friends.ALL.isEmpty()) {
            textScaled(c, "No friends yet", px + 4, cy + 4, TEXT_FAINT, 0.9f);
            cy += 16;
        }
        for (Friends.Friend f : List.copyOf(Friends.ALL)) {
            String n = f.name;
            card(c, px, cy, pw, 30, ROW_RADIUS, card, border);
            // Keep the initial visible while the head loads.
            if (!HeadCache.draw(c, n, px + 6, cy + 5, 20)) {
                rr(c, px + 6, cy + 5, 20, 20, 5, surface(0xFF393B3D));
                String ini = n.substring(0, 1).toUpperCase(Locale.ROOT);
                text(c, ini, px + 6 + (20 - tw(ini)) / 2, cy + 11, TEXT);
            }
            int rx = px + pw - 24, sx = rx - SWITCH_W - 7, nx = px + 33, nw = sx - nx - 5;
            boolean spared = f.on && Friends.USE.on();
            if (focus == f) field(c, f, nx - 4, cy + 5, nw + 4, 20, 5, 5, f.alias, "Nickname");
            else {
                boolean named = !f.alias.isEmpty(), hot = hover(nx, cy, nw, 30);
                text(c, trim(named ? f.alias : n, nw), nx, cy + 6, spared ? TEXT : TEXT_DIM);
                textScaled(c, trim(hot ? "Click to set nickname" : named ? n : "No nickname", (int) (nw / 0.8f)), nx, cy + 18, hot ? TEXT_SOFT : TEXT_FAINT, 0.8f);
                hit(nx, cy, nw, 30, () -> startEdit(f));
            }
            toggleSwitch(c, sx, cy + 11, f, f.on);
            hit(sx - 3, cy + 5, SWITCH_W + 6, 20, () -> { clickSound(); f.on = !f.on; ConfigManager.save(); });
            boolean hov = hover(rx, cy + 6, 18, 18);
            card(c, rx, cy + 6, 18, 18, 5, hov ? cardHover : card, border);
            text(c, "x", rx + 6, cy + 11, hov ? 0xFFFFFFFF : TEXT_DIM);
            hit(rx, cy + 6, 18, 18, () -> { cancelEdit(); Friends.removeAndSave(n); status = ""; });
            cy += 34;
        }
        endScroll(c, x, w, cy - start + 6);
    }

    private void submitFriend() {
        String error = Friends.addAndSave(friendInput);
        status = error == null ? "" : error;
        if (error == null) {
            friendInput = "";
            drawerScroll = drawerMax + 34;
        }
    }

    // ---- setting rows

    int description(GuiGraphicsExtractor c, String message, int x, int y, int w) {
        float scale = 0.84f;
        while (!message.isEmpty()) {
            int end = message.length();
            while (tws(message.substring(0, end), scale) > w && end > 0) {
                int space = message.lastIndexOf(' ', end - 1);
                end = space > 0 ? space : message.offsetByCodePoints(end, -1);
            }
            if (end == 0) break;
            textScaled(c, message.substring(0, end), x, y, TEXT_DIM, scale);
            y += 10;
            message = message.substring(end).stripLeading();
        }
        return y;
    }

    int rowToggle(GuiGraphicsExtractor c, int x, int y, int w, String label, Object key, boolean on, Runnable click) {
        boolean hot = hover(x, y, w, 22);
        float over = highlight(key, hot);
        if (over > 0) rr(c, x - 4, y, w + 8, 21, 5, Colors.alpha(TEXT, Math.round((hot && pressed ? 34 : 17) * over)));
        text(c, trim(label, w - 28), x, y + 6, hot || on ? TEXT : TEXT_SOFT);
        toggleSwitch(c, x + w - SWITCH_W, y + 6, key, on);
        hit(x, y, w, 22, () -> { clickSound(); click.run(); });
        return y + 22;
    }

    int rowBind(GuiGraphicsExtractor c, int x, int y, int w, String label, KeybindSetting k) {
        boolean binding = listening == k;
        String v = binding ? Lang.tr("Press a key...") : k.get() < 0 ? Lang.tr("None") : trim(k.keyName(), w - tw(label) - 12);
        boolean hot = hover(x, y, w, 22);
        float over = highlight(k, hot || binding);
        if (over > 0) rr(c, x - 4, y, w + 8, 21, 5, Colors.alpha(TEXT, Math.round((binding ? 36 : 17) * over)));
        text(c, trim(label, w - tw(v) - 8), x, y + 6, TEXT_SOFT);
        text(c, v, x + w - tw(v), y + 6, binding || hot ? TEXT : TEXT_DIM);
        hit(x, y, w, 22, () -> listening = k, () -> bindTo(k, -1), null);
        return y + 22;
    }

    private void bindTo(KeybindSetting k, int key) {
        k.set(key);
        listening = null;
        ConfigManager.save();
    }

    int drawSettingRows(GuiGraphicsExtractor c, int x, int y, int w, List<Setting<?>> list) {
        boolean show = page == null;
        for (Setting<?> s : list) {
            if (s instanceof HeaderSetting hs) {
                if (page != null) show = hs == page;
                else if (hs.isVisible()) {
                    textScaled(c, Lang.tr(hs.name), x + 1, y + 6, TEXT_FAINT, 0.9f);
                    y += 18;
                }
                continue;
            }
            if (!show || !s.isVisible()) continue;
            int top = y;
            if (s instanceof BoolSetting bs) {
                y = rowToggle(c, x, y, w, Lang.tr(bs.displayName), bs, bs.on(), bs::toggle);
            } else if (s instanceof NumberSetting ns) {
                y = rowSlider(c, x, y, w, ns);
            } else if (s instanceof RangeSetting rs) {
                y = rowRange(c, x, y, w, rs);
            } else if (s instanceof ModeSetting ms) {
                y = rowMode(c, x, y, w, ms);
            } else if (s instanceof KeybindSetting ks) {
                y = rowBind(c, x, y, w, Lang.tr(ks.displayName), ks);
            } else if (s instanceof TextSetting ts) {
                y = rowText(c, x, y, w, ts);
            } else if (s instanceof ItemListSetting items) {
                actionButton(c, x, y + 2, w, 20, Lang.tr(items.name) + "  ·  " + items.get().size() + " " + Lang.tr("selected"),
                    () -> Minecraft.getInstance().gui.setScreen(new ItemPickerScreen(this, items)));
                y += 26;
            } else if (s instanceof ColorSetting cs) {
                y = rowColor(c, x, y, w, cs);
            }
            if (GuiSettings.SHOW_DESC.on() && !s.description.isEmpty() && hover(x, top, w, y - top)) hint = Lang.tr(s.description);
        }
        return y;
    }

    private static final int OPTION_H = 20;

    int menuAccent() {
        int color = accent();
        return Colors.lerp(color, TEXT, 0.46f);
    }

    int rowMode(GuiGraphicsExtractor c, int x, int y, int w, ModeSetting ms) {
        int bw = Math.clamp(w - tw(Lang.tr(ms.displayName)) - 8, 76, 94), left = x + w - bw;
        boolean open = dropdown == ms, hot = hover(x, y, w, 24);
        int tint = menuAccent();
        text(c, trim(Lang.tr(ms.displayName), w - bw - 6), x, y + 7, hot || open ? TEXT : TEXT_SOFT);
        float over = highlight(ms, hot || open);
        card(c, left, y + 2, bw, 20, 6, Colors.lerp(combo, comboHot, over),
            open ? tint : Colors.lerp(comboEdge, surface(0xFF828386), over));
        text(c, trim(Lang.tr(ms.get()), bw - 24), left + 7, y + 7, hot || open ? TEXT : TEXT_SOFT);
        Icons.draw(c, open ? Icons.UP : Icons.DOWN, x + w - 15, y + 7, open ? tint : hot ? TEXT : TEXT_DIM);
        hit(x, y, w, 24, () -> { dropdown = ms; menuCursor = -1; });
        if (open && y < clipY2 && y + 24 > clipY1) {
            menuX = left;
            menuW = bw;
            int height = ms.modes.length * OPTION_H + 6;
            menuY = y + 26 + height <= dY2 ? y + 26 : y - height - 2;
        }
        return y + 24;
    }

    private int optionAt(double x, double y) {
        if (x < menuX || x >= menuX + menuW || y < menuY + 3) return -1;
        int i = (int) (y - menuY - 3) / OPTION_H;
        return i < dropdown.modes.length ? i : -1;
    }

    private void drawDropdown(GuiGraphicsExtractor c) {
        int h = dropdown.modes.length * OPTION_H + 6, tint = menuAccent();
        int hot = menuCursor >= 0 ? menuCursor : optionAt(mouseX, mouseY);
        rr(c, menuX - 3, menuY, menuW + 6, h + 6, 9, 0x4D000000);
        rr(c, menuX - 1, menuY, menuW + 2, h + 3, 7, 0x88000000);
        card(c, menuX, menuY, menuW, h, 6, list, Colors.lerp(list, tint, 0.4f));
        for (int i = 0; i < dropdown.modes.length; i++) {
            int y = menuY + 3 + i * OPTION_H;
            String value = dropdown.modes[i];
            boolean checked = dropdown.is(value);
            if (hot == i || checked) rr(c, menuX + 3, y, menuW - 6, OPTION_H, 3, Colors.alpha(tint, hot == i ? 51 : 26));
            if (checked) {
                rr(c, menuX + 7, y + 5, 10, 10, 2, tint);
                UiAtlas.sprite(c, Icons.CHECK.ordinal(), menuX + 7, y + 5, 10, 0xFF08090A);
            }
            text(c, trim(Lang.tr(value), menuW - 29), menuX + 22, y + 5, hot == i || checked ? TEXT : TEXT_SOFT);
        }
    }

    private void closeDropdown(int choice) {
        if (choice >= 0 && choice != dropdown.index()) {
            dropdown.set(dropdown.modes[choice]);
            ConfigManager.save();
        }
        dropdown = null;
    }

    void sliderValue(GuiGraphicsExtractor c, int x, int y, int w, String name, String value, Setting<?> key) {
        int bw = Math.max(key instanceof RangeSetting ? 76 : 48, tw(value) + 12);
        text(c, trim(name, w - bw - 6), x, y + 4, TEXT_SOFT);
        field(c, key, x + w - bw, y, bw, 15, 6, 4, value, "");
    }

    void applyChannel(NumberSetting number) {
        if (palette == null) return;
        int index = channels.indexOf(number);
        if (index == 4) palette.rainbowSpeed = number.dbl();
        else if (index >= 0) {
            palette.setChannel(index, number.intValue());
            if (index != 3) palette.rainbow = false;
        }
    }

    int rowSlider(GuiGraphicsExtractor c, int x, int y, int w, NumberSetting number) {
        sliderValue(c, x, y, w, Lang.tr(number.displayName), number.display(), number);
        int ty = y + 20;
        int knob = x + (int) Math.round((w - 6) * Math.clamp(number.progress(), 0, 1));
        rr(c, x, ty, w, 2, 1, track);
        rr(c, x, ty, knob - x + 3, 2, 1, accent());
        float over = highlight(number, hover(x, y + 15, w, 12));
        if (over > 0) rr(c, knob - 3, ty - 5, 12, 12, 6, Colors.alpha(accent(), Math.round(over * 55)));
        rr(c, knob, ty - 2, 6, 6, 3, accent());
        hit(x, y + 15, w, 12, () -> {}, null, mx -> {
            number.setProgress((mx - x - 3) / (w - 6));
            applyChannel(number);
        });
        return y + 29;
    }

    int rowRange(GuiGraphicsExtractor c, int x, int y, int w, RangeSetting rs) {
        sliderValue(c, x, y, w, Lang.tr(rs.displayName), rs.display(), rs);
        int ty = y + 20;
        int low = x + (int) Math.round((w - 6) * rs.progress(rs.get().low()));
        int high = x + (int) Math.round((w - 6) * rs.progress(rs.get().high()));
        rr(c, x, ty, w, 2, 1, track);
        rr(c, low + 3, ty, Math.max(2, high - low), 2, 1, accent());
        float over = highlight(rs, hover(x, y + 15, w, 12));
        int nearest = mouseX < (low + high) / 2 + 3 ? low : high;
        if (over > 0) rr(c, nearest - 3, ty - 5, 12, 12, 6, Colors.alpha(accent(), Math.round(over * 55)));
        rr(c, low, ty - 2, 6, 6, 3, accent());
        rr(c, high, ty - 2, 6, 6, 3, accent());
        hit(x, y + 15, w, 12, () -> {}, null, mx -> {
            int v = rs.at(Math.clamp((mx - x - 3) / (w - 6), 0.0, 1.0));
            if (dragAnchor == null) dragAnchor = rs.farEnd(v);
            rs.setEnds(v, dragAnchor);
        });
        return y + 29;
    }

    int rowText(GuiGraphicsExtractor c, int x, int y, int w, TextSetting ts) {
        text(c, Lang.tr(ts.displayName), x, y + 3, TEXT_SOFT);
        if (focus == ts) {
            String length = edit.value().length() + " / " + ts.maxLength;
            textScaled(c, length, x + w - tws(length, 0.78f), y + 4, TEXT_DIM, 0.78f);
        }
        field(c, ts, x, y + 14, w, 20, 7, 22, ts.get(), Lang.tr(ts.description));
        if (!(focus == ts ? edit.value() : ts.get()).isEmpty()) clearButton(c, x + w - 19, y + 16, ts);
        return y + 38;
    }

    private static final int[] PRESETS = {
        0xFFFF4D4D, 0xFFFF9F1C, 0xFFFFD93D, 0xFF4DFF88, 0xFF35E0E0, 0xFF4D9DFF, 0xFFA066FF, 0xFFFF66D9, 0xFFFFFFFF, 0xFF8A8D94
    };

    int rowColor(GuiGraphicsExtractor c, int x, int y, int w, ColorSetting cs) {
        boolean hot = hover(x, y, w, 22);
        text(c, trim(Lang.tr(cs.displayName), w - 102), x, y + 7, hot ? TEXT : TEXT_SOFT);
        hit(x, y, w, 22, () -> { palette = cs; resetUntil = 0; });
        field(c, cs, x + w - 96, y + 2, 64, 18, 6, 3, cs.hex(), "#RRGGBB");
        card(c, x + w - 28, y + 3, 28, 16, 5, 0xFF000000 | cs.rgb(), hot ? TEXT : 0x55FFFFFF);
        if (cs.a < 255) rr(c, x + w - 26, y + 17, Math.round(24 * cs.a / 255f), 2, 1, TEXT);
        return y + 23;
    }

    private final float[] hsv = new float[3];
    private ColorSetting pickedColour;
    private int pickedRgb;

    private void pick(ColorSetting cs) {
        pickedRgb = java.awt.Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xffffff;
        cs.rainbow = false;
        cs.setArgb(cs.a << 24 | pickedRgb);
    }

    private void drawPalette(GuiGraphicsExtractor c, int x, int y, int w, int h, ColorSetting cs) {
        int top = drawerFrame(c, x, y, w, h, Lang.tr(cs.displayName), Lang.tr("Color editor"), () -> {
            cs.reset();
            if (themeColour(cs)) saveTheme();
        });
        int px = x + 12, pw = w - 24;
        int rgb = cs.r << 16 | cs.g << 8 | cs.b;
        if (pickedColour != cs || pickedRgb != rgb) {
            float hue = hsv[0];
            java.awt.Color.RGBtoHSB(cs.r, cs.g, cs.b, hsv);
            if (hsv[1] == 0 && pickedColour == cs) hsv[0] = hue;
            pickedColour = cs;
            pickedRgb = rgb;
        }
        int height = Math.clamp(h - 47 - 143 - (cs.rainbow ? 29 : 0), 48, 146);
        int bar = top + height + 7;
        for (int i = 0; i < pw; i++) {
            float f = i / (pw - 1f);
            UiAtlas.gradient(c, px + i, top, px + i + 1, top + height,
                java.awt.Color.HSBtoRGB(hsv[0], f, 1), 0xFF000000);
            UiAtlas.fill(c, px + i, bar, px + i + 1, bar + 7, java.awt.Color.HSBtoRGB(f, 1, 1));
        }
        int sx = px + Math.round(hsv[1] * (pw - 1)), sy = top + Math.round((1 - hsv[2]) * (height - 1));
        rr(c, sx - 5, sy - 5, 10, 10, 5, 0x88000000);
        rr(c, sx - 4, sy - 4, 8, 8, 4, 0xFFFFFFFF);
        rr(c, sx - 3, sy - 3, 6, 6, 3, 0xFF000000 | rgb);
        int hx = px + Math.round(hsv[0] * (pw - 1));
        rr(c, hx - 3, bar - 3, 6, 13, 2, 0x80000000);
        rr(c, hx - 2, bar - 2, 4, 11, 1, 0xFFFFFFFF);
        hit(px, top, pw, height, () -> {}, null, mx -> {
            hsv[1] = Math.clamp((float) (mx - px) / (pw - 1), 0, 1);
            hsv[2] = 1 - Math.clamp((mouseY - top) / (height - 1f), 0, 1);
            pick(cs);
        });
        hit(px - 2, bar - 3, pw + 4, 13, () -> {}, null, mx -> {
            hsv[0] = Math.clamp((float) (mx - px) / (pw - 1), 0, 1);
            pick(cs);
        });
        int cy = bar + 15;
        actionButton(c, px, cy, 43, 20, "< Back", () -> { palette = null; resetUntil = 0; });
        field(c, cs, px + 48, cy, pw - 79, 20, 6, 4, cs.hexA(), "#RRGGBB");
        card(c, px + pw - 26, cy, 26, 20, 5, 0xFF000000 | cs.rgb(), borderSelected);
        cy += 25;
        for (int i = 0; i < PRESETS.length; i++) {
            int left = px + i * (pw + 3) / PRESETS.length;
            int sw = px + (i + 1) * (pw + 3) / PRESETS.length - 3 - left;
            int col = PRESETS[i];
            card(c, left, cy, sw, 12, 4, col, hover(left, cy, sw, 12) ? TEXT : 0x44FFFFFF);
            hit(left, cy, sw, 12, () -> { cs.setArgb(Colors.alpha(col, cs.a)); cs.rainbow = false; if (themeColour(cs)) saveTheme(); });
        }
        cy += 17;
        for (int i = 0; i < 4; i++) {
            int left = px + i * (pw + 4) / 4, width = (pw + 4) / 4 - 4;
            NumberSetting channel = channels.get(i);
            channel.set((double) cs.channel(i));
            textScaled(c, "RGBA".substring(i, i + 1), left, cy + 6, TEXT_DIM, 0.8f);
            field(c, channel, left + 8, cy, width - 8, 18, 4, 2, channel.digits(), "");
            rr(c, left, cy + 22, width, 2, 1, track);
            int knob = (int) Math.round((width - 5) * channel.progress());
            rr(c, left, cy + 22, knob + 2, 2, 1, accent());
            rr(c, left + knob, cy + 20, 5, 6, 2, TEXT);
            hit(left, cy + 18, width, 12, () -> {}, null, mx -> {
                channel.setProgress((mx - left - 2) / (width - 5));
                applyChannel(channel);
            });
        }
        cy = rowToggle(c, px, cy + 31, pw, "Rainbow", cs, cs.rainbow, () -> {
            cs.rainbow = !cs.rainbow;
            if (themeColour(cs)) saveTheme();
        });
        if (cs.rainbow) {
            var speed = channels.get(4);
            speed.set(cs.rainbowSpeed);
            rowSlider(c, px, cy, pw, speed);
        }
    }

    void field(GuiGraphicsExtractor c, Object key, int x, int y, int w, int h, int left, int right,
                       String value, String hint) {
        if (y + h <= clipY1 || y >= clipY2) return;
        boolean active = key == focus, hot = hover(x, y, w, h);
        boolean numeric = key instanceof NumberSetting || key instanceof RangeSetting;
        float over = numeric ? 0 : highlight(key, hot || active);
        int edge = active ? invalid ? 0xFFF3838F : 0xCFFFFFFF : Colors.lerp(0x21FFFFFF, 0x56FFFFFF, over);
        int radius = key instanceof Field ? h / 2 : 6;
        if (active || !numeric) card(c, x, y, w, h, radius, active ? input : Colors.lerp(inputIdle, inputHot, over), edge);
        else if (hot) rr(c, x, y, w, h, 4, 0x1BFFFFFF);
        int tx = x + left, ty = y + (h - 8) / 2, space = w - left - right;
        if (active) edit.draw(c, font, tx, ty, space, hint, TEXT);
        else if (numeric) text(c, value, x + w - tw(value), ty, hot ? TEXT : TEXT_DIM);
        else text(c, trim(value.isEmpty() ? hint : value, space), tx, ty, value.isEmpty() ? TEXT_DIM : TEXT);
        hits.add(new Hit(x, Math.max(y, clipY1), x + w, Math.min(y + h, clipY2), null, null, null, key, tx));
    }

    void clearButton(GuiGraphicsExtractor c, int x, int y, Object key) {
        if (hover(x, y, 16, 16)) rr(c, x, y, 16, 16, 5, 0x23FFFFFF);
        text(c, "×", x + 4, y + 4, TEXT_DIM);
        hit(x, y, 16, 16, () -> clearField(key));
    }

    private void clearField(Object key) {
        startEdit(key);
        edit.input.selectAll();
        edit.input.insertText("");
        edited();
    }

    private void startEdit(Object key) {
        if (focus == key) return;
        finishEdit(false);
        focus = key;
        invalid = false;
        edit = switch (key) {
            case Field f when f == Field.SEARCH -> new MenuEdit(search, 64, s -> true);
            case Field f when f == Field.KEYS || f == Field.ROLES -> new MenuEdit(f == Field.KEYS ? keyFilter : roleFilter, 48, v -> true);
            case Field f when f == Field.PROFILE -> new MenuEdit(profileInput, 20, s -> s.matches("[A-Za-z0-9 _.-]*"));
            case Field f when f == Field.ABOUT -> new MenuEdit(aboutInput, 50, s -> s.indexOf('\u00A7') < 0);
            case Field f when f == Field.CONFIGS -> new MenuEdit(configFilter, 48, s -> true);
            case Field f -> new MenuEdit(friendInput, 16, s -> s.matches("[A-Za-z0-9_]*"));
            case Friends.Friend f -> new MenuEdit(f.alias, Friends.MAX_ALIAS, s -> s.indexOf('\u00A7') < 0);
            case NumberSetting n -> new MenuEdit(n.digits(), 14, s -> s.matches("[-0-9.,]*"));
            case RangeSetting r -> new MenuEdit(r.get().low() + "-" + r.get().high(), 19, s -> s.matches("[0-9-]*"));
            case ColorSetting cs -> new MenuEdit(palette == cs ? cs.hexA() : cs.hex(), 9, s -> s.matches("#?[A-Fa-f0-9]{0,8}"));
            case TextSetting t -> new MenuEdit(t.get(), t.maxLength, s -> true);
            default -> throw new IllegalArgumentException("Unsupported field");
        };
    }

    private void edited() {
        invalid = false;
        if (focus == Field.SEARCH) {
            if (drawer == Drawer.COSMETICS) setDrawer(Drawer.MODULE); // it has no room for the results
            filter(edit.value());
        }
        if (focus == Field.KEYS) { keyFilter = edit.value(); drawerScroll = 0; }
        if (focus == Field.ROLES) { roleFilter = edit.value(); drawerScroll = 0; }
        if (focus instanceof ColorSetting cs && (themeColour(cs) || palette == cs)
            && edit.value().matches("#?[0-9a-fA-F]{6}([0-9a-fA-F]{2})?") && cs.setHex(edit.value())) cs.rainbow = false;
        if (focus == Field.FRIEND) { friendInput = edit.value(); status = ""; }
        if (focus == Field.PROFILE) { profileInput = edit.value(); status = ""; }
        if (focus == Field.ABOUT) { aboutInput = edit.value(); status = ""; }
        if (focus == Field.CONFIGS) { configFilter = edit.value(); drawerScroll = 0; }
    }

    /** Enter keeps an invalid draft visible. Clicking away leaves the last valid setting intact. */
    boolean finishEdit(boolean keepInvalid) {
        if (focus == null) return true;
        String value = edit.value().strip();
        boolean valid = switch (focus) {
            case NumberSetting n -> {
                if (!n.parse(value)) yield false;
                applyChannel(n);
                yield true;
            }
            case RangeSetting r -> r.parse(value);
            case ColorSetting cs -> {
                if (value.equals(palette == cs ? cs.hexA() : cs.hex())) yield true;
                if (!cs.setHex(value)) yield false;
                cs.rainbow = false;
                yield true;
            }
            case TextSetting t -> {
                Disguise d = Disguise.get(); // a new name or skin is worn at once, like a cape
                if ((t == d.alias || t == d.skin) && !value.isEmpty() && !value.equals(t.get()) && !d.isEnabled()) d.toggle();
                t.set(value);
                yield true;
            }
            case Friends.Friend f -> { Friends.aliasAndSave(f, value); yield true; }
            default -> true;
        };
        if (!valid && keepInvalid) { invalid = true; return false; }
        if (valid && (themeColour(focus) || themeColour(palette) && focus instanceof NumberSetting)) saveTheme();
        else if (valid && focus instanceof Setting<?>) ConfigManager.save();
        cancelEdit();
        return true;
    }

    private void cancelEdit() {
        focus = null;
        edit = null;
        invalid = false;
        activeDrag = null;
    }

    private void nextField(int step) {
        int current = step > 0 ? -1 : 0;
        if (focus != null) {
            for (int i = 0; i < hits.size(); i++) if (hits.get(i).field == focus) current = i;
        }
        if (!finishEdit(true)) return;
        for (int i = 1; i <= hits.size(); i++) {
            Hit hit = hits.get(Math.floorMod(current + step * i, hits.size()));
            if (hit.field == null) continue;
            startEdit(hit.field);
            edit.input.selectAll();
            break;
        }
    }

    // ------------------------------------------------------------------ input

    void clickSound() { playSound(CLICK); }

    /** A sound of the menu, at the volume of Click Sound. */
    public static void playSound(SoundEvent sound) {
        float volume = GuiSettings.CLICK_SOUND.flt() / 100;
        if (volume > 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1, volume));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double mx = click.x() / uiScale, my = click.y() / uiScale;
        int button = click.button();
        if (dropdown != null) {
            closeDropdown(button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? optionAt(mx, my) : -1);
            return true;
        }
        if (listening != null) {
            // left and right click stay free for the game; here they cancel, and a right click also clears
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) bindTo(listening, button == GLFW.GLFW_MOUSE_BUTTON_RIGHT ? -1 : button);
            listening = null;
            return true;
        }
        mouseX = (int) mx; mouseY = (int) my;
        pressed = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.contains(mx, my)) continue;
            if (h.field != null) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    boolean fresh = focus != h.field;
                    startEdit(h.field);
                    if (doubled || fresh && (h.field instanceof NumberSetting || h.field instanceof RangeSetting || h.field instanceof ColorSetting))
                        edit.input.selectAll();
                    else edit.point(font, mx - h.textX, !fresh && click.hasShiftDown());
                    activeDrag = h;
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && (h.field instanceof TextSetting || h.field instanceof Field)) {
                    clearField(h.field);
                }
                return true;
            }
            finishEdit(false);
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                h.click.run();
                if (h.drag != null) { activeDrag = h; h.drag.accept(mx); }
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && h.rightClick != null) h.rightClick.run();
            return true;
        }
        finishEdit(false);
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
        if (rotating != null) {
            rotating.rotatePreview(click, dx / uiScale, dy / uiScale);
            return true;
        }
        if (activeDrag == null) return super.mouseDragged(click, dx, dy);
        double mx = click.x() / uiScale;
        mouseY = (int) (click.y() / uiScale);
        if (activeDrag.field != null) edit.point(font, mx - activeDrag.textX, true);
        else activeDrag.drag.accept(mx);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        pressed = false;
        if (rotating != null) { rotating = null; return true; }
        if (activeDrag == null) return super.mouseReleased(click);
        if (activeDrag.drag != null && !scrolling) {
            if (themeColour(palette)) saveTheme();
            else ConfigManager.save();
        }
        activeDrag = null;
        scrolling = false;
        dragAnchor = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (dropdown != null) { dropdown = null; return true; }
        mx /= uiScale; my /= uiScale;
        if (activeDrag != null || rotating != null) return true;
        double delta = -vAmount * 22;
        if (mx >= dX1 && mx < dX2) {
            if (palette == null && my >= dY1 && my <= dY2 && drawerMax > 0) {
                if (focus instanceof Setting<?>) finishEdit(false);
                drawerScroll = Math.clamp(drawerScroll + delta, 0, drawerMax);
            }
        } else if (mx >= listX && mx < dX1 && my >= listY && my <= listBottom)
            listScroll = Math.clamp(listScroll + delta, 0, listMax);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        int key = input.key();
        if (listening != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) bindTo(listening, -1);
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) listening = null;
            else if (key > GLFW.GLFW_MOUSE_BUTTON_LAST) bindTo(listening, key);
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && input.hasControlDown()) {
            dropdown = null;
            startEdit(Field.SEARCH);
            edit.input.selectAll();
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            dropdown = null;
            nextField(input.hasShiftDown() ? -1 : 1);
            return true;
        }
        if (dropdown != null) {
            if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
                int current = menuCursor < 0 ? dropdown.index() : menuCursor;
                menuCursor = Math.floorMod(current + (key == GLFW.GLFW_KEY_UP ? -1 : 1), dropdown.modes.length);
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE) {
                closeDropdown(menuCursor);
            } else if (key == GLFW.GLFW_KEY_ESCAPE) dropdown = null;
            return true;
        }
        // The search has the focus from the start, so the keys that close the menu must not need a second press.
        boolean unused = focus == Field.SEARCH && search.isEmpty() && palette == null
            && (key == GLFW.GLFW_KEY_ESCAPE || PitufosClient.openGuiKey.matches(input) && GLFW.glfwGetKeyName(key, 0) == null);
        if (focus != null && !unused) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (focus == Field.SEARCH) filter("");
                cancelEdit();
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                Object target = focus;
                if (!finishEdit(true)) return true;
                if (target == Field.FRIEND) {
                    submitFriend();
                    startEdit(Field.FRIEND);
                } else if (target == Field.PROFILE || target == Field.ABOUT) {
                    createConfig();
                } else if (target == Field.SEARCH && !search.isBlank() && !results.isEmpty()) {
                    selectModule(results.getFirst());
                    listScroll = 0;
                }
            } else {
                String old = edit.value();
                edit.input.keyPressed(input);
                if (!old.equals(edit.value())) edited();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && palette != null) { palette = null; resetUntil = 0; return true; }
        if (key == GLFW.GLFW_KEY_ESCAPE && !search.isEmpty()) { filter(""); return true; }
        if (key == GLFW.GLFW_KEY_ESCAPE || PitufosClient.openGuiKey.matches(input)) { onClose(); return true; }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharacterEvent input) {
        if (edit == null) return super.charTyped(input);
        String old = edit.value();
        edit.input.charTyped(input);
        if (!old.equals(edit.value())) edited();
        return true;
    }
}
