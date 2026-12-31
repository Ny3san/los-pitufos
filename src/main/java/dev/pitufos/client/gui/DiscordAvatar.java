package dev.pitufos.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.modules.visual.Online;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.HexFormat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The Discord account the configs belong to and its picture for the profile card. Sync opens the browser, where Discord
 * asks to authorize the app, and the Worker in cosmetics-worker/ hands the account to this client. The client sees no
 * token or password. Both are kept on disk, so one sync survives restarts.
 */
public final class DiscordAvatar {
    private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("pitufos-discord.png");
    private static final Identifier ID = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "discord_avatar");

    private static final String LINKED = "Configs linked to this Discord.";
    private static volatile String status = "";
    /** A new click leaves the login before it behind. */
    private static volatile int attempt;
    /** In ms: as long as the Worker keeps a login, and between two questions for it. */
    private static final long TIMEOUT = 300_000, ASK = 2_000;
    private static volatile boolean stale; // a new file is waiting to be uploaded
    private static int w, h; // 0 = no texture registered (render thread only)
    private static boolean missing; // don't stat the disk every frame

    static { Layers.onRelease(Layers.Layer.GUI, DiscordAvatar::release); }

    private DiscordAvatar() {}

    public static String status() { return status.isEmpty() && Profiles.linked() ? LINKED : status; }

    public static void sync() {
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        String code = HexFormat.of().formatHex(random);
        Online.browse("/link?code=" + code);
        await(code);
    }

    /** Asks the Worker until the login in the browser is done, then links the configs to it. */
    private static void await(String code) {
        int mine = ++attempt;
        status = "Authorize in your browser...";
        Thread.ofPlatform().daemon().name("pitufos-discord").start(() -> {
            String failed = "Sync failed. Try again.";
            try {
                JsonObject user = null;
                for (long until = System.currentTimeMillis() + TIMEOUT; user == null || !user.has("id"); ) {
                    Thread.sleep(ASK);
                    if (attempt != mine) return;
                    if (System.currentTimeMillis() > until) throw new IOException("no login in the browser");
                    user = JsonParser.parseString(Online.post("/link", "{\"code\":\"" + code + "\"}", 8)).getAsJsonObject();
                }
                String url = avatarUrl(user), id = user.get("id").getAsString(), name = user.get("name").getAsString();
                failed = "Could not link the configs.";
                if (!Minecraft.getInstance().submit(() -> Profiles.link(id, name)).get()) throw new IOException("configs not linked");
                failed = "Configs linked, but no picture.";
                download(url);
                stale = true;
                status = LINKED;
            } catch (Exception e) {
                PitufosClient.LOGGER.warn("Discord sync failed: {}", e.toString());
                if (attempt == mine) status = failed;
            }
        });
    }

    /** Draws the synced picture; false if there is none. */
    public static boolean draw(GuiGraphicsExtractor c, int x, int y, int size) {
        if (stale) { stale = false; release(); }
        if (w == 0 && !load()) return false;
        MenuBatch.flush(c);
        c.blit(RenderPipelines.GUI_TEXTURED, ID, x, y, 0, 0, size, size, w, h, w, h);
        return true;
    }

    private static boolean load() {
        if (missing) return false;
        try (InputStream in = Files.newInputStream(FILE)) {
            NativeImage img = NativeImage.read(in);
            round(img);
            w = img.getWidth();
            h = img.getHeight();
            Minecraft.getInstance().getTextureManager().register(ID, new DynamicTexture(() -> "pitufos_discord", img));
            return true;
        } catch (IOException e) {
            missing = true;
            return false;
        }
    }

    private static void release() {
        if (w != 0) Minecraft.getInstance().getTextureManager().release(ID);
        w = h = 0;
        missing = false;
    }

    /** Circular mask with a 1px soft edge, matching the bundled avatar. */
    private static void round(NativeImage img) {
        float r = Math.min(img.getWidth(), img.getHeight()) / 2f;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                float cover = Math.clamp(r - (float) Math.hypot(x + 0.5f - r, y + 0.5f - r), 0f, 1f);
                int p = img.getPixel(x, y);
                img.setPixel(x, y, (Math.round((p >>> 24) * cover) << 24) | (p & 0xFFFFFF));
            }
        }
    }

    private static String avatarUrl(JsonObject user) throws IOException {
        String id = user.get("id").getAsString();
        if (!id.matches("\\d{1,20}")) throw new IOException("bad user id");
        if (!user.has("avatar") || user.get("avatar").isJsonNull()) {
            return "https://cdn.discordapp.com/embed/avatars/" + (Long.parseUnsignedLong(id) >>> 22) % 6 + ".png";
        }
        String hash = user.get("avatar").getAsString();
        if (!hash.matches("\\w{1,64}")) throw new IOException("bad avatar hash");
        return "https://cdn.discordapp.com/avatars/" + id + "/" + hash + ".png?size=64";
    }

    private static void download(String url) throws IOException, InterruptedException {
        // Write aside and move, so the render thread never reads half a file.
        Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        Files.write(tmp, HeadCache.get(url));
        Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
    }
}
