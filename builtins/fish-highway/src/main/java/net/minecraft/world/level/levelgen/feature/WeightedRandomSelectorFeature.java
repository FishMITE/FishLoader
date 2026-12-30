package net.minecraft.world.level.levelgen.feature;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.data.FeatureData;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public record WeightedRandomSelectorFeature(WeightedList<Holder<PlacedFeature>> features) implements FeatureData.Composite {
    public static final MapCodec<WeightedRandomSelectorFeature> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(WeightedList.codec(PlacedFeature.CODEC).fieldOf("features").forGetter(WeightedRandomSelectorFeature::features))
            .apply(i, WeightedRandomSelectorFeature::new)
    );

    @Override
    public MapCodec<WeightedRandomSelectorFeature> codec() {
        return CODEC;
    }

    @Override
    public Stream<Holder<FeatureData>> getSubFeatures() {
        return this.features.unwrap().stream().flatMap(weighted -> weighted.value().value().getFeatures());
    }
}
