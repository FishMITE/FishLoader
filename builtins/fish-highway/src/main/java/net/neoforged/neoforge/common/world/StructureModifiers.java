/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.world;

import com.mojang.serialization.MapCodec;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.levelgen.structure.Structure;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class StructureModifiers {
    private static final MapCodec<AddSpawnsStructureModifier> ADD_SPAWNS = RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryCodecs.holderSet(Registries.STRUCTURE, Structure.DIRECT_CODEC).fieldOf("structures").forGetter(AddSpawnsStructureModifier::structures),
            BiomeModifiers.SPAWNERS.fieldOf("spawners").forGetter(AddSpawnsStructureModifier::spawners)
    ).apply(i, AddSpawnsStructureModifier::new));
    private static final MapCodec<RemoveSpawnsStructureModifier> REMOVE_SPAWNS = RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryCodecs.holderSet(Registries.STRUCTURE, Structure.DIRECT_CODEC).fieldOf("structures").forGetter(RemoveSpawnsStructureModifier::structures),
            RegistryCodecs.holderSet(Registries.ENTITY_TYPE).fieldOf("entity_types").forGetter(RemoveSpawnsStructureModifier::entityTypes)
    ).apply(i, RemoveSpawnsStructureModifier::new));
    private static final MapCodec<ClearSpawnsStructureModifier> CLEAR_SPAWNS = RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryCodecs.holderSet(Registries.STRUCTURE, Structure.DIRECT_CODEC).fieldOf("structures").forGetter(ClearSpawnsStructureModifier::structures),
            Codec.either(MobCategory.CODEC.listOf(), MobCategory.CODEC).<Set<MobCategory>>xmap(
                    either -> either.map(Set::copyOf, Set::of),
                    set -> set.size() == 1 ? Either.right(set.iterator().next()) : Either.left(List.copyOf(set)))
                    .optionalFieldOf("categories", EnumSet.allOf(MobCategory.class)).forGetter(ClearSpawnsStructureModifier::categories)
    ).apply(i, ClearSpawnsStructureModifier::new));

    public static void bootstrap() {
        var serializers = NeoForgeRegistries.STRUCTURE_MODIFIER_SERIALIZERS;
        net.minecraft.core.Registry.register(serializers, "neoforge:add_spawns", ADD_SPAWNS);
        net.minecraft.core.Registry.register(serializers, "neoforge:remove_spawns", REMOVE_SPAWNS);
        net.minecraft.core.Registry.register(serializers, "neoforge:clear_spawns", CLEAR_SPAWNS);
    }

    private StructureModifiers() {} // Utility class.

    public record AddSpawnsStructureModifier(HolderSet<Structure> structures,
            WeightedList<SpawnerData> spawners) implements StructureModifier {
            public static AddSpawnsStructureModifier singleSpawn(HolderSet<Structure> structures, Weighted<SpawnerData> spawner) {
            return new AddSpawnsStructureModifier(structures, WeightedList.<SpawnerData>of(spawner));
        }

        @Override
        public void modify(RegistryAccess registries, Holder<Structure> structure, Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
            if (phase == Phase.ADD && this.structures.contains(structure)) {
                StructureSettingsBuilder settingsBuilder = builder.getStructureSettings();
                for (Weighted<SpawnerData> spawner : this.spawners.unwrap()) {
                    EntityType<?> type = spawner.value().type();
                    settingsBuilder.getOrAddSpawnOverrides(type.getCategory()).addSpawn(spawner);
                }
            }
        }

        @Override
        public MapCodec<? extends StructureModifier> codec() {
            return ADD_SPAWNS;
        }
    }

    public record RemoveSpawnsStructureModifier(HolderSet<Structure> structures,
            HolderSet<EntityType<?>> entityTypes) implements StructureModifier {
        @Override
        public void modify(RegistryAccess registries, Holder<Structure> structure, Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
            if (phase == Phase.REMOVE && this.structures.contains(structure)) {
                StructureSettingsBuilder settingsBuilder = builder.getStructureSettings();
                for (MobCategory category : MobCategory.values()) {
                    var overrides = settingsBuilder.getSpawnOverrides(category);
                    if (overrides == null || overrides.getSpawns().isEmpty())
                        continue;
                    overrides.removeSpawns(spawnerData -> {
                        Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(spawnerData.value().type());
                        return this.entityTypes.contains(BuiltInRegistries.ENTITY_TYPE.getOrThrow(ResourceKey.create(Registries.ENTITY_TYPE, key)));
                    });
                }
            }
        }

        @Override
        public MapCodec<? extends StructureModifier> codec() {
            return REMOVE_SPAWNS;
        }
    }

    public record ClearSpawnsStructureModifier(HolderSet<Structure> structures,
            Set<MobCategory> categories) implements StructureModifier {
        @Override
        public void modify(RegistryAccess registries, Holder<Structure> structure, Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
            if (phase == Phase.REMOVE && this.structures.contains(structure)) {
                StructureSettingsBuilder settingsBuilder = builder.getStructureSettings();
                for (MobCategory category : this.categories) {
                    settingsBuilder.removeSpawnOverrides(category);
                }
            }
        }

        @Override
        public MapCodec<? extends StructureModifier> codec() {
            return CLEAR_SPAWNS;
        }
    }
}
