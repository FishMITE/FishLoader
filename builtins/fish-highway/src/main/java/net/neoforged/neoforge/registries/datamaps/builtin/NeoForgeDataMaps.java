package net.neoforged.neoforge.registries.datamaps.builtin;

import net.minecraft.Block;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.registries.datamaps.AdvancedDataMapType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

public final class NeoForgeDataMaps {
    private NeoForgeDataMaps() {}
    public static final DataMapType<Block, Flammable> FLAMMABLE = AdvancedDataMapType.builder(
            Identifier.parse("neoforge:flammable"), Registries.BLOCK, Flammable.CODEC)
            .synced(Flammable.CODEC, false).clientDefaults(Flammable::buildClientDefaults).build();
    public static final DataMapType<Fluid, FluidTemperature> FLUID_TEMPERATURES = AdvancedDataMapType.builder(
            Identifier.parse("neoforge:fluid_temperatures"), Registries.FLUID, FluidTemperature.CODEC)
            .synced(FluidTemperature.KELVIN_CODEC, false).clientDefaults(FluidTemperature::buildClientDefaults).build();
    public static final DataMapType<EntityType<?>, MonsterRoomMob> MONSTER_ROOM_MOBS = DataMapType.builder(
            Identifier.parse("neoforge:monster_room_mobs"), Registries.ENTITY_TYPE, MonsterRoomMob.CODEC)
            .synced(MonsterRoomMob.WEIGHT_CODEC, false).build();
}
