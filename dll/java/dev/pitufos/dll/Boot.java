package dev.pitufos.dll;

import dev.pitufos.client.PitufosClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;

/** Starts the mod inside a running game. The native side defines only this class and {@link Libraries}, then calls {@link #start}. */
public final class Boot {
    public static final int GET = 0, PUT = 1, GET_STATIC = 2, PUT_STATIC = 3, CALL = 4, CALL_STATIC = 5;

    /** JVMTI RedefineClasses. Null, or the reason why the JVM refused. */
    private static native String redefine(Class<?>[] classes, byte[][] bytes);
    /** The classes as they are in the game now, with the changes of other mods. Null where the JVM gave none. */
    private static native byte[][] current(Class<?>[] classes);
    /** Defines a class in the class loader of the game. */
    private static native Class<?> define(String name, ClassLoader loader, byte[] bytes);
    /** Connects the Rust functions. */
    private static native void link(Class<?> natives);

    /** Runs on the injected thread. {@code payload} is a zip: mod/ the classes of the mod, lib/ the weaver, assets/ the resource pack. */
    public static void start(ByteBuffer payload) throws Throwable {
        Map<String, byte[]> mod = new HashMap<>(), libraries = new HashMap<>(), assets = new HashMap<>();
        byte[] all = new byte[payload.remaining()];
        payload.get(all);
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(all))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String name = entry.getName();
                byte[] bytes = zip.readAllBytes();
                if (name.startsWith("mod/")) mod.put(name.substring(4), bytes);
                else if (name.startsWith("lib/")) libraries.put(name.substring(4), bytes);
                else assets.put(name, bytes);
            }
        }

        // other mods still change classes while the game starts
        Minecraft game;
        while ((game = Minecraft.getInstance()) == null || !game.isGameLoadFinished()) Thread.sleep(100);
        Minecraft client = game;

        ClassLoader loader = Boot.class.getClassLoader();
        Class<?> weaver = new Libraries(libraries, loader).loadClass("dev.pitufos.weaver.Weaver");
        List<Class<?>> targets = new ArrayList<>();
        for (Object name : (List<?>) weaver.getMethod("targets", Map.class).invoke(null, mod)) targets.add(Class.forName(((String) name).replace('/', '.'), false, loader));
        byte[][] now = current(targets.toArray(Class<?>[]::new));
        Map<String, byte[]> changed = new HashMap<>();
        for (int i = 0; i < now.length; i++) {
            if (now[i] == null) throw new IllegalStateException("The JVM did not show " + targets.get(i).getName());
            changed.put(targets.get(i).getName().replace('.', '/'), now[i]);
        }
        Function<String, byte[]> source = name -> changed.containsKey(name) ? changed.get(name) : original(loader, name);
        Object[] woven = (Object[]) weaver.getMethod("weave", Map.class, Function.class).invoke(null, mod, source);

        String[] names = (String[]) woven[0];
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals("dev/pitufos/dll/Boot") || names[i].startsWith("dev/pitufos/dll/Libraries")) continue;
            Class<?> defined = define(names[i], loader, ((byte[][]) woven[1])[i]);
            if (names[i].equals("dev/pitufos/client/nativelib/Native")) link(defined);
        }
        List<Class<?>> classes = new ArrayList<>();
        for (String name : (String[]) woven[2]) classes.add(Class.forName(name.replace('/', '.'), false, loader));

        CompletableFuture<Void> done = new CompletableFuture<>();
        client.execute(() -> {
            try {
                install(client, assets, classes, (byte[][]) woven[3]);
                for (String note : (String[]) woven[4]) PitufosClient.LOGGER.warn("Hook without a place, another mod changed that code: {}", note);
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get();
    }

    /** The class file, empty when Mixin wrote the class while the game ran, null when there is none. */
    private static byte[] original(ClassLoader loader, String name) {
        try (InputStream in = loader.getResourceAsStream(name + ".class")) {
            if (in != null) return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!name.startsWith("com/llamalad7/") && !name.startsWith("org/spongepowered/")) return null;
        try {
            Class.forName(name.replace('/', '.'), false, loader);
            return new byte[0];
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    /** On the game thread: the mod first, the hooks after it, so no hook runs without the mod. */
    private static void install(Minecraft client, Map<String, byte[]> assets, List<Class<?>> classes, byte[][] patched) throws Exception {
        new PitufosClient().onInitializeClient();
        String error = redefine(classes.toArray(Class<?>[]::new), patched);
        if (error != null) throw new IllegalStateException(error);

        PackRepository packs = client.getResourcePackRepository();
        Field sources = field(PackRepository.class, "sources");
        @SuppressWarnings("unchecked") var all = new LinkedHashSet<>((Set<RepositorySource>) sources.get(packs));
        all.add(MemoryPack.source(assets));
        sources.set(packs, all);
        client.reloadResourcePacks();

        var connection = client.getConnection();
        if (connection != null) {
            ClientCommands.rebuild(connection);
            ClientCommands.addTo(connection);
        }
        PitufosClient.LOGGER.info("Injected: {} game classes changed", classes.size());
    }

    /** Bootstrap for members the caller may not access by itself; the weaver writes these calls. The JIT inlines them like normal ones. */
    public static CallSite member(MethodHandles.Lookup caller, String name, MethodType type, String owner, String descriptor, int kind) throws Exception {
        ClassLoader loader = caller.lookupClass().getClassLoader();
        Class<?> in = Class.forName(owner.replace('/', '.'), false, loader);
        MethodHandle handle;
        if (kind < CALL) {
            Field field = field(in, name);
            handle = kind == GET || kind == GET_STATIC ? MethodHandles.lookup().unreflectGetter(field) : MethodHandles.lookup().unreflectSetter(field);
        } else {
            Method method = in.getDeclaredMethod(name, MethodType.fromMethodDescriptorString(descriptor, loader).parameterArray());
            method.setAccessible(true);
            handle = MethodHandles.lookup().unreflect(method);
        }
        return new ConstantCallSite(handle.asType(type));
    }

    public static void setField(Object owner, String name, Object value) {
        try {
            field(owner.getClass(), name).set(owner, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private Boot() {}
}
