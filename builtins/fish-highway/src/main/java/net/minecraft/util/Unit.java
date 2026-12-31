package net.minecraft.util;

import net.minecraft.network.codec.StreamCodec;

public enum Unit {
    INSTANCE;

    public static final com.mojang.serialization.Codec<Unit> CODEC = com.mojang.serialization.Codec.unit(INSTANCE);
    public static final StreamCodec<StreamCodec.IO, Unit> STREAM_CODEC = StreamCodec.unit(INSTANCE);
}
