package net.neoforged.neoforge.resource;

import java.util.Objects;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** All users of the same ID must agree on the listener type. */
public record ListenerKey<T extends PreparableReloadListener>(Identifier id) {
    public ListenerKey { Objects.requireNonNull(id); }

    public static <T extends PreparableReloadListener> ListenerKey<T> create(Identifier id) {
        return new ListenerKey<>(id);
    }

    public Identifier getListenerId() { return id; }
    @Override public String toString() { return id.toString(); }
}
