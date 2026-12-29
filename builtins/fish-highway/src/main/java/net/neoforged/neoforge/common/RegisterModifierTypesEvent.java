package net.neoforged.neoforge.common;

import com.mojang.serialization.MapCodec;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.StructureModifier;

/** Register biome and structure modifier codecs. Global loot modifier serializers live in NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS. */
public final class RegisterModifierTypesEvent extends Event implements IModBusEvent {
    private final BiConsumer<Identifier, MapCodec<? extends BiomeModifier>> biomes;
    private final BiConsumer<Identifier, MapCodec<? extends StructureModifier>> structures;

    public RegisterModifierTypesEvent(BiConsumer<Identifier, MapCodec<? extends BiomeModifier>> biomes,
                                      BiConsumer<Identifier, MapCodec<? extends StructureModifier>> structures) {
        this.biomes = biomes;
        this.structures = structures;
    }

    public void registerBiome(Identifier id, MapCodec<? extends BiomeModifier> codec) { biomes.accept(id, codec); }
    public void registerStructure(Identifier id, MapCodec<? extends StructureModifier> codec) { structures.accept(id, codec); }
}
