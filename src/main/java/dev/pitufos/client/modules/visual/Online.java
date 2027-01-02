package dev.pitufos.client.modules.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Lang;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Tells the Worker in cloudflare/ once a minute that the game is open, with what you show the others, and hears what
 * they show and whether the staff blocked you. When the game closes it says so, and the others see the real you again.
 * The same class in every version. {@link Cosmetics#sync} calls it once a second on the game's thread, where everything
 * but the requests runs.
 */
public final class Online {
    /** What the staff decided. {@code until}: in ms since 1970, 0 for good. The id opens the appeal; empty: not for you to know. */
    public record Sanction(String id, String reason, long until) {}

    /** Empty in development runs: they stay away from the real one. */
    static String url = FabricLoader.getInstance().isDevelopmentEnvironment() ? "" : "https://pitufos-cosmetics.pitufosclient.workers.dev";
    /** In ms: between two signs of life alone and with others around, the least time between two requests, the pause after an error, and how long what you show must stay the same. */
    // NEAR only while the socket of /watch is down, HEARD while it is up, for what a lost notice left out
    private static final long EVERY = 60_000, NEAR = 10_000, HEARD = 30_000, BETWEEN = 1_000, PAUSE = 60_000, SETTLED = 500, PING = 50_000;
    /** How many players the Worker can be asked to tell about at once. */
    private static final int WATCHED = 50;
    private static final int MOST = 100;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static boolean sending, warned, staff, connecting;
    /** Set by the socket: someone watched changed. */
    private static volatile boolean changed;
    /** Null while there is none. */
    private static WebSocket socket;
    private static String watched;
    private static long connectAt, pingAt;
    private static volatile boolean closing;
    private static Sanction sanction;
    private static long next, last, since;
    /** What the Worker has from you, and what it should have. */
    private static String sent, wanted;
    private static AccountCertificate certificate;
    /** An account Mojang does not know. It shows nothing of itself. */
    private static UUID unknown;
    /** Your account as the last {@link #tick} gave it. */
    private static UUID self;
    private static String selfToken;
    private static Executor thread;
    /** The account of the last request that arrived, for the goodbye. */
    private static volatile UUID open;

    /** Null while nobody blocks you. A block also ends when the Worker does not answer. */
    public static Sanction sanction() {
        if (sanction != null && sanction.until != 0 && System.currentTimeMillis() > sanction.until) sanction = null;
        return sanction;
    }

    /** Whether the menu shows the way to the staff panel. The panel itself asks Discord who you are. */
    public static boolean staff() { return staff; }

    public static void openStaff() { browse("/staff"); }

    public static void openAppeal() { if (sanction != null && !sanction.id.isEmpty()) browse("/appeal?id=" + sanction.id); }

    /**
     * @param mine what the Worker keeps of you: name, discord, discordName, look, dress, friends
     * @param near the players around you: a new one is asked for at once
     * @param listed everyone in the tab list
     */
    static void tick(UUID me, String token, JsonObject mine, Collection<UUID> near, Collection<UUID> listed, Executor game) {
        self = me;
        selfToken = token;
        thread = game;
        if (url.isEmpty()) return;
        long now = System.currentTimeMillis();
        String wish = me + mine.toString();
        if (!wish.equals(wanted)) {
            wanted = wish;
            since = now;
        }
        watch(now, me, near, listed, game);
        if (!sending && changed) {
            changed = false;
            next = last = 0;
        }
        if (sending || now < next) return;
        boolean stranger = false, company = false;
        for (UUID id : near) if (id.version() == 4) {
            company = true;
            stranger |= SharedCosmetics.of(id) == null;
        }
        if (!stranger && now - last < (company ? socket == null ? NEAR : HEARD : EVERY) && (wish.equals(sent) || now - since < SETTLED)) return;

        List<UUID> asked = SharedCosmetics.oldest(near, listed, MOST);
        JsonArray ids = new JsonArray();
        for (UUID id : asked) ids.add(new JsonPrimitive(AccountCertificate.plain(id)));
        mine.add("ask", ids);
        String said = mine.toString();
        sending = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return new JsonParser().parse(send(signed(me, token, said), 8)).getAsJsonObject();
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }).whenCompleteAsync((answer, error) -> {
            sending = false;
            long then = System.currentTimeMillis();
            next = then + (error == null ? BETWEEN : PAUSE);
            if (error == null) try {
                heard(answer, asked);
                sent = wish;
                last = then;
                if (open == null) Runtime.getRuntime().addShutdownHook(new Thread(Online::bye, "pitufos-bye"));
                open = me;
                warned = false;
                return;
            } catch (RuntimeException e) {
                error = e;
            }
            if (!warned) PitufosClient.LOGGER.warn("No answer from the server of the cosmetics", error);
            warned = true;
        }, game);
    }

    /** Keeps the socket of /watch open and tells it who matters here: you, those around, then the tab list. */
    private static void watch(long now, UUID me, Collection<UUID> near, Collection<UUID> listed, Executor game) {
        if (socket != null && (socket.isInputClosed() || socket.isOutputClosed())) socket = null;
        if (socket == null) {
            if (connecting || now < connectAt) return;
            connecting = true;
            connectAt = now + PAUSE;
            HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5)).buildAsync(URI.create(url.replaceFirst("^http", "ws") + "/watch"), new WebSocket.Listener() {
                @Override public CompletionStage<?> onText(WebSocket from, CharSequence data, boolean end) {
                    changed = true;
                    from.request(1);
                    return null;
                }

                @Override public void onError(WebSocket from, Throwable error) { from.abort(); }
            }).whenCompleteAsync((made, error) -> {
                connecting = false;
                socket = made;
                watched = null;
            }, game);
            return;
        }
        Set<UUID> all = new LinkedHashSet<>();
        all.add(me);
        all.addAll(near);
        all.addAll(listed);
        JsonArray ids = new JsonArray();
        all.stream().filter(id -> id.version() == 4).limit(WATCHED).map(AccountCertificate::plain).sorted().forEach(id -> ids.add(new JsonPrimitive(id)));
        String text = ids.toString();
        if (!text.equals(watched)) {
            watched = text;
            socket.sendText(text, true).exceptionally(e -> { watched = null; return null; });
        } else if (now >= pingAt) {
            pingAt = now + PING;
            socket.sendPing(ByteBuffer.allocate(0));
        }
    }

    private static void heard(JsonObject answer, List<UUID> asked) {
        staff = answer.get("staff").getAsBoolean();
        JsonElement block = answer.get("sanction");
        if (block.isJsonNull()) sanction = null;
        else {
            JsonObject o = block.getAsJsonObject();
            String id = o.get("id").getAsString(), reason = o.get("reason").getAsString();
            sanction = new Sanction(id.matches("[0-9a-f-]{36}") ? id : "", reason.length() > 200 ? reason.substring(0, 200) : reason, o.get("until").getAsLong());
        }
        SharedCosmetics.heard(answer.getAsJsonObject("looks"), asked);
    }

    /** The body of a POST /sync, with the proof that you wrote it if Mojang knows your account. */
    private static synchronized String signed(UUID me, String token, String said) throws Exception {
        if (me.version() == 4 && !me.equals(unknown)) try {
            if (certificate == null || !certificate.fits(me)) certificate = AccountCertificate.request(HTTP, me, token);
            return certificate.sign(said);
        } catch (CertificateException e) {
            unknown = me;
            PitufosClient.LOGGER.info("Others do not see your cosmetics: {}", e.getMessage());
        }
        return bare(me, said);
    }

    private static String bare(UUID me, String said) {
        JsonObject bare = new JsonObject();
        bare.addProperty("uuid", AccountCertificate.plain(me));
        bare.addProperty("look", said);
        return bare.toString();
    }

    /**
     * Asks for something about the shared configs, see configs.js of the Worker. {@code done} gets the answer and "", or
     * null and what went wrong in the words of the menu, on the game's thread.
     */
    public static void configs(JsonObject said, boolean proof, BiConsumer<JsonObject, String> done) {
        UUID me = self;
        String token = selfToken, text = said.toString();
        if (url.isEmpty() || me == null) {
            done.accept(null, Lang.tr("No connection"));
            return;
        }
        CompletableFuture.supplyAsync(() -> {
            try {
                return new JsonParser().parse(post("/configs", proof ? signed(me, token, text) : bare(me, text), 15)).getAsJsonObject();
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }).whenCompleteAsync((answer, error) -> {
            if (error == null) {
                done.accept(answer, "");
                return;
            }
            PitufosClient.LOGGER.warn("No answer about the shared configs", error);
            String why = String.valueOf(error.getMessage());
            done.accept(null, Lang.tr(why.contains("HTTP 400") ? "Use a name of 3-20 characters" : why.contains("HTTP 403") ? "Only for Minecraft accounts" : why.contains("HTTP 404") ? "This config is gone"
                : why.contains("HTTP 409") ? "You share 10 configs already" : "No connection"));
        }, thread);
    }

    private static String send(String body, int seconds) throws IOException, InterruptedException {
        if (closing) throw new IOException("the game closes");
        return post("/sync", body, seconds);
    }

    /** A request to the Worker, off the game's thread. */
    public static String post(String path, String body, int seconds) throws IOException, InterruptedException {
        if (url.isEmpty()) throw new IOException("no server in a development run");
        var answer = HTTP.send(HttpRequest.newBuilder(URI.create(url + path)).timeout(Duration.ofSeconds(seconds)).header("User-Agent", "PitufosClient")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() != 200) throw new IOException("HTTP " + answer.statusCode() + ": " + answer.body());
        return answer.body();
    }

    /** The last thing before the game is gone. Without it (a crash, a killed process) the Worker drops you after two and a half minutes. */
    private static void bye() {
        closing = true;
        try {
            // a certificate that is there needs no token
            post("/sync", signed(open, "", "{\"bye\":true}"), 3);
        } catch (Exception e) {
            // nobody is left to read a log
        }
    }

    /** Opens a page of the Worker in the browser of the player. */
    public static void browse(String page) {
        if (url.isEmpty()) return;
        String os = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT), at = url + page;
        try {
            (os.contains("win") ? new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", at) : new ProcessBuilder(os.contains("mac") ? "open" : "xdg-open", at)).start();
        } catch (IOException e) {
            PitufosClient.LOGGER.warn("Could not open {}", at, e);
        }
    }

    private Online() {}
}
