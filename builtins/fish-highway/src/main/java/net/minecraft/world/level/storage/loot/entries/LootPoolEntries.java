package net.minecraft.world.level.storage.loot.entries;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.storage.loot.LootRegistries;

public final class LootPoolEntries {
    private LootPoolEntries() {}

    public static final Codec<LootPoolEntryContainer> CODEC = Codec.lazyInitialized(() ->
            LootRegistries.POOL_ENTRY_TYPE.byNameCodec().dispatch("type", LootPoolEntryContainer::getType, LootPoolEntryType::codec));
}
