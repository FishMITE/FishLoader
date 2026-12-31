package net.minecraft.world.attribute;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.modifier.FloatModifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;

class EnvironmentAttributeSystemTest {
    @Test void gaussianQuartCentersBlendIndependentModifiersAcrossNegativeCoordinates() {
        var point = new net.minecraft.world.phys.Vec3(0, -4, 0);
        double[] sum = {0};
        int[] calls = {0};
        GaussianSampler.sample(point.scale(.25), (x,y,z,w) -> { sum[0] += w; calls[0]++; });
        assertEquals(216, calls[0]);
        assertEquals(4096d, sum[0]);
        var west = EnvironmentAttributeMap.builder().modify(CLOUD_HEIGHT, FloatModifier.ADD, 20f).build();
        var east = EnvironmentAttributeMap.builder().set(CLOUD_HEIGHT, 40f).build();
        var weights = new SpatialAttributeInterpolator().sampleBiomes((x,y,z) -> {
            assertEquals(2, Math.floorMod(y,4));
            return x < 0 ? west : east;
        }, point);
        assertEquals(80f, weights.applyAttributeLayer(CLOUD_HEIGHT, 100f), .001f);
        weights.clear();
        assertEquals(100f, weights.applyAttributeLayer(CLOUD_HEIGHT, 100f));
        assertEquals(40f, weights.accumulate(1, east).applyAttributeLayer(CLOUD_HEIGHT, 100f));
    }

    @Test void resetProbeReadsDefaults() {
        var probe = new EnvironmentAttributeProbe();
        probe.reset();
        assertEquals(SKY_LIGHT_FACTOR.defaultValue(), probe.getValue(SKY_LIGHT_FACTOR, .25f));
    }

    @Test void constantPrefixAndDimensionCacheDoNotMemoizePosition() {
        int[] calls = new int[2];
        var system = EnvironmentAttributeSystem.builder()
                .addConstantLayer(SKY_LIGHT_LEVEL, value -> { calls[0]++; return value - 1; })
                .addTimeBasedLayer(SKY_LIGHT_LEVEL, (value, tick) -> { calls[1]++; return value - tick; })
                .addPositionalLayer(CLOUD_HEIGHT, (value, pos, weights) -> (float)pos.xCoord)
                .addConstantLayer(CLOUD_HEIGHT, value -> value + 1)
                .build();
        assertEquals(14f, system.getConstantBaseValue(SKY_LIGHT_LEVEL));
        assertEquals(14f, system.getDimensionValue(SKY_LIGHT_LEVEL));
        assertEquals(14f, system.getValue(SKY_LIGHT_LEVEL, new BlockPos(0,0,0)));
        assertTrue(system.isAffectedByPosition(CLOUD_HEIGHT));
        assertEquals(1.5f, system.getValue(CLOUD_HEIGHT, new BlockPos(0,0,0)));
        assertEquals(2.5f, system.getValue(CLOUD_HEIGHT, new BlockPos(1,0,0)));
        system.invalidateTickCache();
        assertEquals(13f, system.getDimensionValue(SKY_LIGHT_LEVEL));
        assertArrayEquals(new int[]{1,2}, calls);
    }

    @Test void weatherAndBounds() {
        var builder = EnvironmentAttributeSystem.builder();
        WeatherAttributes.addBuiltinLayers(builder, new WeatherAttributes.WeatherAccess() {
            public float rainLevel() { return 1; }
            public float thunderLevel() { return 0; }
        });
        var system = builder.build();
        assertEquals(15f - 11f * .3125f, system.getDimensionValue(SKY_LIGHT_LEVEL));
        assertTrue(system.getValue(BEES_STAY_IN_HIVE, new BlockPos(0,0,0)));
        assertTrue(STAR_BRIGHTNESS.valueCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("1.2")).error().isPresent());
        assertTrue(CREATURE_WORLD_GEN_SPAWN_PROBABILITY.valueCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("1")).error().isPresent());
        var map = EnvironmentAttributeMap.builder().modify(STAR_BRIGHTNESS, FloatModifier.ADD, 3f).build();
        assertEquals(1f, EnvironmentAttributeSystem.builder().addConstantLayer(map).build()
                .getValue(STAR_BRIGHTNESS, new BlockPos(0,0,0)));
    }

    @Test void networkFiltersAndRetainsModifierAndVectorColors() {
        var ops = JsonOps.INSTANCE;
        var map = EnvironmentAttributeMap.CODEC.parse(ops, JsonParser.parseString("""
                {"minecraft:visual/star_brightness":{"modifier":"add","argument":0.4},
                 "minecraft:visual/sky_color":"#305080","minecraft:gameplay/monsters_burn":true}
                """)).getOrThrow();
        var synced = EnvironmentAttributeMap.NETWORK_CODEC.parse(ops,
                EnvironmentAttributeMap.NETWORK_CODEC.encodeStart(ops, map).getOrThrow()).getOrThrow();
        assertFalse(synced.contains(MONSTERS_BURN));
        assertEquals(.6f, synced.applyModifier(STAR_BRIGHTNESS,.2f));
        assertEquals(0x305080, ARGB.transparent(ARGB.colorFromVector3f(synced.applyModifier(SKY_COLOR, SKY_COLOR.defaultValue()))));
        assertEquals(360f, SUN_ANGLE.type().partialTickLerp().apply(.5f,350f,10f));
    }
}
