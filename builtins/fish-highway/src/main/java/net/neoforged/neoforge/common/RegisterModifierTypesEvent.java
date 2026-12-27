package net.neoforged.neoforge.common;

import com.mojang.serialization.MapCodec;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.world.*;

public final class RegisterModifierTypesEvent extends Event implements IModBusEvent {
    private final BiConsumer<Identifier, MapCodec<? extends IGlobalLootModifier>> loot;
    private final BiConsumer<Identifier, MapCodec<? extends BiomeModifier>> biome;
    private final BiConsumer<Identifier, MapCodec<? extends StructureModifier>> structure;

    public RegisterModifierTypesEvent(BiConsumer<Identifier, MapCodec<? extends IGlobalLootModifier>> loot,
                                      BiConsumer<Identifier, MapCodec<? extends BiomeModifier>> biome,
                                      BiConsumer<Identifier, MapCodec<? extends StructureModifier>> structure) {
        this.loot = loot;
        this.biome = biome;
        this.structure = structure;
    }

    public void registerLoot(Identifier id, MapCodec<? extends IGlobalLootModifier> codec) { loot.accept(id, codec); }
    public void registerBiome(Identifier id, MapCodec<? extends BiomeModifier> codec) { biome.accept(id, codec); }
    public void registerStructure(Identifier id, MapCodec<? extends StructureModifier> codec) { structure.accept(id, codec); }
}
