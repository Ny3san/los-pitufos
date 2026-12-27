package dev.pitufos.client.gui;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.ConfigManager;
import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.config.Lang;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.HeaderSetting;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.lwjgl.glfw.GLFW;

/**
 * Pitufos v2: a flower with one petal per category. A petal fades its modules in, and the
 * settings of a module open in a card next to them. The head in the middle and the buttons below open a window drawn by
 * the drawers of {@link ClickGuiScreen}. Modules, settings and input are the same in both menus.
 */
final class PitufosV2Screen extends ClickGuiScreen {
    private static final int LIST_X = 15, LIST_W = 146, LIST_Y = 78, ROW = 24, STEP = 29, SECTION = 15;
    private static final int CARD_X = LIST_X + LIST_W + 12, CARD_W = 214, CARD_Y = 54;
    /** Clockwise from the top, like {@link UiAtlas#LARGE_ICONS}. */
    private static final List<Category> PETALS = List.of(Category.MOVEMENT, Category.MISC, Category.COMBAT, Category.DRDONUT, Category.VISUAL);
    private static final float REACH = 150, SLICE = (float) (2 * Math.PI / PETALS.size());
    private static final int PINK = 0xFFFF3FA4;
    private static final Drawer[] WINDOWS = {Drawer.SETTINGS, Drawer.CONFIGS, Drawer.FRIENDS, Drawer.KEYBINDS};
    private static final String[] WINDOW_NAMES = {"Settings", "Configs", "Friends", "Keybinds"};
    private static final Icons[] WINDOW_ICONS = {Icons.SETTINGS, Icons.CONFIGS, Icons.FRIENDS, Icons.KEYBINDS};

    private final Map<Category, List<Module>> byCategory = new EnumMap<>(Category.class);
    /** The category whose modules are listed. */
    private Category shown;
    private Module opened;
    private float listIn, cardIn, windowIn, cardH;
    private float centerX, centerY, turn;
    /** Size of the flower: it takes the same share of every screen. */
    private float bloom = 1;
    private float cardAge, age, turnFrom, arc, turnAge, listAge;
    private static final float PANEL = 0.8f;
    private Module oldCard;
    private float oldHeight;
    private double oldScroll;
    private int oldBody;
    private HeaderSetting oldPage;

    // Freeze the visible mix on another click, including rows still arriving.
    private record Tail(Category category, double scroll, float age, float opacity, float shift) {}
    private final List<Tail> tails = new ArrayList<>();
    private boolean swapping;

    // Ease both ends of the opacity ramp. Quint alone loses 76% in the first quarter.
    private float blend(float seconds) {
        float t = Math.clamp(seconds / PANEL, 0, 1);
        return still ? 1 : t * t * (3 - 2 * t);
    }

    private float out(float t) {
        if (still || t >= 1) return 1;
        float u = 1 - Math.max(0, t);
        return 1 - u * u * u * u * u;
    }

    private final class Fade {
        float from, value, time;
        boolean target;

        float step(boolean on, float seconds) {
            if (target != on) {
                target = on;
                from = value;
                time = 0;
            }
            time += dt;
            return value = from + ((on ? 1 : 0) - from) * out(time / seconds);
        }
    }

    private final Fade listingFade = new Fade(), windowFade = new Fade();
    private final Map<Object, Fade> hoverFades = new HashMap<>(), presses = new HashMap<>();

    @Override float highlight(Object key, boolean hot) {
        return hoverFades.computeIfAbsent(key, k -> new Fade()).step(hot, 0.3f);
    }

    private float press(Object key, boolean hot) {
        return still ? 1 : 1 - 0.02f * presses.computeIfAbsent(key, k -> new Fade()).step(hot && pressed, 0.25f);
    }

