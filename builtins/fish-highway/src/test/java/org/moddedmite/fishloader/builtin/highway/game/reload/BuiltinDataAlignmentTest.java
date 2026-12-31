package org.moddedmite.fishloader.builtin.highway.game.reload;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuiltinDataAlignmentTest {
    private static Path dataRoot() {
        for (Path candidate : List.of(
                Path.of("builtins/fish-highway/src/main/data"),
                Path.of("src/main/data"),
                Path.of("../../../../builtins/fish-highway/src/main/data"))) {
            if (Files.isDirectory(candidate)) return candidate;
        }
        throw new IllegalStateException("Cannot locate builtins/fish-highway/src/main/data from " + Path.of("").toAbsolutePath());
    }

    private static com.google.gson.JsonObject readJson(String relative) throws IOException {
        Path path = dataRoot().resolve(relative);
        assertTrue(Files.isRegularFile(path), "Missing built-in data file: " + path.toAbsolutePath());
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    @Test
    void builtinDimensionTypesDecodeCleanly() throws IOException {
        var overworld = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, readJson("minecraft/dimension_type/overworld.json"))
                .getOrThrow();
        assertEquals(DimensionType.Skybox.OVERWORLD, overworld.skybox());
        assertEquals(Identifier.withDefaultNamespace("overworld"), overworld.defaultClock().orElseThrow());
        var overworldBed = overworld.attributes().applyModifier(EnvironmentAttributes.BED_RULE, BedRule.DESTROY_ON_USE);
        assertEquals(BedRule.Rule.ALWAYS, overworldBed.canSleep());
        assertEquals(BedRule.Rule.ALWAYS, overworldBed.canSetSpawn());
        assertFalse(overworldBed.destroyOnUse());
        assertFalse(overworldBed.destroyOnLeave());
        assertTrue(overworld.attributes().applyModifier(EnvironmentAttributes.NETHER_PORTAL_SPAWNS_PIGLINS, false));
        assertEquals(128.0f, overworld.attributes().applyModifier(EnvironmentAttributes.CLOUD_HEIGHT, 0f));
        assertFalse(overworld.attributes().contains(EnvironmentAttributes.SKY_COLOR));
        assertFalse(overworld.attributes().contains(EnvironmentAttributes.FOG_COLOR));
        assertFalse(overworld.attributes().contains(EnvironmentAttributes.CLOUD_COLOR));

        var netherJson = readJson("minecraft/dimension_type/the_nether.json");
        var netherAttrs = netherJson.getAsJsonObject("attributes");
        assertEquals("minecraft:dripping_dripstone_lava",
                netherAttrs.remove("minecraft:visual/default_dripstone_particle").getAsJsonObject().get("type").getAsString());
        var nether = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, netherJson).getOrThrow();
        assertEquals(DimensionType.Skybox.NONE, nether.skybox());
        assertTrue(nether.attributes().applyModifier(EnvironmentAttributes.WATER_EVAPORATES, false));
        assertTrue(nether.attributes().applyModifier(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, false));
        assertFalse(nether.attributes().contains(EnvironmentAttributes.FOG_START_DISTANCE));
        assertFalse(nether.attributes().contains(EnvironmentAttributes.FOG_END_DISTANCE));
        assertFalse(nether.attributes().contains(EnvironmentAttributes.SKY_LIGHT_FACTOR));
        var netherBed = nether.attributes().applyModifier(EnvironmentAttributes.BED_RULE, BedRule.CAN_SLEEP_WHEN_DARK);
        assertEquals(BedRule.Rule.NEVER, netherBed.canSleep());
        assertEquals(BedRule.Rule.NEVER, netherBed.canSetSpawn());
        assertFalse(netherBed.destroyOnUse());
        assertFalse(netherBed.destroyOnLeave());
        assertTrue(netherBed.errorMessage().isPresent());

        var end = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, readJson("minecraft/dimension_type/the_end.json"))
                .getOrThrow();
        assertEquals(DimensionType.Skybox.END, end.skybox());
        assertEquals(Identifier.withDefaultNamespace("the_end"), end.defaultClock().orElseThrow());
        assertFalse(end.hasSkyLight());
        assertFalse(end.attributes().contains(EnvironmentAttributes.SKY_LIGHT_FACTOR));
        var endBed = end.attributes().applyModifier(EnvironmentAttributes.BED_RULE, BedRule.CAN_SLEEP_WHEN_DARK);
        assertEquals(BedRule.Rule.NEVER, endBed.canSleep());
        assertEquals(BedRule.Rule.NEVER, endBed.canSetSpawn());
        assertFalse(endBed.destroyOnUse());
        assertFalse(endBed.destroyOnLeave());
        assertTrue(endBed.errorMessage().isPresent());

        var underworld = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, readJson("mite/dimension_type/underworld.json"))
                .getOrThrow();
        assertEquals(DimensionType.Skybox.NONE, underworld.skybox());
        assertEquals(Identifier.withDefaultNamespace("universal"), underworld.timelines().left().orElseThrow().location());
        var underworldBed = underworld.attributes().applyModifier(EnvironmentAttributes.BED_RULE, BedRule.CAN_SLEEP_WHEN_DARK);
        assertEquals(BedRule.Rule.NEVER, underworldBed.canSleep());
        assertEquals(BedRule.Rule.NEVER, underworldBed.canSetSpawn());
        assertFalse(underworldBed.destroyOnUse());
        assertFalse(underworldBed.destroyOnLeave());
        assertTrue(underworldBed.errorMessage().isPresent());
    }

    @Test
    void builtinTimelinesMatchMiteCycle() throws IOException {
        var dayTracks = readJson("minecraft/timeline/day.json").getAsJsonObject("tracks");
        var burnFrames = dayTracks.getAsJsonObject("minecraft:gameplay/monsters_burn").getAsJsonArray("keyframes");
        assertEquals(2, burnFrames.size());
        assertEquals(13000, burnFrames.get(0).getAsJsonObject().get("ticks").getAsInt());
        assertFalse(burnFrames.get(0).getAsJsonObject().get("value").getAsBoolean());
        assertEquals(23001, burnFrames.get(1).getAsJsonObject().get("ticks").getAsInt());
        assertTrue(burnFrames.get(1).getAsJsonObject().get("value").getAsBoolean());
        for (String removed : List.of(
                "minecraft:visual/sky_color",
                "minecraft:visual/fog_color",
                "minecraft:visual/cloud_color",
                "minecraft:visual/sky_light_factor",
                "minecraft:visual/sunrise_sunset_color")) {
            assertFalse(dayTracks.has(removed), "Unexpected override in day.json: " + removed);
        }

        var moonTracks = readJson("minecraft/timeline/moon.json").getAsJsonObject("tracks");
        var phaseFrames = moonTracks.getAsJsonObject("minecraft:visual/moon_phase").getAsJsonArray("keyframes");
        assertEquals(8, phaseFrames.size());
        assertEquals(0, phaseFrames.get(0).getAsJsonObject().get("ticks").getAsInt());
        assertEquals("waning_gibbous", phaseFrames.get(0).getAsJsonObject().get("value").getAsString());
        assertEquals(72000, phaseFrames.get(3).getAsJsonObject().get("ticks").getAsInt());
        assertEquals("new_moon", phaseFrames.get(3).getAsJsonObject().get("value").getAsString());
        assertEquals(168000, phaseFrames.get(7).getAsJsonObject().get("ticks").getAsInt());
        assertEquals("full_moon", phaseFrames.get(7).getAsJsonObject().get("value").getAsString());

        var slimeFrames = moonTracks.getAsJsonObject("minecraft:gameplay/surface_slime_spawn_chance").getAsJsonArray("keyframes");
        assertEquals(8, slimeFrames.size());
        assertEquals(0, slimeFrames.get(0).getAsJsonObject().get("ticks").getAsInt());
        assertEquals(0.375, slimeFrames.get(0).getAsJsonObject().get("value").getAsDouble(), 1e-6);
        assertEquals(72000, slimeFrames.get(3).getAsJsonObject().get("ticks").getAsInt());
        assertEquals(0.0, slimeFrames.get(3).getAsJsonObject().get("value").getAsDouble(), 1e-6);
        assertEquals(168000, slimeFrames.get(7).getAsJsonObject().get("ticks").getAsInt());
        assertEquals(0.5, slimeFrames.get(7).getAsJsonObject().get("value").getAsDouble(), 1e-6);
    }

    @Test
    void builtinDamageTypesAndTagsExistAndDecode() throws IOException {
        for (var entry : DamageTypes.builtins().entrySet()) {
            var id = entry.getKey().identifier();
            var json = readJson(id.getNamespace() + "/damage_type/" + id.getPath() + ".json");
            var decoded = DamageType.DIRECT_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            for (String field : List.of("scaling", "exhaustion", "effects", "death_message_type"))
                assertTrue(json.has(field), id + " missing " + field);
            assertEquals(decoded, DamageType.DIRECT_CODEC.parse(JsonOps.INSTANCE,
                    DamageType.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, decoded).getOrThrow()).getOrThrow());
            assertEquals(entry.getValue(), decoded.msgId(), "Mismatch for " + id);
        }
        var minimal = JsonParser.parseString("{\"message_id\":\"example\"}");
        assertEquals(new DamageType("example", 0), DamageType.DIRECT_CODEC.parse(JsonOps.INSTANCE, minimal).getOrThrow());
        for (String field : List.of("scaling", "effects", "death_message_type")) {
            var invalid = minimal.deepCopy().getAsJsonObject();
            invalid.addProperty(field, "invalid");
            assertTrue(DamageType.DIRECT_CODEC.parse(JsonOps.INSTANCE, invalid).error().isPresent());
        }
        for (String tag : List.of(
                "c/tags/block/ores/copper.json", "c/tags/item/ingots/copper.json", "c/tags/item/ores/copper.json",
                "minecraft/tags/damage_type/is_fire.json",
                "minecraft/tags/damage_type/is_projectile.json",
                "minecraft/tags/damage_type/is_explosion.json",
                "minecraft/tags/damage_type/bypasses_armor.json",
                "minecraft/tags/fluid/water.json",
                "minecraft/tags/fluid/lava.json",
                "minecraft/tags/fluid/swimmable.json",
                "minecraft/tags/worldgen/biome/is_overworld.json",
                "minecraft/tags/point_of_interest_type/village.json")) {
            var json = readJson(tag);
            assertTrue(json.has("values") && json.getAsJsonArray("values").size() > 0, "Invalid tag " + tag);
        }
        assertTrue(readJson("minecraft/tags/point_of_interest_type/village.json")
                .getAsJsonArray("values").toString().contains("minecraft:home"));
    }

    @Test
    void registriesAndDataMapsMatch264Alignment() throws NoSuchFieldException {
        assertEquals(DefaultedRegistry.class, BuiltInRegistries.class.getField("FLUID").getType());
        assertEquals(DefaultedRegistry.class, BuiltInRegistries.class.getField("ENTITY_TYPE").getType());
        assertNull(NeoForgeDataMaps.MONSTER_ROOM_MOBS.networkCodec());
    }
}
