package dev.pitufos.client.modules.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * The key pair Mojang gives an account for its chat, with Mojang's signature: it shows the Worker in cosmetics-worker/ who
 * writes, without the access token. The same class in every version; 1.8.9 itself has none.
 */
public final class AccountCertificate {
    private static final String SOURCE = "https://api.minecraftservices.com/player/certificates";
    private final UUID id;
    private final PrivateKey secret;
    private final String open, mojang;
    private final long expires;

    /** @param json Mojang's answer */
    public AccountCertificate(UUID id, String json) throws GeneralSecurityException {
        JsonObject all = new JsonParser().parse(json).getAsJsonObject(), pair = all.getAsJsonObject("keyPair");
        this.id = id;
        secret = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(bare(pair.get("privateKey").getAsString()))));
        open = bare(pair.get("publicKey").getAsString());
        mojang = bare(all.get("publicKeySignatureV2").getAsString());
        expires = Instant.parse(all.get("expiresAt").getAsString()).toEpochMilli();
    }

    /** The token goes to Mojang only. Throws a CertificateException if it is not one of a real account. */
    static AccountCertificate request(HttpClient http, UUID id, String token) throws IOException, InterruptedException, GeneralSecurityException {
        var answer = http.send(HttpRequest.newBuilder(URI.create(SOURCE)).timeout(Duration.ofSeconds(8))
            .header("Authorization", "Bearer " + token).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() == 401 || answer.statusCode() == 403) throw new CertificateException("Mojang does not know this account: HTTP " + answer.statusCode());
        if (answer.statusCode() != 200) throw new IOException("Mojang gives this account no certificate: HTTP " + answer.statusCode());
        return new AccountCertificate(id, answer.body());
    }

    boolean fits(UUID player) { return id.equals(player) && System.currentTimeMillis() < expires - 60_000; }

    /** The body of a POST /sync. */
    public String sign(String look) throws GeneralSecurityException {
        Signature own = Signature.getInstance("SHA256withRSA");
        own.initSign(secret);
        own.update(("pitufos-cosmetics:" + look).getBytes(StandardCharsets.UTF_8));
        JsonObject out = new JsonObject();
        out.addProperty("uuid", plain(id));
        out.addProperty("expires", expires);
        out.addProperty("key", open);
        out.addProperty("keySignature", mojang);
        out.addProperty("look", look);
        out.addProperty("signature", Base64.getEncoder().encodeToString(own.sign()));
        return out.toString();
    }

    static String plain(UUID id) { return id.toString().replace("-", ""); }

    /** The base64 of a key without the lines around it. */
    private static String bare(String pem) { return pem.replaceAll("-----[^-]+-----|\\s", ""); }
}
