package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;

public record ConstantValue(float value) implements NumberProvider {
    public static final MapCodec<ConstantValue> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.FLOAT.fieldOf("value").forGetter(ConstantValue::value)
    ).apply(i, ConstantValue::new));

    public static ConstantValue exactly(float value) { return new ConstantValue(value); }

    @Override public float getFloat(LootContext context) { return value; }
    @Override public LootNumberProviderType getType() { return LootRegistries.CONSTANT; }
}
