package net.minecraft.client.core.registries;

import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.core.*;
import net.minecraft.resources.*;

import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public final class ClientRegistries {
    public static final ResourceKey<Registry<ScreenConstructor<?, ?>>> MENU_SCREEN =
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:menu_screen"));
    public static final ResourceKey<Registry<EntityRendererProvider<?>>> ENTITY_RENDERER = ResourceKey.createRegistryKey(Identifier.parse("minecraft:entity_renderer"));
    public static final ResourceKey<Registry<BlockEntityRendererProvider<?>>> BLOCK_ENTITY_RENDERER = ResourceKey.createRegistryKey(Identifier.parse("minecraft:block_entity_renderer"));
    public static final ResourceKey<Registry<ParticleProvider<?>>> PARTICLE_PROVIDER = ResourceKey.createRegistryKey(Identifier.parse("minecraft:particle_provider"));
}
