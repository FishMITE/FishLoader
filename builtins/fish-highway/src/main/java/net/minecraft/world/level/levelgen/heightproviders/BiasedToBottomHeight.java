package net.minecraft.world.level.levelgen.heightproviders;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.VerticalAnchor;

public class BiasedToBottomHeight extends HeightProvider {
    public static final MapCodec<BiasedToBottomHeight> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(
                VerticalAnchor.CODEC.fieldOf("min_inclusive").forGetter(u -> u.minInclusive),
                VerticalAnchor.CODEC.fieldOf("max_inclusive").forGetter(u -> u.maxInclusive),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("inner", 1).forGetter(u -> u.inner)
            )
            .apply(i, BiasedToBottomHeight::new)
    );
    private static final System.Logger LOGGER = System.getLogger(BiasedToBottomHeight.class.getName());
    private final VerticalAnchor minInclusive;
    private final VerticalAnchor maxInclusive;
    private final int inner;

    private BiasedToBottomHeight(VerticalAnchor minInclusive, VerticalAnchor maxInclusive, int inner) {
        this.minInclusive = minInclusive;
        this.maxInclusive = maxInclusive;
        this.inner = inner;
    }

    public static BiasedToBottomHeight of(VerticalAnchor minInclusive, VerticalAnchor maxInclusive, int offset) {
        return new BiasedToBottomHeight(minInclusive, maxInclusive, offset);
    }

    @Override
    public int sample(RandomSource random, VerticalAnchor.Context anchorContext) {
        int min = this.minInclusive.resolveY(anchorContext);
        int max = this.maxInclusive.resolveY(anchorContext);
        if (max - min - this.inner + 1 <= 0) {
            LOGGER.log(System.Logger.Level.WARNING, "Empty height range: {0}", this);
            return min;
        } else {
            int limit = random.nextInt(max - min - this.inner + 1);
            return random.nextInt(limit + this.inner) + min;
        }
    }

    @Override
    public HeightProviderType<?> getType() {
        return HeightProviderType.BIASED_TO_BOTTOM;
    }

    @Override
    public String toString() {
        return "biased[" + this.minInclusive + "-" + this.maxInclusive + " inner: " + this.inner + "]";
    }
}
