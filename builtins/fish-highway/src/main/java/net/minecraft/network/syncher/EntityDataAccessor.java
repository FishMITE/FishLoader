package net.minecraft.network.syncher;

/** Logical index in the declaring entity hierarchy, independent of legacy watcher slots. */
public final class EntityDataAccessor<T> {
    private final int id;
    private final EntityDataSerializer<T> serializer;

    EntityDataAccessor(int id, EntityDataSerializer<T> serializer) {
        this.id = id;
        this.serializer = serializer;
    }

    public int id() { return id; }
    public EntityDataSerializer<T> serializer() { return serializer; }
}
