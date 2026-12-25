package net.minecraft.core.registries;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** Type keys only. Accessing these constants must not initialize the game arrays. */
public final class Registries {
    public static final ResourceKey<Registry<Block>> BLOCK = ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block"));
    public static final ResourceKey<Registry<Item>> ITEM = ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("item"));

    public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("entity_type"));

    public static final ResourceKey<Registry<BlockEntityType<?>>> BLOCK_ENTITY_TYPE =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block_entity_type"));

    private Registries() {}
}
