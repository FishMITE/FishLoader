package net.minecraft.client.core.registries;

import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.core.*;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.texture.atlas.*;
import net.minecraft.resources.*;

import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public final class ClientRegistries {
    public static final Identifier ROOT_REGISTRY_NAME = Identifier.withDefaultNamespace("client_root");

    private static <T> ResourceKey<Registry<T>> createRegistryKey(String name) {
        return ResourceKey.createRegistryKey(ROOT_REGISTRY_NAME, Identifier.withDefaultNamespace(name));
    }

    public static final ResourceKey<Registry<ScreenConstructor<?, ?>>> MENU_SCREEN =
            createRegistryKey("menu_screen");
    public static final ResourceKey<Registry<EntityRendererProvider<?>>> ENTITY_RENDERER = createRegistryKey("entity_renderer");
    public static final ResourceKey<Registry<BlockEntityRendererProvider<?>>> BLOCK_ENTITY_RENDERER = createRegistryKey("block_entity_renderer");
    public static final ResourceKey<Registry<ParticleProvider<?>>> PARTICLE_PROVIDER = createRegistryKey("particle_provider");
    public static final ResourceKey<Registry<MapCodec<? extends SpriteSource>>> SPRITE_SOURCE_TYPE = createRegistryKey("sprite_source_type");
}
