package dev.pitufos.client.modules.visual;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns what the user typed (player name, skin link, texture hash or PNG file) into skin PNG bytes. */
final class SkinSource {
    private static final String MOJANG = "https://api.mojang.com/users/profiles/minecraft/%s";
    private static final String PLAYER = "https://sessionserver.mojang.com/session/minecraft/profile/%s";
    private static final Pattern UUID_FIELD = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"");
    private static final Pattern TEXTURES_VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([A-Za-z0-9+/=]+)\"");
    private static final Pattern SKIN_URL = Pattern.compile("\"SKIN\"\\s*:\\s*\\{\\s*\"url\"\\s*:\\s*\"([^\"]+)\"");
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();
    static final String TEXTURES = "https://textures.minecraft.net/texture/";
    private static final Pattern NAME = Pattern.compile("\\w{1,16}");
    private static final Pattern HASH = Pattern.compile("(?<![0-9a-f])[0-9a-f]{50,64}(?![0-9a-f])");
    private static final Pattern PROFILE = Pattern.compile("(?:namemc\\.com/profile/|crafty\\.gg/@)(\\w{1,16})(?![\\w-])");
    private static final Pattern NAMEMC_SKIN = Pattern.compile("namemc\\.com/skin/([0-9a-f]{16})");
    /** A player name, an https/http address or a file: address. Throws with a message for the menu. */
    static String parse(String in) {
        if (NAME.matcher(in).matches()) return in;
        Matcher m;
        if ((m = HASH.matcher(in)).find()) return TEXTURES + m.group();
        if ((m = PROFILE.matcher(in)).find()) return m.group(1);
        if ((m = NAMEMC_SKIN.matcher(in)).find()) return "https://s.namemc.com/i/" + m.group(1) + ".png";
        if (in.startsWith("https://") || in.startsWith("http://")) return in;
        // Windows' "Copy as path" adds quotes. Path.of throws the same exception type on bad characters.
        Path file = Path.of(in.replace("\"", ""));
        if (!Files.isRegularFile(file)) throw new IllegalArgumentException("Not a player name, link or PNG file");
        return file.toUri().toString();
    }
    static byte[] download(String in) throws Exception { return read(address(in)); }

    /** Where the PNG is: a file: or a web address. Asks Mojang for the skin of a player. */
    static String address(String in) throws Exception {
        String source = parse(in);
        if (source.startsWith("file:")) return source;
        if (!source.contains("/")) return skinUrl(uuidOf(source));
        if (!source.contains("crafty.gg/") || !source.contains("/skins/")) return source;
        // The page of a crafty.gg skin names its texture before any other one.
        Matcher m = HASH.matcher(new String(get(source), StandardCharsets.UTF_8));
        if (!m.find()) throw new IllegalArgumentException("No skin on that crafty.gg page");
        return TEXTURES + m.group();
    }

    static byte[] read(String address) throws Exception {
        return address.startsWith("file:") ? Files.readAllBytes(Path.of(java.net.URI.create(address))) : get(address);
    }

    /** The hash of a texture on Mojang's server, null for a picture from elsewhere. */
    static String hash(String address) {
        String hash = address.startsWith(TEXTURES) ? address.substring(TEXTURES.length()) : "";
        return HASH.matcher(hash).matches() ? hash : null;
    }

    static byte[] get(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(8))
            .header("User-Agent", "PitufosClient")
            .GET()
            .build();
        HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode() + " for " + url);
        return res.body();
    }
    /** Mojang name -> UUID lookup (undashed). Throws if the name has no account. */
    private static String uuidOf(String key) throws IOException, InterruptedException {
        String json = new String(get(String.format(MOJANG, key)), StandardCharsets.UTF_8);
        Matcher m = UUID_FIELD.matcher(json);
        if (!m.find()) throw new IOException("no UUID for " + key);
        return m.group(1);
    }
    /** UUID -> skin texture URL, read from the base64 "textures" property of the profile. */
    private static String skinUrl(String uuid) throws IOException, InterruptedException {
        String profile = new String(get(String.format(PLAYER, uuid)), StandardCharsets.UTF_8);
        Matcher v = TEXTURES_VALUE.matcher(profile);
        if (!v.find()) throw new IOException("no textures for " + uuid);
        String textures = new String(Base64.getDecoder().decode(v.group(1)), StandardCharsets.UTF_8);
        Matcher s = SKIN_URL.matcher(textures);
        if (!s.find()) throw new IOException("no skin for " + uuid);
        return s.group(1).replace("http://", "https://");
    }

    private SkinSource() {}
}
