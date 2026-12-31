package dev.pitufos.dll;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Int fields the mixins add to game classes. A loaded class cannot get new fields, so they live here, by identity of the owner. */
public final class Fields {
    private static final Map<Key, Integer> INTS = new ConcurrentHashMap<>();
    private static final ReferenceQueue<Object> DEAD = new ReferenceQueue<>();

    public static int getInt(Object owner, String field) { return INTS.getOrDefault(new Key(owner, field, null), 0); }

    public static void putInt(Object owner, int value, String field) {
        for (Object dead; (dead = DEAD.poll()) != null; ) INTS.remove(dead);
        INTS.put(new Key(owner, field, DEAD), value);
    }

    private static final class Key extends WeakReference<Object> {
        private final String field;
        private final int hash;

        Key(Object owner, String field, ReferenceQueue<Object> queue) {
            super(owner, queue);
            this.field = field;
            hash = System.identityHashCode(owner) * 31 + field.hashCode();
        }

        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            Object owner = get();
            return owner != null && o instanceof Key k && k.get() == owner && k.field.equals(field);
        }
    }

    private Fields() {}
}
