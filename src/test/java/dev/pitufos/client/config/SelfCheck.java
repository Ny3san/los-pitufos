package dev.pitufos.client.config;

import dev.pitufos.client.modules.DrDonut.DonutText;
import dev.pitufos.client.modules.DrDonut.RegionMap;
import dev.pitufos.client.modules.DrDonut.Want;
import java.util.List;
import dev.pitufos.client.text.Censor;
import dev.pitufos.client.gui.MenuCheck;
import dev.pitufos.client.modules.combat.CombatCheck;
import dev.pitufos.client.modules.movement.SprintCheck;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Lightweight regression checks run by {@code gradlew check}. */
public final class SelfCheck {
    /** What the DonutSMP modules read from chat, menus and coordinates. */
    private static void donut() {
        equal("your orders (page 1)", DonutText.plain("§6ʏᴏᴜʀ  ᴏʀᴅᴇʀꜱ §7(ᴘᴀɢᴇ 1)"));
        equal(1_500_000L, DonutText.typed("$1.5M"));
        equal(12_500L, DonutText.typed("12,500"));
        equal(-1L, DonutText.typed("5 diamonds"));
        equal(2_000_000_000.0, DonutText.money("Price: $2b"));
        equal(100_000.0, DonutText.step("Price: $1.5M"));
        equal(1.0, DonutText.step("Amount: 64"));
        equal("$1.25m", DonutText.shorten(1_250_000));
        equal("$20", DonutText.shorten(20));
        equal(2600L, DonutText.wait("you need to wait another 2.5 seconds before using this"));
        equal(0L, DonutText.wait("you listed 1 diamond"));
        equal(2 * 1440 + 3 * 60 + 10, DonutText.minutes("expires in 2d 3h 10m"));
        equal(5, DonutText.level("V"));
        equal(0, DonutText.level("sharpness"));

        equal(List.of(new Want("diamond_sword", Map.of("sharpness", 5, "fireaspect", 2), 2_500_000), new Want("netherite_ingot", Map.of(), 1_200_000)),
            Want.parse("diamond_sword sharpness 5 fire_aspect II = 2.5m, Netherite Ingot = $1.2m, elytra, elytra = much"));

        equal("9 · EU Central", RegionMap.name(RegionMap.cell(-75_001 + 25_000, 25_001)));
        equal("82 · Oceania", RegionMap.name(RegionMap.cell(-225_000, -225_000)));
        equal(-1, RegionMap.cell(225_000, 0));
    }

