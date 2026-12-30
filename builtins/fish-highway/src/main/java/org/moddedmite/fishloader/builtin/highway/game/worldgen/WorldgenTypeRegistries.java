package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierTypes;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.FloatProviders;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarverTypes;

/** Shared by standalone terrain compilation and the game registry bootstrap. */
public final class WorldgenTypeRegistries {
    private WorldgenTypeRegistries() {}

    public static final MappedRegistry<MapCodec<? extends FloatProvider>> FLOAT_PROVIDER_TYPE = new MappedRegistry<>(Registries.FLOAT_PROVIDER_TYPE);
    public static final MappedRegistry<MapCodec<? extends IntProvider>> INT_PROVIDER_TYPE = new MappedRegistry<>(Registries.INT_PROVIDER_TYPE);
    public static final MappedRegistry<MapCodec<? extends WorldCarver>> CARVER_TYPE = new MappedRegistry<>(Registries.CARVER_TYPE);

    public static final MappedRegistry<MapCodec<? extends PlacementModifier>> PLACEMENT_MODIFIER_TYPE = new MappedRegistry<>(Registries.PLACEMENT_MODIFIER_TYPE);

    static {
        FloatProviders.bootstrap(FLOAT_PROVIDER_TYPE);
        IntProviders.bootstrap(INT_PROVIDER_TYPE);
        WorldCarverTypes.bootstrap(CARVER_TYPE);
        PlacementModifierTypes.bootstrap(PLACEMENT_MODIFIER_TYPE);
    }
}
