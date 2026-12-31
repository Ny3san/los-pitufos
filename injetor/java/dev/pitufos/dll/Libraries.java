package dev.pitufos.dll;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;

/**
 * Holds the weaver with its own Mixin and ASM. Its files win over the game's, so the Mixin a mod loader runs in the same
 * game stays untouched; only what is missing here (Gson, Guava) comes from the game.
 */
final class Libraries extends ClassLoader {
    private final Map<String, byte[]> files;

    Libraries(Map<String, byte[]> files, ClassLoader game) {
        super("pitufos-weaver", game);
        this.files = files;
        // Mixin asks the package of ASM for its version, which normally comes from the jar
        definePackage("org.objectweb.asm", null, null, null, null, new String(files.get("asm-version")), null, null);
    }

    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (loaded != null) return loaded;
            byte[] bytes = files.get(name.replace('.', '/') + ".class");
            return bytes == null ? super.loadClass(name, resolve) : defineClass(name, bytes, 0, bytes.length);
        }
    }

    // resources never come from the game: its Mixin service files would answer first
    @Override public InputStream getResourceAsStream(String name) {
        byte[] bytes = files.get(name);
        return bytes == null ? null : new ByteArrayInputStream(bytes);
    }

    @Override public URL getResource(String name) {
        byte[] bytes = files.get(name);
        if (bytes == null) return null;
        try {
            return URL.of(URI.create("pitufos:/" + name), new URLStreamHandler() {
                @Override protected URLConnection openConnection(URL url) {
                    return new URLConnection(url) {
                        @Override public void connect() {}
                        @Override public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
                    };
                }
            });
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override public Enumeration<URL> getResources(String name) {
        URL url = getResource(name);
        return Collections.enumeration(url == null ? List.of() : List.of(url));
    }
}