    /** The tones of the Custom theme against Java's own HSB, one step of rounding apart at most. */
    private static void tones() {
        for (int rgb : new int[] {0x000000, 0xFFFFFF, 0x382C36, 0xFF3FA4, 0x1E90FF, 0xB3B300, 0x010000}) {
            float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16, rgb >> 8 & 255, rgb & 255, null);
            near(java.awt.Color.HSBtoRGB(hsb[0], hsb[1] * 0.382f, 0.81f), GuiSettings.light(rgb));
            near(java.awt.Color.HSBtoRGB(hsb[0], hsb[1], hsb[2] * 0.382f), GuiSettings.dark(rgb));
        }
    }

    /** The slider: flat, as drawn, strongest. */
    private static void gradient() {
        int top = 0x69102030, bottom = 0xB4010203;
        GuiSettings.GRADIENT.set(0.0);
        equal(bottom, GuiSettings.gradientTop(top, bottom));
        GuiSettings.GRADIENT.set(50.0);
        equal(top, GuiSettings.gradientTop(top, bottom));
        GuiSettings.GRADIENT.set(100.0);
        equal(0xD7, GuiSettings.gradientTop(top, bottom) >>> 24);
        GuiSettings.GRADIENT.reset();
    }

    private static void near(int expected, int actual) {
        for (int shift = 0; shift < 32; shift += 8)
            if (Math.abs((expected >>> shift & 255) - (actual >>> shift & 255)) > 1)
                throw new AssertionError("expected " + Integer.toHexString(expected) + " but got " + Integer.toHexString(actual));
    }

    public static void main(String[] args) throws Exception {
        turns();
        certificate();
        tones();
        gradient();

        Pattern name = Pattern.compile(Censor.name("Steve"));
        equal("<***> hi Steve2 and ***.", name.matcher("<Steve> hi Steve2 and Steve.").replaceAll("***"));

        // the name is split over two colours; the text around it keeps its own
        Component split = Component.literal("a St").withStyle(ChatFormatting.RED).append(Component.literal("eve b").withStyle(ChatFormatting.BLUE));
        equal("a *** b", Censor.replace(split, name, m -> "***", s -> s).getString());
        equal("Rank ***", Censor.replace(Component.literal("Rank Ste\u00A74ve"), name, m -> "***", s -> s).getString());

        dev.pitufos.client.modules.misc.NameCheck.run();
        dev.pitufos.client.modules.misc.RoleCheck.run();
        dev.pitufos.client.modules.DrDonut.StaffCheck.run();

        Map<String, Profiles.Info> profiles = new LinkedHashMap<>();
        profiles.put("Default", new Profiles.Info(""));
        profiles.put("Any", new Profiles.Info("example.net"));
        profiles.put("Pvp", new Profiles.Info("pvp.example.net"));
        equal("Any", Profiles.match(profiles, "mc.example.net:25565"));
        equal("Pvp", Profiles.match(profiles, "eu.pvp.example.net"));
        equal("Pvp", Profiles.match(profiles, "pvp.example.net:25565"));
        equal("Default", Profiles.match(profiles, "other.org"));
        equal("You can't add yourself", Friends.add("sTeVe", "Steve"));
        equal(null, Friends.add("Alex", "Steve"));
        equal("Already in your friends list", Friends.add("alex", "Steve"));
        equal(1, Friends.save().size());
        equal(true, Friends.has("ALEX"));
        Friends.find("ALEX").alias = "Boss";
        Friends.compile();
        equal("<Boss> alexa and Boss", Friends.rename(Component.literal("<Alex> alexa and al\u00A74ex")).getString());
        Friends.find("Alex").on = false;
        equal(false, Friends.has("Alex"));
        var saved = Friends.save();
        saved.add("OldFormat");
        Friends.load(saved, "Steve");
        equal("Boss false", Friends.find("Alex").alias + " " + Friends.find("Alex").on);
        equal(true, Friends.has("oldformat"));
        Friends.USE.toggle();
        equal(false, Friends.has("OldFormat"));
        Friends.USE.toggle();
        Friends.remove("alex");
        equal(null, Friends.find("Alex"));
        Friends.remove("OldFormat");
        files();
        account();
        SprintCheck.run();
        dev.pitufos.client.modules.visual.CosmeticCheck.run();
        CombatCheck.run();
        MenuCheck.run();
        donut();
        System.out.println("Self-check passed.");
    }

    /** A broken file is set aside; one the disk refuses to read (a folder here) is neither moved nor overwritten. */
    private static void files() throws IOException {
        Path dir = Files.createTempDirectory("pitufos-check"), broken = dir.resolve("broken.json"), locked = dir.resolve("locked.json");
        JsonObject json = new JsonObject();
        json.addProperty("a", 1);
        Files.writeString(broken, "{ not json");
        equal(null, JsonFiles.read(broken));
        equal(true, Files.exists(dir.resolve("broken.json.corrupt")) && !Files.exists(broken));
        equal(true, JsonFiles.write(broken, json));
        equal(json, JsonFiles.read(broken));
        Files.createDirectory(locked);
        equal(null, JsonFiles.read(locked));
        equal(false, JsonFiles.write(locked, json));
        equal(true, Files.isDirectory(locked));
        Files.delete(locked);
        equal(null, JsonFiles.read(locked));
        equal(true, JsonFiles.write(locked, json));
        for (String name : new String[] {"broken.json", "broken.json.corrupt", "locked.json"}) Files.delete(dir.resolve(name));
        Files.delete(dir);
    }

    /** Two game folders go into one account: nothing is overwritten, nothing comes twice, and the folders keep their files. */
    private static void account() throws IOException {
        Path root = Files.createTempDirectory("pitufos-check"), a = root.resolve("a"), b = root.resolve("b"), account = root.resolve("account");
        put(a, "profiles/Default", "{v:1}");
        put(a, "profiles/Pvp", "{v:2}");
        put(a, "live", "{v:3}");
        put(a, "profiles", "{live:'Pvp',active:'Pvp',friends:[{name:'Alex'}],profiles:{Pvp:{address:'x.net',tag:''}}}");
        Account.take(a, account);
        for (String same : List.of("profiles/Default", "profiles/Pvp", "live", "profiles")) equal(get(a, same), get(account, same));

        put(b, "profiles/Default", "{v:1}");
        put(b, "profiles/Pvp", "{v:20}");
        put(b, "profiles/Sword", "{v:30}");
        put(b, "live", "{v:40}");
        put(b, "profiles", "{live:'Pvp',friends:['alex','Bob'],profiles:{Pvp:{address:'y.net',tag:''},Sword:{address:'z.net',tag:''}}}");
        for (int i = 0; i < 2; i++) Account.take(b, account); // the second time does nothing
        try (var files = Files.list(account.resolve("profiles"))) { equal(5L, files.count()); }
        equal("{\"v\":2} {\"v\":20} {\"v\":40} {\"v\":30}",
            get(account, "profiles/Pvp") + " " + get(account, "profiles/Pvp 2") + " " + get(account, "profiles/Pvp 3") + " " + get(account, "profiles/Sword"));
        JsonObject index = get(account, "profiles");
        equal("[{\"name\":\"Alex\"},\"Bob\"]", index.get("friends").toString());
        equal("x.net", index.getAsJsonObject("profiles").getAsJsonObject("Pvp").get("address").getAsString());
        equal("z.net", index.getAsJsonObject("profiles").getAsJsonObject("Sword").get("address").getAsString());
        equal("Pvp", index.get("active").getAsString());
        equal("{\"v\":20}", get(b, "profiles/Pvp").toString());
        Path other = root.resolve("other");
        Account.take(a, other); // it belongs to the first account
        equal(false, Files.exists(other));

        try (var files = Files.walk(root)) { for (Path f : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(f); }
    }

    /** Signs a look with a certificate made here; the test in cloudflare/ reads the file. */
    private static void certificate() throws Exception {
        var id = java.util.UUID.randomUUID();
        var keys = java.security.KeyPairGenerator.getInstance("RSA");
        keys.initialize(4096);
        var mojang = keys.generateKeyPair();
        keys.initialize(2048);
        var own = keys.generateKeyPair();
        var expires = java.time.Instant.now().plusSeconds(86400);
        byte[] open = own.getPublic().getEncoded();
        var claim = java.security.Signature.getInstance("SHA1withRSA");
        claim.initSign(mojang.getPrivate());
        claim.update(java.nio.ByteBuffer.allocate(24 + open.length).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).putLong(expires.toEpochMilli()).put(open).array());
        // as Mojang writes them: base64 in lines
        var lines = java.util.Base64.getMimeEncoder(76, new byte[] {'\n'});
        JsonObject pair = new JsonObject(), answer = new JsonObject(), out = new JsonObject();
        pair.addProperty("privateKey", "-----BEGIN RSA PRIVATE KEY-----\n" + lines.encodeToString(own.getPrivate().getEncoded()) + "\n-----END RSA PRIVATE KEY-----\n");
        pair.addProperty("publicKey", "-----BEGIN RSA PUBLIC KEY-----\n" + lines.encodeToString(open) + "\n-----END RSA PUBLIC KEY-----\n");
        answer.add("keyPair", pair);
        answer.addProperty("publicKeySignatureV2", java.util.Base64.getEncoder().encodeToString(claim.sign()));
        answer.addProperty("expiresAt", expires.toString());
        out.addProperty("request", new dev.pitufos.client.modules.visual.AccountCertificate(id, answer.toString())
            .sign("{\"name\":\"Steve\",\"discord\":null,\"discordName\":null,\"look\":" + "{\"worn\":[\"Top Hat\",\"None\",\"Angel Wings\"],\"colors\":null,\"size\":100,\"wingSpeed\":100,\"hideCape\":true}" + ",\"dress\":null,\"friends\":[],\"ask\":[]}"));
        out.addProperty("mojang", java.util.Base64.getEncoder().encodeToString(mojang.getPublic().getEncoded()));
        Files.writeString(Files.createDirectories(Path.of("build")).resolve("cosmetics-request.json"), out.toString());
    }

    private static void put(Path dir, String file, String json) { equal(true, JsonFiles.write(dir.resolve(file + ".json"), JsonParser.parseString(json).getAsJsonObject())); }

    private static JsonObject get(Path dir, String file) { return JsonFiles.read(dir.resolve(file + ".json")); }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("expected " + expected + " but got " + actual);
    }

    /** A turn grows, shrinks and arrives; Aim Assist never beats the hand, and lets go when it pulls away. */
    private static void turns() {
        for (float[] turn : new float[][] {{5, 1}, {45, 4}, {90, 4}, {180, 5}}) {
            float left = turn[0], before = 0;
            int ticks = 0;
            for (; left > 0 && ticks < 20; ticks++) left -= before = dev.pitufos.client.rotation.Rotations.step(left, before);
            equal((int) turn[1], ticks);
        }
        var pull = new dev.pitufos.client.rotation.AimPull();
        long now = System.nanoTime();
        double left = 30, helped = 0;
        for (int i = 0; i < 100; i++) {
            pull.frame(now += 10_000_000, left, 0, 0.1, 0, 120, 0, true, 0);
            equal(true, pull.yaw >= 0 && pull.yaw <= 0.1001);
            helped += pull.yaw;
            left -= 0.1 + pull.yaw;
        }
        equal(true, helped > 5 && left > 0);
        for (int i = 0; i < 20; i++) {
            pull.frame(now += 10_000_000, left += 0.1, 0, -0.1, 0, 120, 0, true, 0);
            equal(0.0, pull.yaw);
        }
        equal(true, pull.released(now));
        pull.frame(now += 50_000_000, left, 0, 0, 0, 120, 0, false, 0);
        equal(0.0, pull.yaw);
        equal(false, pull.released(now + 400_000_000));
    }
}
