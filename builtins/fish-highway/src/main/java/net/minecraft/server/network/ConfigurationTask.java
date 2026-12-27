package net.minecraft.server.network;

import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public interface ConfigurationTask {
    record Type(String id) {
        public Type { if (id.isBlank()) throw new IllegalArgumentException("Empty task ID"); }
        public Type(Identifier id) { this(id.toString()); }
        public String toString() { return id; }
    }
    Type type();
    void start(Consumer<CustomPacketPayload> sender);
    default boolean tick() { return false; }
}
