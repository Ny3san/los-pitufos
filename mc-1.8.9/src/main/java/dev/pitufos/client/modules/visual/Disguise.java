package dev.pitufos.client.modules.visual;

import com.mojang.authlib.GameProfile;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.TextSetting;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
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
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;

/** Shows another name, skin and cape for the local player. Nothing is sent to the server. */
public final class Disguise extends Module {
    private static final long RETRY_MS = 10_000L;
    private static Disguise instance;
    private final TextSetting alias = add(new TextSetting("Name", "", 32)).desc("Name for tab, chat and scoreboard");
    private final TextSetting skin = add(new TextSetting("Skin", "", 300)).desc("Player, NameMC / Crafty link or PNG");
    private final ModeSetting arms = add(new ModeSetting("Arms", "Auto", "Auto", "Wide", "Slim"));
    private final ModeSetting cape = add(new ModeSetting("Cape", "Original", Capes.NAMES));
    /** Text the current skin (or its pending download) came from. */
    private String loadedSkin = "";
    private long skinRetry;
    private boolean slim;
    private final Picture skinPicture = new Picture("skin"), capePicture = new Picture("cape");
    private int loadedCape;
    private long capeRetry;
    private Pattern realName;

    public Disguise() {
        super("Disguise", "Change your name, skin and cape (only you see it)", Category.VISUAL, "Appearance");
        instance = this;
    }

    /** One texture that comes from the network or a file. */
    private static final class Picture {
        final Identifier id;
        boolean ready;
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
        skinPicture.load(() -> {
            BufferedImage png = read(SkinSource.download(input.trim()));
            if (png.getWidth() != 64 || png.getHeight() != 64 && png.getHeight() != 32) throw new IOException("not a 64x64 or 64x32 skin");
            // Slim skins leave the fourth column of the right arm empty.
            thin[0] = png.getHeight() == 64 && png.getRGB(54, 20) >>> 24 == 0;
            return new SkinImageProcessor().process(png);
        }, error -> {
            slim = thin[0];
            if (error == null) return;
            PitufosClient.LOGGER.warn("Skin {} failed", input, error);
            if (error.getCause() instanceof HttpTimeoutException || error.getCause() instanceof ConnectException) skinRetry = System.currentTimeMillis() + RETRY_MS;
        });
    }

    private void loadCape(int index) {
        loadedCape = index;
        capeRetry = 0;
        if (index <= 0) {
            capePicture.release();
            return;
        }
        String hash = Capes.HASHES[index];
        Path file = mc.gameDir.toPath().resolve("pitufos-capes").resolve(hash);
        capePicture.load(() -> {
            if (!Files.exists(file)) {
                byte[] png = SkinSource.get("https://textures.minecraft.net/texture/" + hash);
                Files.createDirectories(file.getParent());
                Files.write(file, png);
            }
            return read(Files.readAllBytes(file));
        }, error -> {
            if (error == null) return;
            PitufosClient.LOGGER.warn("Cape {} failed", Capes.NAMES[index], error);
            capeRetry = System.currentTimeMillis() + RETRY_MS;
        });
    }

    private static BufferedImage read(byte[] png) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        if (image == null) throw new IOException("not a picture");
        return image;
    }

    // ---- hooks

    private static boolean own(GameProfile player) {
        return instance != null && instance.isEnabled() && mc.player != null && mc.player.getGameProfile().getId().equals(player.getId());
    }

    public static Identifier skin(GameProfile player, Identifier real) { return own(player) && instance.skinPicture.ready ? instance.skinPicture.id : real; }
    public static Identifier cape(GameProfile player, Identifier real) { return own(player) && instance.capePicture.ready ? instance.capePicture.id : real; }

    public static String model(GameProfile player, String real) {
        if (!own(player) || !instance.skinPicture.ready) return real;
        return (instance.arms.is("Auto") ? instance.slim : instance.arms.is("Slim")) ? "slim" : "default";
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
        String full = line.getString();
        if (name == null) return line;
        Matcher m = name.matcher(full);
        boolean found = m.find();
        if (!found) return line;
        Text out = new LiteralText("");
        int at = 0;
        for (Text part : line) {
            int i = at, end = at += part.getContent().length();
            StringBuilder b = new StringBuilder();
            while (found && m.start() < end) {
                // a match that began in an earlier part was already written there
                if (m.start() >= i) b.append(full, i, m.start()).append(instance.alias.get());
                i = Math.min(end, m.end());
                if (m.end() > end) break;
                found = m.find();
            }
            b.append(full, i, end);
            if (b.length() > 0) out.append(new LiteralText(b.toString()).setStyle(part.getStyle().deepCopy()));
        }
        return out;
    }
}
