package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.SharedRole;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.SwordTrail;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.Setting;
import dev.pitufos.client.setting.TextSetting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Hats, wings and other things on your own body. {@code CapeLayerMixin} draws them, so they show wherever the game draws you. */
public final class Cosmetics extends Module {
    private static final String[] SLOTS = SharedCosmetics.SLOTS;
    private static final int BACK = SharedCosmetics.BACK, CAPES = SharedCosmetics.SHOULDER + 1;
    /** The sheet of cosmeticos/cosmetics/pictures.py: its cells, one per model in the order of the file. */
    public static final Identifier PICTURES = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "textures/gui/cosmetics.png");
    public static final int PICTURE = 128, COLUMNS = 6, ROWS = 4;
    private static final Identifier CAPE = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "cosmetics/cape");
    private static Cosmetics instance;
    private final ModeSetting[] worn = new ModeSetting[SLOTS.length];
    /** What the shelves of the menu show. */
    public final List<ModeSetting> slots;
    /** By the name of the cosmetic. */
    private final Map<String, Look> looks = new HashMap<>();
    private final BoolSetting others;
    private final ModeSetting shoulder, side;
    public final TextSetting ownCape;
    private final SharedCosmetics.Wearer me = new SharedCosmetics.Wearer();
    private int ticks;
    /** In blocks: beyond it the cosmetics of others are too small to be worth their corners. */
    private static final int FAR = 32;
    /** In blocks: beyond it the cosmetics of others stand still, so their bones are not posed every frame. */
    private static final int NEAR = 12;
    /** In blocks: beyond it nobody sees the Mini-Me of others. */
    private static final int PETS = 16;
    private static final BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
    private static final SharedCosmetics.Wall WALL = (x, y, z) -> mc.level.getBlockState(block.set(x, y, z)).isSolidRender();
    private final float[] view = new float[16];
    private String loaded = "";
    private int request;
    private ClientAsset.Texture cape;

    public Cosmetics() {
        super("Cosmetics", "Hats, ears, goggles, wings and bags on your own player. While it is on, others with this client see them too, until you close the game.", Category.VISUAL, "Appearance");
        instance = this;
        Layers.onRelease(Layers.Layer.WORLD, SharedCosmetics::clear);
        for (int i = 0; i < SLOTS.length; i++) worn[i] = add(new ModeSetting(SLOTS[i], i == 0 ? "Top Hat" : "None", CosmeticModel.names(SLOTS[i])));
        shoulder = add(new ModeSetting("Shoulder", "None", "None", MiniMe.NAME));
        side = add(new ModeSetting("Mini-Me Side", "Left", "Left", "Right", "Both").label("Side").desc("The shoulder it sits on."));
        slots = List.of(worn[0], worn[1], worn[2], shoulder);
        for (CosmeticModel m : CosmeticModel.ALL) looks.put(m.name, look(m));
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
    private Look look(int slot) { return looks.get(slots.get(slot).is("None") ? "None" : slot < SLOTS.length ? worn[slot].get() : MiniMe.NAME); }

    /** The rows next to a shelf: a slot, or the capes after the last one. */
    public List<Setting<?>> rows(int shelf) {
        List<Setting<?>> rows = new ArrayList<>();
        if (shelf < slots.size()) {
            if (slots.get(shelf) == shoulder && pets() != 0) rows.add(side);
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
        // the side was part of the name
        if (o.get("settings") instanceof JsonObject s && s.get("Shoulder") instanceof JsonPrimitive old && old.getAsString().startsWith(MiniMe.NAME + " (")) {
            s.addProperty("Mini-Me Side", old.getAsString().replaceAll(".*\\(|\\)", ""));
            s.addProperty("Shoulder", MiniMe.NAME);
        }
        super.load(o);
    }

    /** A bit for each shoulder with a Mini-Me: 1 left, 2 right. */
    private int pets() { return shoulder.is("None") ? 0 : side.index() + 1; }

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
        release();
        loaded = ownCape.get();
        if (loaded.isBlank()) return;
        String input = loaded;
        int own = request;
        CompletableFuture.supplyAsync(() -> {
            try {
                NativeImage image = NativeImage.read(SkinSource.download(input.strip()));
                if (image.getWidth() == image.getHeight() * 2) return image;
                image.close();
                throw new IllegalArgumentException("a cape is twice as wide as high");
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool()).whenCompleteAsync((image, error) -> {
            if (own != request) {
                if (image != null) image.close();
            } else if (error != null) {
                PitufosClient.LOGGER.warn("Cape {} failed", input, error);
                if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(displayName + ": this is no cape picture"));
            } else {
                mc.getTextureManager().register(CAPE, new DynamicTexture(() -> "pitufos_cape", image));
                cape = new ClientAsset.ResourceTexture(CAPE, CAPE);
            }
        }, mc);
    }

    private void release() {
        request++;
        loaded = "";
        if (cape != null) mc.getTextureManager().release(CAPE);
        cape = null;
    }

    @Override public void onDisable() { release(); }

    /** Mixin hook for the state the game has just made of your player. */
    public static void dress(AvatarRenderState state) {
        if (!instance.isEnabled()) return;
        instance.hideElytra(state);
        if (instance.cape == null) return;
        PlayerSkin skin = state.skin;
        state.skin = new PlayerSkin(skin.body(), instance.cape, skin.elytra(), skin.model(), skin.secure());
    }

    /** What you wear on your back takes the place of the elytra; wings beat while you fly with it. */
    private void hideElytra(AvatarRenderState state) {
        if (model(BACK) != null && state.chestEquipment.has(DataComponents.GLIDER)) state.chestEquipment = ItemStack.EMPTY;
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
        String me = mc.getUser().getName();
        // after Self Destruct, or blocked by the staff, nothing of the client shows
        boolean sees = m.others.on() && PitufosClient.modules().activeCount() > 0;
        if (!sees) SharedCosmetics.clear();
        if (mc.player != null && mc.getConnection() != null) {
            for (var info : mc.getConnection().getOnlinePlayers()) {
                String name = info.getProfile().name();
                UUID id = info.getProfile().id();
                if (name.equals(me) || id == null) continue;
                if (Friends.find(name) != null && id.version() == 4) friends.add(AccountCertificate.plain(id));
                if (!sees) continue;
                listed.add(id);
                SharedCosmetics.Wearer w = SharedCosmetics.of(id);
                if (w != null && w.role != null) roles.put(name, w.role);
                if (w != null && w.alias != null) names.put(name, w.alias);
            }
            if (sees) for (var p : mc.level.players()) if (p != mc.player) near.add(p.getUUID());
        }
        FakeRole.others(roles);
        Friends.disguised(names);
        Disguise.keep(SharedCosmetics.skins());
        Online.tick(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), m.shown(me, friends), near, listed, mc);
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
        if (isEnabled() && pets() != 0) look.addProperty("pets", pets());
        return look;
    }

    /** You, as the settings say now. */
    private SharedCosmetics.Wearer me() {
        me.pets = pets();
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

    /** Mixin hook on the model of every player, before the cape. True: no cape. */
    public static boolean render(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, PlayerModel model) {
        Cosmetics m = instance;
        if (mc.player == null || !m.isEnabled() || state.isInvisible || state.isSpectator) return false;
        boolean own = state.id == mc.player.getId();
        if (!own && !m.others.on() || !((own ? mc.player : mc.level.getEntity(state.id)) instanceof Player player)) return false;
        SharedCosmetics.Wearer w = own ? m.me() : SharedCosmetics.of(player.getUUID());
        if (w == null) return false;
        Vec3 eye = EspDraw.cameraPos();
        if (own || state.distanceToCameraSq < FAR * FAR && !w.walled(eye.x, eye.y, eye.z, player.getX(), player.getY(), player.getZ(), WALL)) {
            w.step((float) Math.hypot(player.getX() - player.xo, player.getZ() - player.zo) / 0.28f, (float) (player.yo - player.getY()), state.isCrouching, state.isFallFlying);
            if (w.worn[BACK] != null && state.chestEquipment.has(DataComponents.GLIDER)) state.chestEquipment = ItemStack.EMPTY; // as in hideElytra, for the others
            double away = own ? 0 : state.distanceToCameraSq;
            for (int slot = 0; slot < SLOTS.length; slot++) m.draw(w, slot, pose, out, light, state, model, away);
            if (w.pets != 0 && away < PETS * PETS) {
                model.setupAnim(state);
                for (int side = 1; side <= 2; side++) {
                    if ((w.pets & side) == 0) continue;
                    pose.pushPose();
                    model.body.translateAndRotate(pose);
                    MiniMe.submit(pose, out, light, state, side == 1, away, w.sizes[SharedCosmetics.SHOULDER], w.colors[SharedCosmetics.SHOULDER]);
                    pose.popPose();
                }
            }
        }
        return w.coversCape();
    }

    /** The clock of the Mini-Me of a player, in ticks. */
    static double petTicks(AvatarRenderState state) {
        SharedCosmetics.Wearer w = state.id == mc.player.getId() ? instance.me : mc.level.getEntity(state.id) instanceof Player p ? SharedCosmetics.of(p.getUUID()) : null;
        return w == null ? 0 : w.motions[SharedCosmetics.SHOULDER].ticks();
    }

    private void draw(SharedCosmetics.Wearer w, int slot, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, PlayerModel model, double away) {
        CosmeticModel worn = w.worn[slot];
        float folded = w.folded(slot);
        if (worn == null) return;
        CosmeticModel m = worn.from(away);
        Integer color = w.colors[slot];
        boolean head = m.part.equals("head");
        ModelPart part = head ? model.head : model.body;
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        // over the armor, which is a pixel thick
        boolean covered = head ? !state.headEquipment.isEmpty() : !state.chestEquipment.isEmpty();
        float size = m.fit(w.sizes[slot]), wide = size * (covered && head ? 1.14f : 1) * (1 + 0.12f * folded), middle = m.middle();
        if (covered && !head) pose.translate(0, 0, 1);
        pose.translate(0, middle - m.rise(size, covered), 0);
        pose.scale(wide, wide, wide);
        pose.translate(0, -middle, 0);
        CosmeticModel.Motion moving = away > NEAR * NEAR || RenderOptimizer.on(o -> o.noAnimation) ? null : w.motions[slot];
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(SwordTrail.WHITE), (p, v) -> emit(m, color, moving, folded, p, v, light));
        pose.popPose();
    }

    private void emit(CosmeticModel m, Integer color, CosmeticModel.Motion moving, float folded, PoseStack.Pose p, VertexConsumer v, int light) {
        m.paint(color); // only now: the next player may wear the same model
        m.pose(moving, folded);
        m.shade(p.pose().get(view));
        ModelVertices.draw(m, p, v, light, false);
    }

    // ---- the picture in the menu

    /** Your player as the game shows you; {@code turn} 0 looks out of the screen, in degrees. */
    public void drawPlayer(GuiGraphicsExtractor c, int x, int y, int w, int h, float turn) {
        if (mc.player == null || !(mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1) instanceof AvatarRenderState state)) return;
        state.shadowPieces.clear();
        state.nameTag = null;
        state.lightCoords = 0xF000F0;
        state.bodyRot = 180 + turn;
        state.yRot = state.xRot = 0;
        state.boundingBoxWidth /= state.scale;
        state.boundingBoxHeight /= state.scale;
        state.scale = 1;
        // pictures of entities use the coordinates of the screen, not those of the drawer
        var pose = c.pose();
        int left = Math.round(x * pose.m00() + pose.m20()), top = Math.round(y * pose.m11() + pose.m21());
        int right = Math.round((x + w) * pose.m00() + pose.m20()), bottom = Math.round((y + h) * pose.m11() + pose.m21());
        c.entity(state, h * 0.32f * pose.m11(), new Vector3f(0, state.boundingBoxHeight / 2 + 0.15f, 0), new Quaternionf().rotateZ((float) Math.PI), null, left, top, right, bottom);
    }
}
