package net.minecraft.world.level.levelgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import java.util.Optional;

public record NoiseSettings(int minY, int height) {
    private record Input(int minY, int height) {}
    public static final Codec<NoiseSettings> CODEC = RecordCodecBuilder.<Input>create(i -> i.group(
            Codec.INT.fieldOf("min_y").forGetter(Input::minY),
            Codec.INT.fieldOf("height").forGetter(Input::height)).apply(i, Input::new))
            .comapFlatMap(v -> {
                try { return DataResult.success(create(v.minY, v.height)); }
                catch (IllegalArgumentException e) { return DataResult.error(e::getMessage); }
            }, v -> new Input(v.minY, v.height));

    public NoiseSettings {
        if ((minY | height) % 16 != 0 || minY < -2032 || minY > 2031 || height < 0 || height > 2032 - minY)
            throw new IllegalArgumentException("Invalid min_y or height (16-block alignment required)");
    }

    public static NoiseSettings create(int minY, int height) { return new NoiseSettings(minY, height); }

    public Optional<HeightRange> clampToHeightAccessor(HeightRange range) {
        int start = Math.max(minY, range.minY());
        int end = Math.min(minY + height, range.endY());
        return start < end ? Optional.of(new HeightRange(start, end - start)) : Optional.empty();
    }
}
