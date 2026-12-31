package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.*;

/** 26.4 DimensionTypes defaults for native R196 providers. No terrain or provider replacement. */
public final class NativeEnvironment {
    private NativeEnvironment() {}

    public static final EnvironmentAttributeMap OVERWORLD = EnvironmentAttributeMap.builder()
            .set(EnvironmentAttributes.FOG_COLOR, ARGB.vector3fFromRGB24(-4138753))
            .set(EnvironmentAttributes.SKY_COLOR, ARGB.vector3fFromRGB24(0x78a7ff))
            .set(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, ARGB.vector3fFromRGB24(-16119286))
            .set(EnvironmentAttributes.CLOUD_COLOR, ARGB.vector4fFromARGB32(0xccffffff))
            .set(EnvironmentAttributes.CLOUD_HEIGHT, 192.33F)
            .set(EnvironmentAttributes.HAS_SKY_OCCLUDER, true)
            .set(EnvironmentAttributes.BACKGROUND_MUSIC, BackgroundMusic.OVERWORLD)
            .set(EnvironmentAttributes.BED_RULE, BedRule.CAN_SLEEP_WHEN_DARK)
            .set(EnvironmentAttributes.STRAW_BED_RULE, BedRule.DESTROY_ON_LEAVE)
            .set(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, false)
            .set(EnvironmentAttributes.NETHER_PORTAL_SPAWNS_PIGLINS, true)
            .set(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.LEGACY_CAVE_SETTINGS)
            .build();

    public static final EnvironmentAttributeMap NETHER = EnvironmentAttributeMap.builder()
            .set(EnvironmentAttributes.FOG_START_DISTANCE, 10.0F)
            .set(EnvironmentAttributes.FOG_END_DISTANCE, 96.0F)
            .set(EnvironmentAttributes.SKY_LIGHT_COLOR, ARGB.vector3fFromRGB24(0x7a7aff))
            .set(EnvironmentAttributes.SKY_LIGHT_LEVEL, 4.0F)
            .set(EnvironmentAttributes.SKY_LIGHT_FACTOR, 0.0F)
            .set(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, ARGB.vector3fFromRGB24(-13621215))
            .set(EnvironmentAttributes.DEFAULT_DRIPSTONE_PARTICLE, ParticleTypes.DRIPPING_DRIPSTONE_LAVA)
            .set(EnvironmentAttributes.BED_RULE, BedRule.DESTROY_ON_USE)
            .set(EnvironmentAttributes.STRAW_BED_RULE, BedRule.DESTROY_ON_USE)
            .set(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, true)
            .set(EnvironmentAttributes.WATER_EVAPORATES, true)
            .set(EnvironmentAttributes.FAST_LAVA, true)
            .set(EnvironmentAttributes.PIGLINS_ZOMBIFY, false)
            .set(EnvironmentAttributes.CAN_START_RAID, false)
            .set(EnvironmentAttributes.SNOW_GOLEM_MELTS, true)
            .build();

    public static final EnvironmentAttributeMap END = EnvironmentAttributeMap.builder()
            .set(EnvironmentAttributes.FOG_COLOR, ARGB.vector3fFromRGB24(-15199464))
            .set(EnvironmentAttributes.SKY_LIGHT_COLOR, ARGB.vector3fFromRGB24(-5480243))
            .set(EnvironmentAttributes.SKY_COLOR, ARGB.vector3fFromRGB24(-16777216))
            .set(EnvironmentAttributes.SKY_LIGHT_FACTOR, 0.0F)
            .set(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, ARGB.vector3fFromRGB24(-12630209))
            .set(EnvironmentAttributes.BACKGROUND_MUSIC, new BackgroundMusic(new Music(
                    Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.parse("minecraft:music.end"))), 6000, 24000, true)))
            .set(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.LEGACY_CAVE_SETTINGS)
            .set(EnvironmentAttributes.BED_RULE, BedRule.DESTROY_ON_USE)
            .set(EnvironmentAttributes.STRAW_BED_RULE, BedRule.DESTROY_ON_USE)
            .set(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, false)
            .build();
}
