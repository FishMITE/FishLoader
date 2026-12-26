package net.minecraft.world.level.storage;

import com.mojang.serialization.MapCodec;
import java.util.Optional;

public interface ValueInput {
    <T> Optional<T> read(MapCodec<T> codec);
}
