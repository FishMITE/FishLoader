package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.util.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.neoforged.neoforge.registries.RegistryBuilder;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.biome.Biome.TemperatureModifier;
import net.neoforged.neoforge.common.world.ClimateSettingsBuilder;
import net.neoforged.neoforge.common.world.BiomeSpecialEffectsBuilder;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Biome;
import static org.junit.jupiter.api.Assertions.*;

class BiomeEditsTest {
    private final Identifier biome = Identifier.parse("test:plain");
    private final Identifier ore = Identifier.parse("test:ore");
    private final Identifier cave = Identifier.parse("test:cave");
    private final Identifier tree = Identifier.parse("test:tree");
    private final Registry<PlacedFeature> placed = new RegistryBuilder<>(WorldgenRegistries.PLACED.key()).create(Set.of(ore, tree));
    private final Registry<WorldCarver> carvers = new RegistryBuilder<>(WorldgenRegistries.CARVER.key()).create(Set.of(cave));
    private final Biome original = new Biome(
            ClimateSettingsBuilder.create(true, 0.8F, TemperatureModifier.NONE, 0.4F).build(),
            EnvironmentAttributeMap.EMPTY, BiomeSpecialEffectsBuilder.create(0xff3f76e4).build(),
            new BiomeGenerationSettings.PlainBuilder().addFeature(0, placed.get(ore).orElseThrow())
                    .addFeature(0, placed.get(tree).orElseThrow()).addCarver(carvers.get(cave).orElseThrow()).build());

    @Test void climateAndEffectsRoundTripWithoutTerrainOnNetwork() {
        var codec = net.minecraft.world.level.biome.Biome.NETWORK_CODEC;
        var json = codec.encodeStart(JsonOps.INSTANCE, original).getOrThrow().getAsJsonObject();
        assertFalse(json.has("features") || json.has("carvers") || json.has("temperature_modifier"));
        assertEquals("#3f76e4", json.getAsJsonObject("effects").get("water_color").getAsString());
        var decoded = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(original.climateSettings(), decoded.climateSettings());
        assertEquals(original.getSpecialEffects(), decoded.getSpecialEffects());
        json.remove("effects");
        assertTrue(WorldgenRegistries.BIOME.codec().parse(JsonOps.INSTANCE, json).error().isPresent());
    }

    @Test void frozenPatchesHeightAndColorModifiers() {
        var pos = new BlockPos(0, 63, 0);
        var climate = ClimateSettingsBuilder.copyOf(original.climateSettings());
        climate.setTemperature(0.1F);
        climate.setTemperatureModifier(TemperatureModifier.FROZEN);
        var effects = BiomeSpecialEffectsBuilder.copyOf(original.getSpecialEffects());
        effects.grassColorModifier(BiomeSpecialEffects.GrassColorModifier.SWAMP);
        var frozen = new Biome(climate.build(), EnvironmentAttributeMap.EMPTY, effects.build(), BiomeGenerationSettings.EMPTY);
        assertEquals(Precipitation.RAIN, frozen.getPrecipitationAt(pos, 63));
        assertEquals(Precipitation.SNOW, frozen.getPrecipitationAt(pos.above(150), 63));
        assertEquals(-9801671, frozen.getSpecialEffects().grassColorModifier().modifyColor(0, 0, 0));
        assertEquals(0.8F, original.getBaseTemperature());
        assertEquals(BiomeSpecialEffects.GrassColorModifier.NONE, original.getSpecialEffects().grassColorModifier());
        var colors = JsonParser.parseString("""
                {"water_color":[1,0.5,0],"grass_color":"#00ff00","dry_foliage_color":"#001122"}
                """);
        var parsed = BiomeSpecialEffects.CODEC.parse(JsonOps.INSTANCE, colors).getOrThrow();
        assertEquals(0xffff7f00, parsed.waterColor());
        assertEquals(0xff001122, parsed.dryFoliageColorOverride().orElseThrow());
    }

