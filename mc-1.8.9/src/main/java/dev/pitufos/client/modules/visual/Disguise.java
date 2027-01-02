package dev.pitufos.client.modules.visual;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.TextSetting;
import dev.pitufos.client.text.Censor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import net.minecraft.client.render.texture.DynamicTexture;
import net.minecraft.client.render.texture.SkinImageProcessor;
import net.minecraft.resource.Identifier;
import net.minecraft.text.Text;

/** Shows another name, skin and cape for the local player, and the name and skin friends share. Nothing is sent to the game server. */
public final class Disguise extends Module {
    private static final long RETRY_MS = 10_000L;
    private static Disguise instance;
    public final TextSetting alias = add(new TextSetting("Name", "", 32)).desc("Name for tab, chat and scoreboard");
    public final TextSetting skin = add(new TextSetting("Skin", "", 300)).desc("Player, NameMC / Crafty link or PNG");
    public final ModeSetting arms = add(new ModeSetting("Arms", "Auto", "Auto", "Wide", "Slim"));
    public final ModeSetting cape = add(new ModeSetting("Cape", "Original", Capes.NAMES));
    /** Text the current skin (or its pending download) came from. */
    private String loadedSkin = "";
    private long skinRetry;
    private boolean slim;
    /** The texture of Mojang that the skin is, null for one from elsewhere. */
    private String skinHash;
    /** The skins of others, by their hash. */
    private static final Map<String, Picture> others = new HashMap<>();
    private final Picture skinPicture = new Picture("skin"), capePicture = new Picture("cape");
    private final Picture[] shelf = new Picture[Capes.NAMES.length];
    private int loadedCape;
    private long capeRetry;
    private Pattern realName;

    public Disguise() {
        super("Disguise", "Change your name, skin and cape. Friends who use this client and have you on their list see the name and the skin too, but no PNG of your own.", Category.VISUAL, "Appearance");
        instance = this;
    }

    /** One texture that comes from the network or a file. */
    static final class Picture {
        final Identifier id;
        boolean ready, failed;
        /** Counts the requests: an answer to an old one is dropped. */
        int request;

        Picture(String name) { id = new Identifier(PitufosClient.MOD_ID, "disguise/" + name); }

        void release() {
            request++;
            if (ready) mc.getTextureManager().close(id);
            ready = false;
        }

        void load(Callable<BufferedImage> source, Consumer<Throwable> done) {
            release();
            int own = request;
            CompletableFuture.supplyAsync(() -> {
                try {
                    return source.call();
                } catch (Exception e) {
                    throw new CompletionException(e);
                }
            }).whenCompleteAsync((image, error) -> {
                if (own != request) return;
                failed = error != null;
                if (error == null) {
                    mc.getTextureManager().register(id, new DynamicTexture(image));
                    ready = true;
                }
                done.accept(error);
            }, mc::executeTask);
        }
    }

    @Override public void onTick() {
        int linked = Capes.fromLink(skin.get());
        if (linked > 0) {
            cape.set(Capes.NAMES[linked]);
            skin.set(loadedSkin);
        }
        long now = System.currentTimeMillis();
        if (!skin.get().equals(loadedSkin) || skinRetry != 0 && now >= skinRetry) loadSkin(skin.get());
        int chosen = Arrays.asList(Capes.NAMES).indexOf(cape.get());
        if (chosen != loadedCape || capeRetry != 0 && now >= capeRetry) loadCape(chosen);
    }

    @Override public void onDisable() {
        skinPicture.release();
        capePicture.release();
        loadedSkin = "";
        loadedCape = 0;
        skinRetry = capeRetry = 0;
    }

    private void loadSkin(String input) {
        loadedSkin = input;
        skinRetry = 0;
        if (input.trim().isEmpty()) {
            skinPicture.release();
            return;
        }
        boolean[] thin = {false};
        String[] hash = {null};
        skinPicture.load(() -> {
            String address = SkinSource.address(input.trim());
            BufferedImage png = body(SkinSource.read(address));
            hash[0] = SkinSource.hash(address);
            // Slim skins leave the fourth column of the right arm empty.
            thin[0] = png.getHeight() == 64 && png.getRGB(54, 20) >>> 24 == 0;
            return new SkinImageProcessor().process(png);
        }, error -> {
            slim = thin[0];
            skinHash = hash[0];
            if (error == null) return;
            PitufosClient.LOGGER.warn("Skin {} failed", input, error);
            if (error.getCause() instanceof HttpTimeoutException || error.getCause() instanceof ConnectException) skinRetry = System.currentTimeMillis() + RETRY_MS;
        });
    }

    private static BufferedImage body(byte[] file) throws IOException {
        BufferedImage png = read(file);
        if (png.getWidth() != 64 || png.getHeight() != 64 && png.getHeight() != 32) throw new IOException("not a 64x64 or 64x32 skin");
        return png;
    }

    private void loadCape(int index) {
        loadedCape = index;
        capeRetry = 0;
        if (index <= 0) {
            capePicture.release();
            return;
        }
        capePicture.load(() -> read(index), error -> {
            if (error == null) return;
            PitufosClient.LOGGER.warn("Cape {} failed", Capes.NAMES[index], error);
            capeRetry = System.currentTimeMillis() + RETRY_MS;
        });
    }

    /** The picture of a cape, kept in a file. */
    private static BufferedImage read(int index) throws Exception {
        if (index == Capes.SKULL) {
            try (var in = Disguise.class.getResourceAsStream("/assets/pitufosclient/textures/gui/skull_dark.png")) {
                return javax.imageio.ImageIO.read(in);
            }
        }
        String hash = Capes.HASHES[index];
        Path file = mc.gameDir.toPath().resolve("pitufos-capes").resolve(hash);
        if (!Files.exists(file)) {
            byte[] png = SkinSource.get("https://textures.minecraft.net/texture/" + hash);
            Files.createDirectories(file.getParent());
            Files.write(file, png);
        }
        return read(Files.readAllBytes(file));
    }

