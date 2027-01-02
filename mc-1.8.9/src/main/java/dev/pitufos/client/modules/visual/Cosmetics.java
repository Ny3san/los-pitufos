package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.SharedRole;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.Setting;
import dev.pitufos.client.setting.TextSetting;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.resource.Identifier;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Hats, wings and other things on your own body. {@code CapeLayerMixin} draws them, so they show wherever the game draws you. */
public final class Cosmetics extends Module {
    private static final String[] SLOTS = SharedCosmetics.SLOTS;
    private static final int BACK = SharedCosmetics.BACK, CAPES = SharedCosmetics.SHOULDER + 1, HELMET = 3, CHESTPLATE = 2;
    /** The sheet of cosmeticos/cosmetics/pictures.py: its cells, one per model in the order of the file. */
    public static final Identifier PICTURES = new Identifier(PitufosClient.MOD_ID, "textures/gui/cosmetics.png");
    public static final int PICTURE = 128, COLUMNS = 6, ROWS = 4;
    private static Cosmetics instance;
    private final ModeSetting[] worn = new ModeSetting[SLOTS.length];
    /** What the shelves of the menu show. */
    public final List<ModeSetting> slots;
    /** By the name of the cosmetic. */
    private final Map<String, Look> looks = new HashMap<>();
    private final BoolSetting others;
    public final TextSetting ownCape;
    private final Disguise.Picture cape = new Disguise.Picture("own_cape");
    private String loaded = "";
    private final SharedCosmetics.Wearer me = new SharedCosmetics.Wearer();
    private int ticks;
    /** In blocks: beyond it the cosmetics of others are too small to be worth their corners. */
    private static final int FAR = 32;
    /** In blocks: beyond it the cosmetics of others stand still, so their bones are not posed every frame. */
    private static final int NEAR = 12;
    private static final BlockPos.Mutable block = new BlockPos.Mutable();
    private static final SharedCosmetics.Wall WALL = (x, y, z) -> mc.world.getBlockState(block.set(x, y, z)).getBlock().isSolidRender();
    private final float[] view = new float[16];
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

    public Cosmetics() {
        super("Cosmetics", "Hats, ears, goggles, wings and bags on your own player. While it is on, others with this client see them too, until you close the game.", Category.VISUAL, "Appearance");
        instance = this;
        for (int i = 0; i < SLOTS.length; i++) worn[i] = add(new ModeSetting(SLOTS[i], i == 0 ? "Top Hat" : "None", CosmeticModel.names(SLOTS[i])));
        slots = List.of(worn);
        for (CosmeticModel m : CosmeticModel.ALL) if (!m.slot.equals("Shoulder")) looks.put(m.name, look(m));
        ownCape = add(new TextSetting("Own Cape", "", 300)).desc("PNG file or link, twice as wide as high");
        others = add(new BoolSetting("Show Others", true).desc("Shows what others share: cosmetics, and the skin and role of players who have you as a friend."));
    }

    /** The rows of one cosmetic, which every one keeps for itself. Without an animation it has no speed, and only the back hides a cape. */
    private record Look(NumberSetting size, NumberSetting speed, BoolSetting hideCape, BoolSetting custom, ColorSetting color) {
        List<Setting<?>> rows() { return Stream.<Setting<?>>of(size, speed, hideCape, custom, color).filter(Objects::nonNull).toList(); }
    }

    private Look look(CosmeticModel m) {
        boolean pet = m.slot.equals("Shoulder");
        NumberSetting size = add(new NumberSetting(m.name + " Size", 100, 50, 150, 5).suffix("%").label("Cosmetic Size"));
        NumberSetting speed = !m.rigged() && !pet ? null : add(new NumberSetting(m.name + " Speed", 100, 0, 300, 10).suffix("%").desc("How fast it moves. 0 holds it still."));
        BoolSetting hide = !m.slot.equals("Back") ? null : add(new BoolSetting(m.name + " Hide Cape", true).label("Hide Cape").desc("Leaves your cape out while you wear this on your back."));
        BoolSetting custom = add(new BoolSetting(m.name + " Custom Colors", false).label("Custom Colors").desc("Paints the main part in your color."));
        ColorSetting color = add(new ColorSetting(m.name + " Color", "#5AA9FF").label("Color"));
        color.visibleWhen(custom::on);
        return new Look(size, speed, hide, custom, color);
    }