    @Test void modifiersRunInPhaseOrderOnceAndExposeOriginalSettings() {
        var original = new Biome(this.original.climateSettings(), EnvironmentAttributeMap.EMPTY,
                this.original.getSpecialEffects(), BiomeGenerationSettings.EMPTY);
        var registry = new RegistryBuilder<>(Registries.BIOME).create();
        Registry.register(registry, biome, original);
        registry.freeze();
        var holder = registry.get(biome).orElseThrow();
        var calls = new ArrayList<String>();
        record Trace(String name, List<String> calls) implements BiomeModifier {
            public void modify(RegistryAccess registries, Holder<net.minecraft.world.level.biome.Biome> target,
                               Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
                calls.add(name + phase);
                assertEquals(0.8F, target.value().getBaseTemperature());
                if (phase == Phase.MODIFY) builder.getClimateSettings().setTemperature(0.2F);
            }
            public com.mojang.serialization.MapCodec<Trace> codec() {
                return com.mojang.serialization.MapCodec.unit(this);
            }
        }
        var info = original.modifiableBiomeInfo();
        assertNull(info.getModifiedBiomeInfo());
        var modifiers = List.<BiomeModifier>of(new Trace("a", calls), new Trace("b", calls));
        assertTrue(info.applyBiomeModifiers(holder, modifiers, RegistryAccess.EMPTY));
        assertTrue(info.applyBiomeModifiers(holder, modifiers, RegistryAccess.EMPTY));
        assertEquals(List.of("aBEFORE_EVERYTHING", "bBEFORE_EVERYTHING", "aADD", "bADD", "aREMOVE",
                "bREMOVE", "aMODIFY", "bMODIFY", "aAFTER_EVERYTHING", "bAFTER_EVERYTHING"), calls);
        assertEquals(0.8F, info.getOriginalBiomeInfo().climateSettings().temperature());
        assertEquals(0.2F, original.getBaseTemperature());
        var stored = net.minecraft.world.level.biome.Biome.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, original);
        var synced = net.minecraft.world.level.biome.Biome.NETWORK_CODEC.encodeStart(JsonOps.INSTANCE, original);
        assertEquals(0.8F, stored.getOrThrow().getAsJsonObject().get("temperature").getAsFloat());
        assertEquals(0.2F, synced.getOrThrow().getAsJsonObject().get("temperature").getAsFloat());
    }

    @Test void changesAreLocalAndRepeatable() {
        var add = new Edit(6, ore, true, "a:ore");
        var plan = new Plan(List.of(add, add, new Edit(0, ore, false, "b:clear")),
                List.of(new Edit(0,cave,true,"a:cave"), new Edit(0,cave,false,"b:clear")));
        var changed = WorldgenPacks.applyEdits(biome, original, plan, placed, carvers, new HashSet<>());
        var result = changed.getGenerationSettings();
        assertEquals(List.of(placed.get(tree).orElseThrow()), result.features().getFirst().stream().toList());
        assertEquals(List.of(placed.get(ore).orElseThrow()), result.features().get(6).stream().toList());
        assertFalse(result.getCarvers().iterator().hasNext());
        assertSame(original.getAttributes(), changed.getAttributes());
        assertSame(carvers.get(cave).orElseThrow(), original.getGenerationSettings().getCarvers().iterator().next());
        assertEquals(2, original.getGenerationSettings().features().getFirst().size());
        var repeated = WorldgenPacks.applyEdits(biome, changed, plan, placed, carvers, new HashSet<>());
        assertEquals(result.features(), repeated.getGenerationSettings().features());
    }

    @Test void missingReferencesIdentifyTheRule() {
        for (var plan : List.of(new Plan(List.of(new Edit(0,ore,true,"bad:rule")), List.of()),
                new Plan(List.of(), List.of(new Edit(0,cave,true,"bad:rule"))))) {
            var failure = assertThrows(IllegalArgumentException.class, () ->
                    WorldgenPacks.applyEdits(biome, original, plan,
                            new RegistryBuilder<>(WorldgenRegistries.PLACED.key()).create(),
                            new RegistryBuilder<>(WorldgenRegistries.CARVER.key()).create(), new HashSet<>()));
            assertTrue(failure.getMessage().contains("bad:rule"));
            assertTrue(failure.getMessage().contains("test:plain"));
        }
    }
}
