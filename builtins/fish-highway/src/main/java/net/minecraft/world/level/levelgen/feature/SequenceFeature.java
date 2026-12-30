package net.minecraft.world.level.levelgen.feature;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.data.FeatureData;
import net.minecraft.core.HolderSet;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public record SequenceFeature(HolderSet<PlacedFeature> features) implements FeatureData.Composite {
    public static final MapCodec<SequenceFeature> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(ExtraCodecs.nonEmptyHolderSet(PlacedFeature.LIST_CODEC).fieldOf("features").forGetter(SequenceFeature::features))
            .apply(i, SequenceFeature::new)
    );

    @Override
    public MapCodec<SequenceFeature> codec() {
        return CODEC;
    }

    @Override
    public Stream<Holder<FeatureData>> getSubFeatures() {
        return this.features.stream().flatMap(f -> f.value().getFeatures());
    }
}