    /** What is worn in a slot, null for nothing. */
    private Look look(int slot) { return looks.get(slots.get(slot).is("None") ? "None" : slot < SLOTS.length ? worn[slot].get() : "Mini-Me"); }

    /** The rows next to a shelf: a slot, or the capes after the last one. */
    public List<Setting<?>> rows(int shelf) {
        List<Setting<?>> rows = new ArrayList<>();
        if (shelf < slots.size()) {
            if (look(shelf) != null) rows.addAll(look(shelf).rows());
            rows.add(others);
        } else if (shelf == CAPES) {
            if (look(BACK) != null) rows.add(look(BACK).hideCape);
            rows.add(ownCape);
        }
        return rows;
    }

    /** Profiles from when all cosmetics had one size, one switch for the colors and one color per slot: each one takes those over. */
    @Override
    public void load(JsonObject o) {
        if (o.get("settings") instanceof JsonObject s && s.has("Cosmetic Size")) for (CosmeticModel m : CosmeticModel.ALL) {
            if (m.slot.equals("Shoulder")) continue; // it had none of them
            String[][] names = {{"Cosmetic Size", " Size"}, {m.wings() ? "Wing Speed" : "", " Speed"}, {"Hide Cape", " Hide Cape"}, {"Custom Colors", " Custom Colors"}, {m.slot + " Color", " Color"}};
            for (String[] name : names) if (s.has(name[0]) && !s.has(m.name + name[1])) s.add(m.name + name[1], s.get(name[0]));
        }
        super.load(o);
    }

    public static Cosmetics get() { return instance; }

    /** The cell of a model in {@link #PICTURES}. */
    public static int picture(String name) { return CosmeticModel.ALL.indexOf(CosmeticModel.of(name)); }

    /** Why a cape of Disguise would not show, empty if it does. */
    public String capeNote() {
        if (!isEnabled()) return "";
        if (hidesCape()) return "Hide Cape is on: your back covers it";
        return ownCape.get().isBlank() ? "" : "Your Own Cape is worn over these";
    }

    private boolean hidesCape() { return look(BACK) != null && look(BACK).hideCape.on(); }

    private String equipped(int slot) {
        if (slot == 1 && worn[slot].is("Ski Goggles") && worn[0].is("Santa Hat")) return "None";
        return worn[slot].get();
    }

    private CosmeticModel model(int slot) { return CosmeticModel.of(equipped(slot)); }

    // ---- your own cape

    @Override
    public void onTick() {
        if (ownCape.get().equals(loaded)) return;
        cape.release();
        loaded = ownCape.get();
        if (loaded.trim().isEmpty()) return;
        String input = loaded;
        cape.load(() -> {
            BufferedImage image = Disguise.read(SkinSource.download(input.trim()));
            if (image.getWidth() != image.getHeight() * 2) throw new IOException("a cape is twice as wide as high");
            return image;
        }, error -> {
            if (error == null) return;
            PitufosClient.LOGGER.warn("Cape {} failed", input, error);
            if (mc.player != null) mc.gui.setOverlayMessage(new LiteralText(displayName + ": this is no cape picture"), false);
        });
    }

    @Override
    public void onDisable() {
        cape.release();
        loaded = "";
    }

    /** Mixin hook: the cape of a player. */
    public static Identifier cape(ClientPlayerEntity player, Identifier real) {
        return player == mc.player && instance.isEnabled() && instance.cape.ready ? instance.cape.id : real;
    }

    // ---- what others see

    /** Four times a second, also while the module is off: the others stop seeing you, and the staff may have something to say. */
    public static void sync() {
        Cosmetics m = instance;
        if (++m.ticks % 5 != 0) return;
        List<UUID> near = new ArrayList<>(), listed = new ArrayList<>();
        List<String> friends = new ArrayList<>();
        Map<String, SharedRole> roles = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        String me = mc.getSession().getUsername();
        // after Self Destruct, or blocked by the staff, nothing of the client shows
        boolean sees = m.others.on() && PitufosClient.modules().activeCount() > 0;
        if (!sees) SharedCosmetics.clear();
        if (mc.player != null && mc.getNetworkHandler() != null) {
            for (var info : mc.getNetworkHandler().getOnlinePlayers()) {
                String name = info.getProfile().getName();
                UUID id = info.getProfile().getId();
                if (name.equals(me) || id == null) continue;
                if (Friends.find(name) != null && id.version() == 4) friends.add(AccountCertificate.plain(id));
                if (!sees) continue;
                listed.add(id);
                SharedCosmetics.Wearer w = SharedCosmetics.of(id);
                if (w != null && w.role != null) roles.put(name, w.role);
                if (w != null && w.alias != null) names.put(name, w.alias);
            }
            if (sees) for (var p : mc.world.players) if (p != mc.player) near.add(p.getUuid());
        }
        FakeRole.others(roles);
        Friends.disguised(names);
        Disguise.keep(SharedCosmetics.skins());
        UUID account = mc.getSession().getProfile().getId(); // null when the launcher gave none
        Online.tick(account != null ? account : UUID.nameUUIDFromBytes(("OfflinePlayer:" + me).getBytes(StandardCharsets.UTF_8)), mc.getSession().getAccessToken(), m.shown(me, friends), near, listed, mc::executeTask);
    }

