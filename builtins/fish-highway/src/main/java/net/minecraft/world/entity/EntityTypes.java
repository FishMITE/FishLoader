package net.minecraft.world.entity;

import net.minecraft.EntityPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class EntityTypes {
    private EntityTypes() {}

    // Players are created by login/respawn, never by the legacy numeric entity factory.
    public static final EntityType<EntityPlayer> PLAYER = EntityType.Builder.<EntityPlayer>of(
            (type, world) -> { throw new UnsupportedOperationException("Players require a session"); },
            MobCategory.MISC).build(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.parse("minecraft:player")));
}
