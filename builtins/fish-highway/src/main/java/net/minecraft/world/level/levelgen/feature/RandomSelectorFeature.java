package net.minecraft.world.level.levelgen.feature;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.data.FeatureData;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

@Deprecated
public record RandomSelectorFeature(List<WeightedPlacedFeature> features, Holder<PlacedFeature> defaultFeature) implements FeatureData.Composite {
    public static final MapCodec<RandomSelectorFeature> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(
                WeightedPlacedFeature.CODEC.listOf().fieldOf("features").forGetter(RandomSelectorFeature::features),
                PlacedFeature.CODEC.fieldOf("default").forGetter(RandomSelectorFeature::defaultFeature)
            )
            .apply(i, RandomSelectorFeature::new)
    );

    @Override
    public MapCodec<RandomSelectorFeature> codec() {
        return CODEC;
    }

    @Override
    public Stream<Holder<FeatureData>> getSubFeatures() {
        return Stream.concat(this.features.stream().flatMap(weighted -> weighted.feature().value().getFeatures()), this.defaultFeature.value().getFeatures());
    }
}