    // ---- the capes in the menu

    /** Null while it loads and after a failure. Starts the download. */
    public String skinStatus() {
        if (!isEnabled()) return "Enable to apply";
        if (loadedSkin.isBlank()) return "Original skin";
        if (skinPicture.ready) return "Skin loaded  /  " + (arms.is("Auto") ? (slim ? "Slim" : "Wide") : arms.get());
        return skinPicture.failed ? "Skin not found or download failed" : "Loading skin...";
    }

    public Identifier capeTexture(int index) {
        if (shelf[index] == null) {
            shelf[index] = new Picture("shelf_" + index);
            shelf[index].load(() -> read(index), error -> { if (error != null) PitufosClient.LOGGER.warn("Cape {} failed", Capes.NAMES[index], error); });
        }
        return shelf[index].ready ? shelf[index].id : null;
    }

    public boolean capeFailed(int index) { return shelf[index] != null && shelf[index].failed; }

    /** The menu closes. */
    public void releaseShelf() {
        for (Picture picture : shelf) if (picture != null) picture.release();
        Arrays.fill(shelf, null);
    }

    static BufferedImage read(byte[] png) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        if (image == null) throw new IOException("not a picture");
        return image;
    }

    public static Disguise get() { return instance; }

    // ---- friends

    /** What friends see of the skin, null for nothing. */
    static JsonObject shared() {
        Disguise d = instance;
        if (!d.isEnabled() || !d.skinPicture.ready || d.skinHash == null) return null;
        JsonObject o = new JsonObject();
        o.addProperty("skin", d.skinHash);
        o.addProperty("slim", d.thin());
        return o;
    }

    /** Loads these skins of others and drops the rest. */
    static void keep(Set<String> hashes) {
        for (String hash : hashes) others.computeIfAbsent(hash, h -> {
            Picture picture = new Picture("shared_" + h);
            picture.load(() -> new SkinImageProcessor().process(body(SkinSource.read(SkinSource.TEXTURES + h))), error -> { if (error != null) PitufosClient.LOGGER.warn("Skin {} failed", h, error); });
            return picture;
        });
        others.entrySet().removeIf(e -> {
            if (hashes.contains(e.getKey())) return false;
            e.getValue().release();
            return true;
        });
    }

    /** The one a friend shares, null for the real skin. */
    private static SharedCosmetics.Wearer other(GameProfile player) {
        SharedCosmetics.Wearer w = player.getId() == null || mc.player == null || mc.player.getGameProfile().getId().equals(player.getId()) ? null : SharedCosmetics.of(player.getId());
        Picture picture = w == null || w.skin == null ? null : others.get(w.skin);
        return picture != null && picture.ready ? w : null;
    }

    private boolean thin() { return arms.is("Auto") ? slim : arms.is("Slim"); }

    // ---- hooks

    private static boolean own(GameProfile player) {
        return instance != null && instance.isEnabled() && mc.player != null && mc.player.getGameProfile().getId().equals(player.getId());
    }

    public static Identifier skin(GameProfile player, Identifier real) {
        if (own(player) && instance.skinPicture.ready) return instance.skinPicture.id;
        SharedCosmetics.Wearer w = other(player);
        return w == null ? real : others.get(w.skin).id;
    }


    private static final Identifier SKULL = new Identifier(PitufosClient.MOD_ID, "textures/gui/skull_dark.png");

    public static Identifier cape(GameProfile player, Identifier real) {
        if (own(player)) return instance.capePicture.ready ? instance.capePicture.id : real;
        var wearer = player.getId() == null ? null : SharedCosmetics.of(player.getId());
        return wearer != null && wearer.skull ? SKULL : real;
    }

    public static String model(GameProfile player, String real) {
        if (own(player) && instance.skinPicture.ready) return instance.thin() ? "slim" : "default";
        SharedCosmetics.Wearer w = other(player);
        return w == null ? real : w.slim ? "slim" : "default";
    }

    /** The account name, also when a server puts it after a colour code or splits it with some. Null: nothing to replace. */
    private static Pattern renamed() {
        Disguise d = instance;
        if (d == null || !d.isEnabled() || d.alias.get().trim().isEmpty()) return null;
        if (d.realName == null)
            d.realName = Pattern.compile("(?:(?<=\u00A7.)|(?<!\\w))" + String.join("(?:\u00A7.)*", mc.getSession().getUsername().split("")) + "(?!\\w)");
        return d.realName;
    }

    /** Tab and scoreboard lines. */
    public static String rename(String line) {
        Pattern name = renamed();
        return name == null ? line : name.matcher(line).replaceAll(Matcher.quoteReplacement(instance.alias.get()));
    }

    /** A chat line: keeps colours and click events, also when the name is split over several parts. */
    public static Text rename(Text line) {
        Pattern name = renamed();
        return name == null || !name.matcher(line.getString()).find() ? line : Censor.replace(line, name, m -> alias(), style -> style);
    }

    /** The shown name; empty while the real one shows. */
    public static String alias() { return renamed() == null ? "" : instance.alias.get(); }

    /** A name for others: without colour codes and invisible signs, null for none. */
    static String plain(String alias) {
        alias = alias.replaceAll("\u00A7.?|[\\p{Cc}\\p{Cf}]", "").strip();
        return alias.isEmpty() ? null : alias.substring(0, Math.min(32, alias.length()));
    }
}