    /** What the Worker keeps of you while the game is open. */
    private JsonObject shown(String me, List<String> friends) {
        JsonObject all = new JsonObject(), dress = Disguise.shared();
        SharedRole role = FakeRole.shared();
        if (dress == null) {
            dress = new JsonObject();
            dress.add("skin", JsonNull.INSTANCE);
            dress.addProperty("slim", false);
        }
        dress.add("role", JsonNull.INSTANCE);
        if (role != null) {
            JsonObject o = new JsonObject();
            o.addProperty("name", role.name());
            o.addProperty("color", role.color());
            o.addProperty("look", role.look());
            dress.add("role", o);
        }
        dress.addProperty("alias", Disguise.plain(Disguise.alias()));
        JsonArray to = new JsonArray();
        // in one order, or it would look like a change every time
        friends.stream().sorted().limit(100).forEach(id -> to.add(new JsonPrimitive(id)));
        String name = me.replaceAll("\\W", "_"), discord = Profiles.discordName().replaceAll("[\\p{Cc}\\p{Cf}\u00A7]", "").strip();
        all.addProperty("name", name.isEmpty() ? "_" : name.substring(0, Math.min(16, name.length())));
        all.addProperty("discord", Profiles.discord());
        all.addProperty("discordName", discord.isEmpty() || discord.length() > 40 ? null : discord);
        Disguise d = Disguise.get();
        boolean skull = d.isEnabled() && d.cape.index() == Capes.SKULL && capeNote().isEmpty();
        all.add("look", isEnabled() || skull ? look(skull) : JsonNull.INSTANCE);
        all.add("dress", dress);
        all.add("friends", to);
        return all;
    }

    /** The cosmetics. Your own cape is not in it: others would have to open a link of yours. */
    private JsonObject look(boolean skull) {
        JsonArray pieces = new JsonArray(), each = new JsonArray();
        for (int i = 0; i < SLOTS.length; i++) pieces.add(new JsonPrimitive(isEnabled() ? equipped(i) : "None"));
        int[] back = {100, 100};
        for (int i = 0; i <= SharedCosmetics.SHOULDER; i++) {
            Look own = isEnabled() && i < slots.size() ? look(i) : null;
            int size = own == null ? 100 : own.size.intValue(), speed = own == null || own.speed == null ? 100 : own.speed.intValue();
            if (i == BACK) back = new int[] {size, speed};
            JsonArray one = new JsonArray();
            one.add(new JsonPrimitive(size));
            one.add(new JsonPrimitive(speed));
            one.add(own != null && own.custom.on() ? new JsonPrimitive(own.color.hexA().substring(0, 7)) : JsonNull.INSTANCE);
            each.add(one);
        }
        JsonObject look = new JsonObject();
        look.add("worn", pieces);
        look.add("each", each);
        // for clients from before "each", and the Worker asks for them
        look.add("colors", JsonNull.INSTANCE);
        if (skull) look.addProperty("skull", true);
        look.addProperty("size", back[0]);
        look.addProperty("wingSpeed", back[1]);
        look.addProperty("hideCape", hidesCape());
        return look;
    }

    /** You, as the settings say now. */
    private SharedCosmetics.Wearer me() {
        for (int i = 0; i < slots.size(); i++) {
            if (i < SLOTS.length) me.worn[i] = model(i);
            Look own = look(i);
            me.sizes[i] = own == null ? 1 : own.size.flt() / 100;
            me.speeds[i] = own == null || own.speed == null ? 1 : own.speed.flt() / 100;
            me.colors[i] = own != null && own.custom.on() ? own.color.argb() : null;
        }
        me.hideCape = hidesCape();
        return me;
    }

