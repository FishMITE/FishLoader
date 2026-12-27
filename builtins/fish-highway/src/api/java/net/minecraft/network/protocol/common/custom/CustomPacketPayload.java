package net.minecraft.network.protocol.common.custom;

import java.util.Objects;
import net.minecraft.resources.Identifier;
import net.minecraft.network.codec.StreamCodec;

public interface CustomPacketPayload {
    Type<? extends CustomPacketPayload> type();

    record Type<T extends CustomPacketPayload>(Identifier id) {
        public Type { Objects.requireNonNull(id); }
    }

    record TypeAndCodec<B, T extends CustomPacketPayload>(Type<T> type, StreamCodec<? super B, T> codec) {}

    static <T extends CustomPacketPayload> Type<T> createType(String path) {
        return new Type<>(Identifier.withDefaultNamespace(path));
    }
}
