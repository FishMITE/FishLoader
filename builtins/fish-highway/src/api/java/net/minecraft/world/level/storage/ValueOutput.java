package net.minecraft.world.level.storage;

import com.mojang.serialization.MapCodec;

public interface ValueOutput {
    <T> void store(MapCodec<T> codec, T value);
}