    // ---- drawing

    /** Mixin hook on every player, before the cape. True: no cape. */
    public static boolean render(ClientPlayerEntity player, PlayerModel model, float partial) {
        Cosmetics m = instance;
        if (!m.isEnabled() || player.isInvisible() || player != mc.player && !m.others.on()) return false;
        SharedCosmetics.Wearer w = player == mc.player ? m.me() : SharedCosmetics.of(player.getUuid());
        if (w == null) return false;
        var feet = mc.getEntityRenderDispatcher();
        var eye = Camera.offset(); // from there, also in F5
        if (player != mc.player && (player.squaredDistanceTo(mc.player) > FAR * FAR || w.walled(feet.cameraX + eye.x, feet.cameraY + eye.y, feet.cameraZ + eye.z, player.x, player.y, player.z, WALL))) return w.coversCape();
        w.step((float) Math.hypot(player.x - player.prevX, player.z - player.prevZ) / 0.28f, (float) (player.prevY - player.y), player.isSneaking(), false);
        GlStateManager.disableTexture();
        GlStateManager.disableCull();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        for (int slot = 0; slot < SLOTS.length; slot++) m.draw(w, slot, player, model, partial);
        GlStateManager.enableTexture();
        GlStateManager.enableCull();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.color4f(1, 1, 1, 1);
        return w.coversCape();
    }

    private void draw(SharedCosmetics.Wearer w, int slot, ClientPlayerEntity player, PlayerModel model, float partial) {
        CosmeticModel m = w.worn[slot];
        float folded = w.folded(slot);
        if (m == null) return;
        double away = player == mc.player ? 0 : player.squaredDistanceTo(mc.player);
        m = m.from(away);
        m.paint(w.colors[slot]);
        boolean head = m.part.equals("head");
        ModelPart part = head ? model.head : model.body;
        GlStateManager.pushMatrix();
        if (player.isSneaking()) GlStateManager.translatef(0, 0.2f, 0); // as the game moves the model
        part.transform(1 / 16f);
        GlStateManager.scalef(1 / 16f, 1 / 16f, 1 / 16f);
        // over the armor, which is a pixel thick
        boolean covered = head ? player.getArmor(HELMET) != null : player.getArmor(CHESTPLATE) != null;
        float size = m.fit(w.sizes[slot]), wide = size * (covered && head ? 1.14f : 1) * (1 + 0.12f * folded), middle = m.middle();
        if (covered && !head) GlStateManager.translatef(0, 0, 1);
        GlStateManager.translatef(0, middle - m.rise(size, covered), 0);
        GlStateManager.scalef(wide, wide, wide);
        GlStateManager.translatef(0, -middle, 0);
        m.pose(RenderOptimizer.on(o -> o.noAnimation) || away > NEAR * NEAR ? null : w.motions[slot], folded);
        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        matrix.get(view);
        matrix.clear();
        m.shade(view);
        // shade has placed them already. Not through GlStateManager: Argentum keeps its matrices and loses them at an identity
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        emit(m, 0, m.shownGlowFrom);
        if (m.shownGlowFrom < m.shownCount) {
            GL11.glPushAttrib(GL11.GL_CURRENT_BIT); // keeps the light of the player
            GLX.multiTexCoord2f(GLX.GL_TEXTURE1, 240, 240);
            GlStateManager.disableLighting();
            emit(m, m.shownGlowFrom, m.shownCount);
            GlStateManager.enableLighting();
            GL11.glPopAttrib();
        }
        GL11.glPopMatrix();
        GlStateManager.popMatrix();
    }

    private static void emit(CosmeticModel m, int from, int until) {
        BufferBuilder out = Tesselator.getInstance().getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int i = from; i < until; i++) {
            int c = m.shown[i], o = c * 6, color = m.colors[c];
            out.vertex(m.seen[o], m.seen[o + 1], m.seen[o + 2]).texture(0, 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).normal(whole(m.seen[o + 3]), whole(m.seen[o + 4]), whole(m.seen[o + 5])).nextVertex();
        }
        Tesselator.getInstance().end();
    }

    /** The game stores (byte) ((int) n * 127), which makes 0 of a slanted normal. 127 * 127 is 1 in a byte, so this arrives as n * 127. */
    static float whole(float n) { return Math.round(n * 127) * 127; }
}
