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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Starts the mod inside a running game. The native side defines only this class, {@link Game}, {@link Loading}, {@link Bat} and
 * {@link Libraries}, then calls {@link #start}. The same for every version of the game: what differs is in Game. No names of game members in strings here,
 * they are other ones while the game runs.
 */
public final class Boot {
    public static final int GET = 0, PUT = 1, GET_STATIC = 2, PUT_STATIC = 3, CALL = 4, CALL_STATIC = 5;

    /** The files of the mod by their path in the jar. */
    private static final Map<String, byte[]> FILES = new HashMap<>();

    /** Stays true once the mod runs; a try that failed gives it back, so the next one can start over. */
    private static final AtomicBoolean TAKEN = new AtomicBoolean();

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
        if (!TAKEN.compareAndSet(false, true)) throw new IllegalStateException("Los Pitufos is already loading in this game.");
        try {
            open(payload);
        } catch (Throwable t) {
            TAKEN.set(false);
            throw t;
        }
    }

    private static void open(ByteBuffer payload) throws Throwable {
        Map<String, byte[]> mod = new HashMap<>(), libraries = new HashMap<>();
        byte[] all = new byte[payload.remaining()];
        payload.get(all);
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(all))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String name = entry.getName();
                byte[] bytes = zip.readAllBytes();
                if (name.startsWith("mod/")) mod.put(name.substring(4), bytes);
                else if (name.startsWith("lib/")) libraries.put(name.substring(4), bytes);
                else FILES.put(name, bytes);
            }
        }

        while (!Game.ready()) Thread.sleep(100); // other mods still change classes while the game starts

        Game.run(Loading::show);
        Bat.step(0, 0.1f);
        try {
            load(mod, libraries);
        } catch (Throwable t) {
            Game.run(Loading::fail);
            throw t;
        }
    }

    private static void load(Map<String, byte[]> mod, Map<String, byte[]> libraries) throws Throwable {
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
        Bat.step(0.1f, 0.5f);
        Object[] woven = (Object[]) weaver.getMethod("weave", Map.class, Function.class).invoke(null, mod, source);

        Bat.step(0.5f, 0.6f);
        String[] names = (String[]) woven[0];
        for (int i = 0; i < names.length; i++) {
            if (first(names[i])) continue;
            Class<?> defined = define(names[i], loader, ((byte[][]) woven[1])[i]);
            if (names[i].equals("dev/pitufos/client/nativelib/Native")) link(defined);
        }
        List<Class<?>> classes = new ArrayList<>();
        for (String name : (String[]) woven[2]) classes.add(Class.forName(name.replace('/', '.'), false, loader));

        CompletableFuture<Void> done = new CompletableFuture<>();
        Game.run(() -> {
            try {
                install(classes, (byte[][]) woven[3]);
                for (String note : (String[]) woven[4]) PitufosClient.LOGGER.warn("Hook without a place, another mod changed that code: {}", note);
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get();
    }

    /** The native side defined these. */
    private static boolean first(String name) {
        for (String one : new String[] {"Boot", "Game", "Loading", "Bat", "Libraries"}) if (name.equals("dev/pitufos/dll/" + one) || name.startsWith("dev/pitufos/dll/" + one + "$")) return true;
        return false;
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
    private static void install(List<Class<?>> classes, byte[][] patched) throws Exception {
        new PitufosClient().onInitializeClient();
        String error = redefine(classes.toArray(Class<?>[]::new), patched);
        if (error != null) throw new IllegalStateException(error);
        Game.started(FILES);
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

    /** Class.getResourceAsStream for the classes of the mod; the weaver writes these calls. */
    public static InputStream resource(Class<?> from, String name) {
        byte[] file = name.startsWith("/") ? FILES.get(name.substring(1)) : null;
        return file == null ? from.getResourceAsStream(name) : new ByteArrayInputStream(file);
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private Boot() {}
}
