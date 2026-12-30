package net.minecraft.world.level.levelgen.feature;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.data.FeatureData;
import net.minecraft.core.HolderSet;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public record SimpleRandomSelectorFeature(HolderSet<PlacedFeature> features) implements FeatureData.Composite {
    public static final MapCodec<SimpleRandomSelectorFeature> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(ExtraCodecs.nonEmptyHolderSet(PlacedFeature.LIST_CODEC).fieldOf("features").forGetter(SimpleRandomSelectorFeature::features))
            .apply(i, SimpleRandomSelectorFeature::new)
    );

    @Override
    public MapCodec<SimpleRandomSelectorFeature> codec() {
        return CODEC;
    }

    @Override
    public Stream<Holder<FeatureData>> getSubFeatures() {
        return this.features.stream().flatMap(f -> f.value().getFeatures());
    }
}
