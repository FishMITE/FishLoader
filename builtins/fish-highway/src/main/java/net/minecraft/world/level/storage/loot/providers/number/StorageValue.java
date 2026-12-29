package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;

public record StorageValue(Identifier storage, String path) implements NumberProvider {
    public static final MapCodec<StorageValue> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("storage").forGetter(StorageValue::storage),
            Codec.STRING.fieldOf("path").forGetter(StorageValue::path)
    ).apply(i, StorageValue::new));

    @Override public float getFloat(LootContext context) { return 0.0F; }
    @Override public LootNumberProviderType getType() { return LootRegistries.STORAGE; }
}