    private void transform(GuiGraphicsExtractor c, float x, float y, float dy, float scale) {
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x, y + dy);
        pose.scale(scale, scale);
        pose.translate(-x, -y);
    }

    private float headYaw, headPitch = 0.2f;
    private int body, line, petal, bright, inset, tip, soft;
    /** Where the last menu was closed; the next one opens there. */
    private static Category lastShown;
    private static Module lastOpened;
    private static HeaderSetting lastPage;
    private static double lastList, lastCard;

    PitufosV2Screen() {
        for (Category category : Category.values())
            byCategory.put(category, PitufosClient.modules().all().stream().filter(m -> m.category == category)
                .sorted(Comparator.comparingInt(m -> GROUP_ORDER.indexOf(m.group))).toList());
        shown = lastShown;
        if (shown != null) turnFrom = turn = -PETALS.indexOf(shown) * SLICE;
        opened = lastOpened;
        if (opened != null) selected = opened;
        page = lastPage;
        listScroll = lastList;
        drawerScroll = lastCard;
    }

    @Override public void removed() {
        boolean found = opened != null && (shown != opened.category || global()); // from the search, whose list is gone next time
        lastShown = found ? opened.category : shown;
        lastOpened = opened;
        lastPage = page;
        lastList = found || global() ? 0 : listScroll;
        lastCard = drawerScroll;
        super.removed();
    }

    private long closing;

    @Override public void onClose() {
        if (still) super.onClose();
        else if (closing == 0) closing = System.nanoTime();
    }

    @Override public void tick() {
        super.tick();
        if (closing != 0 && (still || System.nanoTime() - closing >= 400_000_000L)) super.onClose();
    }

    private boolean window() { return drawer != Drawer.MODULE || palette != null && opened == null; }

    @Override void selectModule(Module m) {
        boolean same = opened == m;
        rememberCard();
        setDrawer(Drawer.MODULE);
        selected = m; // the capes are turned with the wheel
        opened = same ? null : m;
        cardAge = 0;
    }

    private void rememberCard() {
        if (opened == null || still || palette != null) return;
        if (oldCard == null || cardAge >= PANEL / 2) {
            oldCard = opened;
            oldScroll = drawerScroll;
            oldPage = page;
            oldBody = bodyH;
        }
        oldHeight = cardH;
        cardAge = 0;
    }

    private void closeCard() {
        rememberCard();
        finishEdit(false);
        setDrawer(Drawer.MODULE);
        opened = null;
    }

    private void closeList() {
        closeCard();
        if (shown != null && !global() && !still) {
            float mix = blend(listAge);
            tails.replaceAll(t -> new Tail(t.category, t.scroll, t.age, t.opacity * (1 - mix), t.shift - 12 * mix));
            tails.removeIf(t -> t.opacity < 0.005f);
            tails.add(new Tail(shown, listScroll, listAge, 1, swapping ? 12 * (1 - mix) : 0));
            listAge = 0;
        }
        shown = null;
        activeOnly = false;
        filter("");
    }

    private void open(int petal) {
        finishEdit(false);
        Category category = PETALS.get(petal);
        boolean same = shown == category && !global();
        closeList();
        shown = same ? null : category;
        if (!same) {
            swapping = !tails.isEmpty();
            turnFrom = turn;
            arc = (float) Math.IEEEremainder(-petal * SLICE - turn, Math.PI * 2);
            turnAge = listAge = 0;
        }
    }

    // ---- look

    /** White, the accent of the classic menu, would leave this one without a colour. */
    @Override int accent() {
        int color = super.accent();
        return color == 0xFFFFFFFF ? PINK : color;
    }

    private void paint() {
        int accent = accent();
        float glass = GuiSettings.TRANSLUCENCY.flt() / 97;
        line = Colors.lerp(accent, 0xFFE6E6EC, 0.74f) & 0xFFFFFF;
        soft = Colors.lerp(accent, 0xFFFFFFFF, 0.42f);
        body = Colors.mulAlpha(Colors.lerp(0xFF382C36, accent, 0.1f) & 0xFFFFFF | 0xDC000000, glass);
        petal = Colors.mulAlpha(Colors.lerp(0xFF6E6470, accent, 0.33f) & 0xFFFFFF | 0x68000000, glass);
        bright = Colors.lerp(0xFF8E7A8C, accent, 0.33f) & 0xFFFFFF | 0x98000000;
        inset = Colors.lerp(0xFF1A151A, accent, 0.06f) & 0xFFFFFF | 0x70000000;
        tip = Colors.lerp(0xFF241C23, accent, 0.08f) & 0xFFFFFF | 0xD8000000;
        card = Colors.alpha(inset, 0x78);
        cardHover = Colors.alpha(bright, 0x78);
        cardSelected = Colors.alpha(bright, 0xB0);
        border = Colors.alpha(line, 0x24);
        borderSelected = Colors.alpha(line, 0x80);
        input = tip | 0xFF000000;
        inputIdle = combo = Colors.alpha(inset, 0xA0);
        inputHot = comboHot = Colors.alpha(tip, 0xD0);
        comboEdge = Colors.alpha(line, 0x48);
        list = tip | 0xFF000000;
        track = Colors.alpha(line, 0x48);
        switchOff = Colors.lerp(0xFF4A4353, accent, 0.18f);
        brightAccent = 1900;
    }

    @Override float scale() {
        float wanted = Math.max(2f / minecraft.getWindow().getGuiScale(), height / 540f);
        return Math.min(wanted, Math.min(width / 730f, height / 400f));
    }

    @Override void background(GuiGraphicsExtractor c) {
        paint();
        boolean window = window(), listing = !window && (shown != null || global());
        age += dt;
        listAge += dt;
        turnAge += dt;
        turn = turnFrom + arc * out(turnAge / 0.6f);
        if (still || listAge >= PANEL) {
            tails.clear();
            swapping = false;
        }
        listIn = listingFade.step(listing, 0.6f);
        cardAge += dt;
        if (still || window || palette != null || cardAge >= PANEL) oldCard = null;
        cardIn = oldCard == null ? out(cardAge / 0.5f) : opened == null ? 1 - blend(cardAge) : 1;
        windowIn = windowFade.step(window, 0.5f);
        float dim = GuiSettings.DIM.flt() / 90 * (0.55f + 0.45f * Math.max(listIn, windowIn));
        UiAtlas.gradient(c, 0, 0, width, height, Colors.mulAlpha(0xA0141430, dim), Colors.mulAlpha(0xC008060E, dim));
        var m = c.pose();
        m.pushMatrix();
        m.scale(uiScale, uiScale);
        backdrop.petals(vw, vh, still ? 0 : dt, Colors.lerp(accent(), 0xFFFFFFFF, 0.6f));
        m.popMatrix();
    }

    private void glow(int x, int y, int w, int h, int radius, float edge, float glow, int fill, int edgeColor) {
        MenuBatch.shape(MenuBatch.RECTANGLE, x + w / 2f, y + h / 2f, w / 2f, h / 2f, 0, edge, glow, radius, fill, edgeColor);
    }

    @Override void panel(GuiGraphicsExtractor c, int x, int y, int w, int h) { glow(x, y, w, h, 12, 1.4f, 13, body, Colors.alpha(line, 0xE0)); }

    // ---- frame

    @Override void drawMenu(GuiGraphicsExtractor c, float ease) {
        float exit = closing == 0 ? 0 : out((System.nanoTime() - closing) / 400_000_000f);
        ease = out(age / 0.52f) * (1 - exit);
        transform(c, vw / 2f, vh / 2f, 10 * (1 - ease), 1 - 0.02f * exit);
        boolean window = window();
        int mx = mouseX, my = mouseY;
        if (window) mouseX = mouseY = -1; // nothing behind the window reacts
        hit(0, 0, vw + 1, vh + 1, () -> {
            if (opened != null) closeCard();
            else closeList();
        });
        listX = 0;
        listY = LIST_Y;
        listBottom = vh - 58;
        dX1 = dX2 = CARD_X - 4;
        MenuBatch.alpha = ease * (1 - windowIn);
        if (MenuBatch.alpha > 0.01f) {
            drawFlower(c, ease);
            drawBar(c);
            if (listIn > 0.01f) drawList(c);
        }
        MenuBatch.alpha = ease;
        String title = PitufosClient.NAME;
        int tw = tws(title, 0.95f) + 38, tx = (vw - tw) / 2;
        glow(tx, 8, tw, 20, 7, 1, 8, petal, Colors.alpha(line, 0xA0));
        UiAtlas.sprite(c, Icons.LOGO.ordinal(), tx + 9, 13, 10, soft);
        textScaled(c, title, tx + 24, 14, TEXT, 0.95f);
        if ((opened != null || oldCard != null) && !window) {
            MenuBatch.alpha = ease * cardIn;
            transform(c, CARD_X + CARD_W / 2f, CARD_Y, 10 * (1 - cardIn), 0.98f + 0.02f * cardIn);
            drawCard(c, CARD_X, CARD_Y);
            c.pose().popMatrix();
        }
        if (window) {
            hits.clear();
            mouseX = mx;
            mouseY = my;
            MenuBatch.alpha = ease * windowIn;
            transform(c, vw / 2f, vh / 2f, 10 * (1 - windowIn), 0.98f + 0.02f * windowIn);
            drawWindow(c);
            c.pose().popMatrix();
        }
        MenuBatch.alpha = ease;
        if (!hint.isEmpty()) {
            String text = trim(hint, (int) ((vw - 40) / 0.85f));
            int w = tws(text, 0.85f) + 16;
            rr(c, 12, vh - 50, w, 15, 5, tip);
            textScaled(c, text, 20, vh - 46, TEXT_SOFT, 0.85f);
        }
        c.pose().popMatrix();
        if (closing != 0) hits.clear();
    }

    // ---- flower

    private int petalAt(double x, double y) {
        double dx = x - centerX, dy = y - centerY, away = Math.hypot(dx, dy) / bloom;
        if (away < 46 || away > REACH) return -1;
        double angle = (Math.atan2(dx, -dy) - turn) / SLICE;
        double nearest = Math.rint(angle);
        return Math.abs(angle - nearest) > 0.45 ? -1 : Math.floorMod((int) nearest, PETALS.size());
    }

    private void drawFlower(GuiGraphicsExtractor c, float ease) {
        bloom = Math.clamp(vh / 450f, 1, 1.25f);
        float reach = REACH * bloom, right = Math.min(vw - reach - 6, Math.max(vw * 0.6f, CARD_X + CARD_W + reach + 8));
        centerX = vw / 2f + (right - vw / 2f) * listIn;
        centerY = vh / 2f - 2;
        int hot = window() || opened != null && mouseX < CARD_X + CARD_W && mouseX >= CARD_X || dropdown != null ? -1 : petalAt(mouseX, mouseY);
        float grown = bloom, shownAlpha = MenuBatch.alpha;
        for (int i = 0; i < PETALS.size(); i++) {
            Icons key = UiAtlas.LARGE_ICONS[i];
            boolean chosen = shown == PETALS.get(i) && !global();
            float on = anim(key, chosen), over = Math.max(on, highlight(key, hot == i)), angle = turn + i * SLICE;
            float late = out((age - i * 0.04f) / 0.48f);
            float size = grown * (0.98f + 0.02f * late) * (1 + 0.045f * over) * press(key, hot == i);
            // the others step back while one is open
            MenuBatch.alpha = shownAlpha * late * (1 - 0.45f * listIn * (1 - over));
            MenuBatch.shape(MenuBatch.PETAL, centerX, centerY, size, size, angle, 1.5f, 13 + 4 * over, 0,
                Colors.lerp(petal, bright, over), Colors.lerp(0xFF000000 | line, 0xFFFFFFFF, 0.75f * on));
            float x = centerX + (float) Math.sin(angle) * 98 * size, y = centerY - (float) Math.cos(angle) * 98 * size;
            // text only takes whole units; moved by the pose it follows the petal without jumps and grows with it
            c.pose().pushMatrix();
            c.pose().translate(x, y);
            c.pose().scale(size / grown, size / grown);
            MenuBatch.sprite(-11, -13, 22, 22, i * UiAtlas.LARGE, UiAtlas.HEIGHT - UiAtlas.LARGE, UiAtlas.LARGE, TEXT);
            String label = PETALS.get(i).label;
            for (int bold = 0; bold < 2; bold++) textScaled(c, label, -tws(label, 0.76f) / 2, 16, TEXT, 0.76f);
            c.pose().popMatrix();
        }
        MenuBatch.alpha = shownAlpha;
        int cx = Math.round(centerX), cy = Math.round(centerY);
        if (!window()) hit(cx - (int) reach, cy - (int) reach, 2 * (int) reach, 2 * (int) reach, () -> {
            int at = petalAt(mouseX, mouseY);
            if (at >= 0) open(at);
            else if (Math.hypot(mouseX - centerX, mouseY - centerY) < 34) {
                closeCard();
                openDrawer(Drawer.SETTINGS);
            } else {
                if (opened != null) closeCard();
                else closeList();
            }
        });
        MenuBatch.shape(MenuBatch.HEXAGON, centerX, centerY - 6, 30 * grown / bloom, 30 * grown / bloom, 0, 1.5f, 11, 0, Colors.lerp(0xFF4A2040, accent(), 0.15f) & 0xFFFFFF | 0xB0000000, 0xFF000000 | line);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) drawHead(c, mc.player.getSkin().body().texturePath(), centerX, centerY - 6, 3.6f * grown / bloom, Math.round(255 * shownAlpha));
        c.pose().pushMatrix();
        c.pose().translate(centerX - cx, centerY - cy);
        String name = trim(NameProtect.censor(mc.getUser().getName()), 78);
        textScaled(c, name, cx - tws(name, 0.8f) / 2, cy + 27, TEXT, 0.8f);
        String state = PitufosClient.modules().activeCount() + " on";
        int w = tws(state, 0.8f) + 12;
        rr(c, cx - w / 2, cy + 36, w, 11, 5, bright | 0xFF000000);
        textScaled(c, state, cx - w / 2 + 6, cy + 39, TEXT, 0.8f);
        c.pose().popMatrix();
    }

    /** Left, right, top and front of a head: texture corner, 3D corner, 3D direction of the texture's x and y, brightness. */
    private static final int[][] HEAD = {
        {0, 8, -1, -1, -1, 0, 0, 1, 0, 1, 0, 190}, {16, 8, 1, -1, 1, 0, 0, -1, 0, 1, 0, 190},
        {8, 0, -1, -1, -1, 1, 0, 0, 0, 0, 1, 235}, {8, 8, -1, -1, 1, 1, 0, 0, 0, 1, 0, 255}};
    private static final int HAIR_LAYERS = 5;

    /** The head of a skin in 3D, looking at the mouse. Its second layer is stacked outwards, so hair and hats have depth. */
    private void drawHead(GuiGraphicsExtractor c, Identifier skin, float x, float y, float size, int alpha) {
        if (!still && mouseX >= 0) {
            headYaw = ease(headYaw, Math.clamp((mouseX - x) / 260f, -0.65f, 0.65f));
            headPitch = ease(headPitch, Math.clamp(0.2f + (mouseY - y) / 420f, 0.05f, 0.45f));
        }
        float sin = (float) Math.sin(headYaw), cos = (float) Math.cos(headYaw), sinP = (float) Math.sin(headPitch), cosP = (float) Math.cos(headPitch);
        MenuBatch.flush(c);
        for (int layer = 0; layer <= HAIR_LAYERS; layer++) {
            boolean hair = layer > 0;
            float pixel = hair ? 1.16f : 1, out = 4 + layer * 0.15f;
            for (int[] f : HEAD) {
                // the axis neither texture direction uses is the one the side faces
                int axis = f[5] + f[8] == 0 ? 0 : f[6] + f[9] == 0 ? 1 : 2;
                float ox = f[2] * (axis == 0 ? out : 4 * pixel), oy = f[3] * (axis == 1 ? out : 4 * pixel), oz = f[4] * (axis == 2 ? out : 4 * pixel);
                float facing = axis == 0 ? -f[2] * sin * cosP : axis == 1 ? sinP : cos * cosP;
                if (facing <= 0.01f) continue;
                int light = f[11] * (hair && layer < HAIR_LAYERS ? 72 : 100) / 100;
                var m = c.pose();
                m.pushMatrix();
                m.mul(new Matrix3x2f(
                    size * pixel * (f[5] * cos + f[7] * sin), size * pixel * (f[6] * cosP + (f[7] * cos - f[5] * sin) * sinP),
                    size * pixel * (f[8] * cos + f[10] * sin), size * pixel * (f[9] * cosP + (f[10] * cos - f[8] * sin) * sinP),
                    x + size * (ox * cos + oz * sin), y + size * (oy * cosP + (oz * cos - ox * sin) * sinP)));
                c.blit(RenderPipelines.GUI_TEXTURED, skin, 0, 0, f[0] + (hair ? 32 : 0), f[1], 8, 8, 8, 8, 64, 64, alpha << 24 | light << 16 | light << 8 | light);
                m.popMatrix();
            }
        }
    }

    /** Search in the middle, windows at the right, help at the left. */
    private void drawBar(GuiGraphicsExtractor c) {
        int w = 176, x = (vw - w) / 2, y = vh - 29;
        field(c, Field.SEARCH, x, y, w, 18, 22, 46, search, "Search modules");
        Icons.draw(c, Icons.SEARCH, x + 7, y + 4, focus == Field.SEARCH ? soft : TEXT_DIM);
        if (search.isEmpty()) textScaled(c, "Ctrl+F", x + w - 36, y + 6, TEXT_FAINT, 0.8f);
        else clearButton(c, x + w - 20, y + 1, Field.SEARCH);

        int right = vw - 12;
        for (int i = WINDOWS.length - 1; i >= 0; i--) {
            Drawer target = WINDOWS[i];
            int bw = tws(WINDOW_NAMES[i], 0.85f) + 16;
            right -= bw;
            float over = highlight(target, hover(right, y + 1, bw, 16));
            transform(c, right + bw / 2f, y + 9, -over, press(target, hover(right, y + 1, bw, 16)));
            rr(c, right, y + 1, bw, 16, 5, Colors.lerp(Colors.alpha(line, 0x30), bright, over));
            textScaled(c, WINDOW_NAMES[i], right + 8, y + 6, TEXT, 0.85f);
            c.pose().popMatrix();
            hit(right, y + 1, bw, 16, () -> { closeCard(); openDrawer(target); });
            right -= 5;
        }
        String help = opened != null ? "Click outside to go back  ·  Esc closes the menu" : shown != null || global() ? "Click to switch  ·  Right-click for settings"
            : GuiSettings.SHOW_PERF.on() ? Minecraft.getInstance().getFps() + " FPS  ·  Click a petal" : "Click a petal";
        textScaled(c, trim(help, (int) ((x - 24) / 0.82f)), 14, y + 6, TEXT_DIM, 0.82f);
    }

    // ---- modules

    private void drawList(GuiGraphicsExtractor c) {
        float base = MenuBatch.alpha;
        boolean global = global();
        float mix = blend(listAge);
        for (int i = 0; i < tails.size(); i++) {
            Tail t = tails.get(i);
            MenuBatch.alpha = base * t.opacity * (1 - mix);
            rows(c, t.category, false, byCategory.get(t.category), t.scroll, t.age, true, t.shift - 12 * mix);
        }
        if (global || shown != null) {
            List<Module> listed = global ? results : byCategory.get(shown);
            MenuBatch.alpha = base * listIn;
            rows(c, shown, global, listed, listScroll, listAge, false, swapping ? 12 * (1 - mix) : 0);
        }
        MenuBatch.alpha = base;
    }

    private void rows(GuiGraphicsExtractor c, Category category, boolean searching, List<Module> listed,
                      double scroll, float elapsed, boolean leaving, float shift) {
        int x = LIST_X;
        float shownAlpha = MenuBatch.alpha;
        float header = blend(elapsed);
        MenuBatch.alpha *= header;
        c.pose().pushMatrix();
        c.pose().translate(shift, 0);
        Icons icon = searching || category == null ? Icons.SEARCH : UiAtlas.LARGE_ICONS[PETALS.indexOf(category)];
        Icons.draw(c, icon, x + 2, LIST_Y - 21, TEXT);
        text(c, searching ? activeOnly ? "Active" : "Results" : category == null ? "" : category.label, x + 17, LIST_Y - 20, TEXT);
        String count = listed.size() == 1 ? "1 module" : listed.size() + " modules";
        int cw = tws(count, 0.8f);
        boolean hot = !leaving && hover(x + LIST_W - cw - 6, LIST_Y - 24, cw + 8, 16);
        if (hot) hint = activeOnly ? "Click to show every module" : "Click to show only the active modules";
        textScaled(c, count, x + LIST_W - cw - 2, LIST_Y - 19, hot ? TEXT : TEXT_DIM, 0.8f);
        if (!leaving) hit(x + LIST_W - cw - 6, LIST_Y - 24, cw + 8, 16, () -> { closeCard(); activeOnly = !activeOnly; filter(search); });
        if (listed.isEmpty()) textScaled(c, activeOnly && search.isBlank() ? "No active modules" : "No matches in any category", x + 2, LIST_Y + 4, TEXT_DIM, 0.85f);

        c.pose().popMatrix();
        clipY1 = LIST_Y - 4;
        clipY2 = listBottom;
        MenuBatch.clip(c, 0, clipY1, CARD_X - 2, clipY2);
        int start = LIST_Y - (int) scroll, y = start, i = 0;
        String group = null;
        for (Module m : listed) {
            float delay = Math.min(i, 5) * 0.04f;
            float late = blend((elapsed - delay) * PANEL / (PANEL - delay));
            MenuBatch.alpha = shownAlpha * late;
            if (!(searching || m.group.equals(group))) {
                group = m.group;
                c.pose().pushMatrix();
                c.pose().translate(shift, 0);
                textScaled(c, group, x + 3, y + 3, soft, 0.78f);
                UiAtlas.fill(c, x + 8 + tws(group, 0.78f), y + 6, x + LIST_W - 2, y + 7, Colors.alpha(line, 0x38));
                c.pose().popMatrix();
                y += SECTION;
            }
            if (y + ROW > clipY1 && y < clipY2) {
                i++;
                MenuBatch.alpha = shownAlpha * late * (opened == null || opened == m ? 1 : 0.5f);
                drawRow(c, m, x, y, late, leaving, shift);
            }
            y += STEP;
        }
        MenuBatch.alpha = shownAlpha;
        MenuBatch.unclip(c);
        clipY1 = 0;
        clipY2 = vh;
        if (leaving) return;
        listMax = Math.max(0, y - start - (listBottom - LIST_Y));
        listScroll = Math.clamp(listScroll, 0, listMax);
        MenuBatch.alpha *= header;
        if (listMax > 0) scrollbar(c, 5, LIST_Y, listBottom, listScroll, listMax, y - start, v -> listScroll = v);
    }

    private void drawRow(GuiGraphicsExtractor c, Module m, int x, int y, float late, boolean leaving, float shift) {
        boolean hot = !leaving && hover(x, y, LIST_W, ROW), open = opened == m;
        float on = anim(m, m.isEnabled()), over = Math.max(highlight(m, hot), anim(m.bind, open));
        transform(c, x + LIST_W / 2f, y + ROW / 2f, (swapping || leaving ? 0 : 10 * (1 - late)) - 1.3f * over,
            (swapping || leaving ? 1 : 0.98f + 0.02f * late) * press(m, hot));
        rr(c, x, y, LIST_W, ROW, 7, Colors.lerp(Colors.alpha(line, 0x48), 0xE0000000 | line, Math.max(over, on * 0.6f)));
        rr(c, x + 1, y + 1, LIST_W - 2, ROW - 2, 6, Colors.lerp(tip | 0xFF000000, bright | 0xFF000000, Math.max(over * 0.4f, on * 0.5f)));
        c.pose().translate(shift, 0);
        String bind = m.bind.get() >= 0 ? m.bind.keyName() : "";
        int right = x + LIST_W - 30 - (bind.isEmpty() ? 0 : tws(bind, 0.76f) + 5);
        if (!bind.isEmpty()) textScaled(c, bind, right + 4, y + 9, TEXT_DIM, 0.76f);
        textScaled(c, trim(m.displayName, (int) ((right - x - 12) / 0.95f)), x + 10, y + 8, Colors.lerp(TEXT_SOFT, TEXT, Math.max(on, over)), 0.95f);
        toggleSwitch(c, x + LIST_W - 26, y + 8, m, m.isEnabled());
        c.pose().popMatrix();
        if (leaving) return;
        if (hot && GuiSettings.SHOW_DESC.on()) hint = Lang.tr(m.description);
        hit(x, y, LIST_W, ROW, () -> { clickSound(); m.toggle(); ConfigManager.save(); }, () -> selectModule(m), null);
    }

    private void drawCard(GuiGraphicsExtractor c, int x, int y) {
        int w = CARD_W, most = vh - y - 62;
        if (palette != null) {
            hit(x, y, w, Math.min(most, 300), () -> {});
            drawDrawer(c, x, y, w, Math.min(most, 300));
            return;
        }
        int h = Math.round(cardH);
        if (opened != null) hit(x, y, w, h, () -> {});
        glow(x, y, w, h, 12, 1.5f, 13, body, Colors.alpha(line, 0xF0));
        float base = MenuBatch.alpha;
        float mix = oldCard == null ? 1 : blend(cardAge);
        if (oldCard != null) {
            int n = hits.size(), mx = mouseX, my = mouseY, currentBody = bodyH;
            double scroll = drawerScroll, max = drawerMax;
            HeaderSetting currentPage = page;
            mouseX = mouseY = -1;
            page = oldPage;
            drawerScroll = oldScroll;
            bodyH = oldBody;
            MenuBatch.alpha = base * (opened == null ? 1 : 1 - mix);
            cardContent(c, x, y, h, oldCard, -12 * mix);
            hits.subList(n, hits.size()).clear();
            mouseX = mx;
            mouseY = my;
            page = currentPage;
            drawerScroll = scroll;
            drawerMax = max;
            bodyH = currentBody;
        }
        if (opened != null) {
            MenuBatch.alpha = base * mix;
            float wanted = cardContent(c, x, y, h, opened, 12 * (1 - mix));
            if (oldCard != null) cardH = oldHeight + (wanted - oldHeight) * mix;
            else cardH = cardH == 0 ? wanted : ease(cardH, wanted);
            if (Math.abs(cardH - wanted) < 0.6f) cardH = wanted;
        }
        MenuBatch.alpha = base;
    }

    private float cardContent(GuiGraphicsExtractor c, int x, int y, int h, Module m, float shift) {
        int w = CARD_W, px = x + 17, pw = w - 34;
        c.pose().pushMatrix();
        c.pose().translate(shift, 0);
        textScaled(c, trim(m.displayName, (int) ((w - 98) / 1.1f)), x + 13, y + 13, TEXT, 1.1f);
        int right = x + w - 11;
        boolean hot = hover(right - 16, y + 9, 16, 16);
        rr(c, right - 16, y + 9, 16, 16, 8, hot ? accent() : Colors.alpha(line, 0x20));
        text(c, "×", right - 8 - tw("×") / 2, y + 13, TEXT);
        hit(right - 16, y + 9, 16, 16, this::closeCard);
        toggleSwitch(c, right - 42, y + 13, m, m.isEnabled());
        hit(right - 45, y + 9, 24, 17, () -> { clickSound(); m.toggle(); ConfigManager.save(); });
        if (!m.settings.isEmpty()) resetButton(c, right - 48, y + 7, m.displayName, () -> resetModule(m));
        int top = description(c, Lang.tr(m.description), x + 13, y + 29, w - 26) + 3;
        UiAtlas.fill(c, x + 11, top, x + w - 11, top + 1, Colors.alpha(line, 0x50));
        top += 6;
        if (m.category == Category.VISUAL || m.category == Category.DRDONUT) top = drawTabs(c, px, top, pw, m.settings);
        int content = 0, bottom = y + h - 36;
        if (!m.settings.isEmpty()) {
            beginScroll(c, x + 5, top, w - 7, Math.max(top, bottom));
            int start = top - (int) drawerScroll;
            rr(c, x + 9, start, w - 18, bodyH, 7, inset);
            bodyH = drawModuleBody(c, px, start + 3, pw, m) - start + 4;
            content = bodyH;
            endScroll(c, x + 3, w, content);
        } else dY2 = dY1 = 0;
        rr(c, x + 9, y + h - 32, w - 18, 24, 7, inset);
        rowBind(c, px, y + h - 31, pw, Lang.tr("Keybind"), m.bind);
        c.pose().popMatrix();
        return Math.min(vh - y - 62, top - y + content + 40);
    }

    /** Height of the rows of the card in the last frame. */
    private int bodyH;

    private void drawWindow(GuiGraphicsExtractor c) {
        int side = palette == null ? 104 : 0, w = palette == null ? 236 : CARD_W, h = Math.min(390, vh - 90);
        int x = (vw - w - side) / 2 + side, y = (vh - h) / 2 + 8;
        hit(0, 0, vw + 1, vh + 1, this::closeCard);
        hit(x, y, w, h, () -> {}); // a click on the window itself keeps it open
        if (side > 0) for (int i = 0; i < WINDOWS.length; i++) {
            Drawer target = WINDOWS[i];
            int ty = y + i * 31, tw = side - 14, tx = x - side;
            boolean chosen = drawer == target;
            float over = Math.max(anim(target, chosen), highlight(WINDOW_ICONS[i], hover(tx, ty, tw, 24)) * 0.5f);
            transform(c, tx + tw / 2f, ty + 12, -over, press(WINDOW_ICONS[i], hover(tx, ty, tw, 24)));
            glow(tx, ty, tw, 24, 8, 1, 7 * over, Colors.lerp(tip, bright, over), Colors.lerp(Colors.alpha(line, 0x60), 0xE0000000 | line, over));
            Icons.draw(c, WINDOW_ICONS[i], tx + 10, ty + 8, chosen ? TEXT : TEXT_DIM);
            text(c, WINDOW_NAMES[i], tx + 25, ty + 8, chosen ? TEXT : TEXT_SOFT);
            c.pose().popMatrix();
            hit(tx, ty, tw, 24, () -> { if (drawer != target) openDrawer(target); });
        }
        drawDrawer(c, x, y, w, h);
        int cx = x + w + 7;
        boolean hot = hover(cx, y, 20, 20);
        rr(c, cx, y, 20, 20, 10, Colors.alpha(line, 0x60));
        rr(c, cx + 1, y + 1, 18, 18, 9, hot ? accent() : tip | 0xFF000000);
        text(c, "×", cx + 10 - tw("×") / 2, y + 6, TEXT);
        hit(cx, y, 20, 20, this::closeCard);
    }

    // ---- input

    @Override public boolean keyPressed(KeyEvent input) {
        boolean free = focus == null || focus == Field.SEARCH && search.isEmpty();
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && free && listening == null && dropdown == null && (window() || palette != null || activeOnly)) {
            if (palette != null) palette = null;
            else if (window()) closeCard();
            else closeList();
            return true;
        }
        return super.keyPressed(input);
    }
}
