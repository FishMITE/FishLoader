package net.minecraft.world.level.levelgen.heightproviders;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.VerticalAnchor;

public abstract class HeightProvider {
    public static final Codec<HeightProvider> CODEC = Codec.lazyInitialized(() -> {
        Codec<Either<VerticalAnchor, HeightProvider>> codec = Codec.either(VerticalAnchor.CODEC,
                HeightProviderType.REGISTRY.byNameCodec().dispatch(HeightProvider::getType, HeightProviderType::codec));
        return codec.xmap(either -> either.map(ConstantHeight::of, f -> f),
                f -> f.getType() == HeightProviderType.CONSTANT ? Either.left(((ConstantHeight) f).getValue()) : Either.right(f));
    });

    public abstract int sample(RandomSource random, VerticalAnchor.Context anchorContext);

    public abstract HeightProviderType<?> getType();
}
