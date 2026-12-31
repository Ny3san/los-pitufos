package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.pitufos.client.PitufosClient;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The cosmetics that players of the client show each other, through the Worker in cosmetics-worker/. The same class in every
 * version. {@link Cosmetics} calls it once a second on the game's thread, where everything but the requests runs.
 */
final class SharedCosmetics {
    static final String[] SLOTS = {"Hat", "Face", "Back"};
    static final int BACK = 2;
    /** Empty in development runs: they stay away from the real one. */
    static String url = FabricLoader.getInstance().isDevelopmentEnvironment() ? "" : "https://pitufos-cosmetics.pitufosclient.workers.dev";
    private static final String NOTHING = "{\"worn\":[\"None\",\"None\",\"None\"],\"colors\":null,\"size\":100,\"wingSpeed\":100,\"hideCape\":false}";
    /** In ms: how old a look may get, the least time between two questions, the pause after an error, and how long yours must stay the same. */
    private static final long FRESH = 300_000, BETWEEN = 10_000, PAUSE = 300_000, SETTLED = 3_000;
    private static final int MOST = 100;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static final Map<UUID, Wearer> known = new HashMap<>();
    private static boolean asking, sending, failed, told;
    /** An account Mojang does not know: it cannot share in this run of the game. */
    private static UUID refused;
    private static long nextAsk, nextSend, since;
    /** What the Worker has from this run of the game, and what it should have. */
    private static String sent, wanted;
    private static AccountCertificate certificate;

    /** What someone wears, and how it moves. */
    static final class Wearer {
        final CosmeticModel[] worn = new CosmeticModel[SLOTS.length];
        /** Null: as the model is drawn. */
        final Integer[] colors = new Integer[SLOTS.length];
        float size = 1;
        double wingSpeed = 1;
        boolean hideCape;
        final CosmeticModel.Motion motion = new CosmeticModel.Motion();
        /** What each slot wore in the last frame, and since when: a new piece settles into place. */
        private final CosmeticModel[] before = new CosmeticModel[SLOTS.length];
        private final long[] since = new long[SLOTS.length];
        private long checked;

        /** How far the piece of a slot is still closed. */
        float folded(int slot) {
            long now = System.nanoTime();
            if (worn[slot] != before[slot]) since[slot] = now;
            before[slot] = worn[slot];
            float open = 1 - Math.min(1, (now - since[slot]) / 6e8f);
            return open * open * open;
        }

        boolean coversCape() { return hideCape && worn[BACK] != null; }

        /** Models this version does not have stay away, and nobody is larger than the sliders allow. */
        private void read(JsonObject look) {
            for (int i = 0; i < SLOTS.length; i++) {
                CosmeticModel m = look == null ? null : CosmeticModel.of(look.getAsJsonArray("worn").get(i).getAsString());
                worn[i] = m != null && m.slot.equals(SLOTS[i]) ? m : null;
                JsonElement color = look == null ? null : look.get("colors");
                colors[i] = color instanceof JsonArray all ? (Integer) (0xFF000000 | Integer.parseInt(all.get(i).getAsString().substring(1), 16)) : null;
            }
            if (look == null) return;
            size = Math.max(50, Math.min(150, look.get("size").getAsInt())) / 100f;
            wingSpeed = Math.max(0, Math.min(300, look.get("wingSpeed").getAsInt())) / 100d;
            hideCape = look.get("hideCape").getAsBoolean();
        }
    }

    /** Null while nothing is known of the player. */
    static Wearer of(UUID player) { return known.get(player); }

    static void clear() { known.clear(); }

    /** Looks up the players it does not know yet. Bots and players without a Mojang account have no uuid of version 4. */
    static void ask(List<UUID> players, Executor game) {
        long now = System.currentTimeMillis();
        if (url.isEmpty() || asking || now < nextAsk) return;
        known.values().removeIf(w -> now - w.checked > 2 * FRESH);
        List<UUID> asked = new ArrayList<>();
        for (UUID id : players) {
            Wearer w = known.get(id);
            if (id.version() == 4 && (w == null || now - w.checked > FRESH) && asked.size() < MOST) asked.add(id);
        }
        if (asked.isEmpty()) return;
        asking = true;
        nextAsk = now + BETWEEN;
        String ids = String.join(",", asked.stream().map(AccountCertificate::plain).toList());
        CompletableFuture.supplyAsync(() -> {
            try {
                return new JsonParser().parse(send(HttpRequest.newBuilder(URI.create(url + "/looks?ids=" + ids)).GET(), 200)).getAsJsonObject();
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }).whenCompleteAsync((looks, error) -> {
            asking = false;
            if (error != null) {
                nextAsk = System.currentTimeMillis() + PAUSE;
                PitufosClient.LOGGER.warn("No shared cosmetics", error);
                return;
            }
            for (UUID id : asked) {
                Wearer w = known.computeIfAbsent(id, i -> new Wearer());
                w.checked = System.currentTimeMillis();
                try {
                    w.read(looks.getAsJsonObject(AccountCertificate.plain(id)));
                } catch (RuntimeException e) {
                    w.read(null);
                    PitufosClient.LOGGER.warn("Broken cosmetics of {}", id, e);
                }
            }
        }, game);
    }

    /**
     * Keeps the Worker at what you share; null: nothing.
     * shortcut: someone who stops sharing and closes the game before being in a world again stays visible until the next
     * change; ask the Worker at the start if that matters.
     */
    static void share(UUID player, String token, String look, Executor game) {
        if (url.isEmpty() || look == null && sent == null || player.equals(refused)) return;
        String body = look == null ? NOTHING : look, wish = player + body;
        long now = System.currentTimeMillis();
        if (!wish.equals(wanted)) {
            wanted = wish;
            since = now;
        }
        if (wish.equals(sent) || sending || now < nextSend || now - since < SETTLED) return;
        sending = true;
        CompletableFuture.runAsync(() -> {
            try {
                if (certificate == null || !certificate.fits(player)) certificate = AccountCertificate.request(HTTP, player, token);
                send(HttpRequest.newBuilder(URI.create(url + "/look")).PUT(HttpRequest.BodyPublishers.ofString(certificate.sign(body))), 204);
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }).whenCompleteAsync((nothing, error) -> {
            sending = false;
            nextSend = System.currentTimeMillis() + (error == null ? BETWEEN : PAUSE);
            if (error == null) {
                sent = wish;
                return;
            }
            if (error.getCause() instanceof CertificateException) {
                refused = player;
                PitufosClient.LOGGER.info("The cosmetics are not shared: {}", error.getCause().getMessage());
                return;
            }
            failed = true;
            PitufosClient.LOGGER.warn("Could not share the cosmetics", error);
        }, game);
    }

    /** True once per run of the game, after a failed {@link #share}. */
    static boolean failed() {
        boolean tell = failed && !told;
        told |= failed;
        return tell;
    }

    private static String send(HttpRequest.Builder request, int expected) throws IOException, InterruptedException {
        var answer = HTTP.send(request.timeout(Duration.ofSeconds(8)).header("User-Agent", "PitufosClient").build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() != expected) throw new IOException("HTTP " + answer.statusCode() + ": " + answer.body());
        return answer.body();
    }

    private SharedCosmetics() {}
}
