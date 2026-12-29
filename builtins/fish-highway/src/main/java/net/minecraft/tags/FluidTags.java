package net.minecraft.tags;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
public final class FluidTags {
    public static final TagKey<Fluid> SWIMMABLE=TagKey.create(Registries.FLUID,Identifier.parse("minecraft:swimmable"));
    public static final TagKey<Fluid> WATER=TagKey.create(Registries.FLUID,Identifier.parse("minecraft:water"));
    public static final TagKey<Fluid> LAVA=TagKey.create(Registries.FLUID,Identifier.parse("minecraft:lava"));
}
