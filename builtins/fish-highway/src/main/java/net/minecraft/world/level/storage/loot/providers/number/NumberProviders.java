package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.storage.loot.LootRegistries;

public final class NumberProviders {
    private NumberProviders() {}

    public static final Codec<NumberProvider> TYPED_CODEC = Codec.lazyInitialized(() ->
            LootRegistries.NUMBER_PROVIDER_TYPE.byNameCodec().dispatch(NumberProvider::getType, LootNumberProviderType::codec));

    public static final Codec<NumberProvider> CODEC = Codec.either(Codec.FLOAT, TYPED_CODEC).xmap(
            e -> e.map(ConstantValue::exactly, p -> p),
            p -> p instanceof ConstantValue c ? Either.left(c.value()) : Either.right(p)
    );
}
