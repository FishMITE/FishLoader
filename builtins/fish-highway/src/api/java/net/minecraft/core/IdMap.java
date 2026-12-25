package net.minecraft.core;

/** Numeric IDs are local to this map and may contain gaps. */
public interface IdMap<T> extends Iterable<T> {
    int DEFAULT = -1;

    int getId(T value);

    T byId(int id);

    /** Number of entries, not the largest slot plus one. */
    int size();

    default T byIdOrThrow(int id) {
        T value = byId(id);
        if (value == null) throw new IllegalArgumentException("Unknown id " + id);
        return value;
    }

    default int getIdOrThrow(T value) {
        int id = getId(value);
        if (id == DEFAULT) throw new IllegalArgumentException("Unregistered value " + value);
        return id;
    }
}
