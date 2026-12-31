package net.minecraft.client.core.registries;

import java.util.List;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.core.*;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.texture.atlas.*;
import net.minecraft.resources.*;

import org.moddedmite.fishloader.api.event.ModEvents;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.neoforged.neoforge.client.event.*;

public final class BuiltInClientRegistries {
    private static final MappedRegistry<Registry<?>> ROOT =
            new MappedRegistry<>(ResourceKey.createRegistryKey(ClientRegistries.ROOT_REGISTRY_NAME));
    public static final Registry<BlockEntityRendererProvider<?>> BLOCK_ENTITY_RENDERER = register(ClientRegistries.BLOCK_ENTITY_RENDERER);
    public static final Registry<EntityRendererProvider<?>> ENTITY_RENDERER = register(ClientRegistries.ENTITY_RENDERER);
    public static final Registry<ScreenConstructor<?, ?>> MENU_SCREEN = register(ClientRegistries.MENU_SCREEN);
    public static final Registry<ParticleProvider<?>> PARTICLE_PROVIDER = register(ClientRegistries.PARTICLE_PROVIDER);
    public static final Registry<MapCodec<? extends SpriteSource>> SPRITE_SOURCE_TYPE = register(ClientRegistries.SPRITE_SOURCE_TYPE);

    static {
        Registry.register(PARTICLE_PROVIDER, "minecraft:dripping_dripstone_water", drip(net.minecraft.Material.water));
        Registry.register(PARTICLE_PROVIDER, "minecraft:dripping_dripstone_lava", drip(net.minecraft.Material.lava));
        Registry.register(PARTICLE_PROVIDER, "minecraft:flame", (ParticleProvider<net.minecraft.core.particles.SimpleParticleType>)
                (options, world, x, y, z, vx, vy, vz, random) -> new net.minecraft.EntityFlameFX(world, x, y, z, vx, vy, vz));
        Registry.register(PARTICLE_PROVIDER, "minecraft:smoke", (ParticleProvider<net.minecraft.core.particles.SimpleParticleType>)
                (options, world, x, y, z, vx, vy, vz, random) -> new net.minecraft.EntitySmokeFX(world, x, y, z, vx, vy, vz));
        Registry.register(PARTICLE_PROVIDER, "minecraft:crit", (ParticleProvider<net.minecraft.core.particles.SimpleParticleType>)
                (options, world, x, y, z, vx, vy, vz, random) -> new net.minecraft.EntityCritFX(world, x, y, z, vx, vy, vz));
        SpriteSources.bootstrap((WritableRegistry<MapCodec<? extends SpriteSource>>) SPRITE_SOURCE_TYPE);
    }

    private static ParticleProvider<net.minecraft.core.particles.SimpleParticleType> drip(net.minecraft.Material material) {
        return (options, world, x, y, z, vx, vy, vz, random) -> new net.minecraft.EntityDropParticleFX(world, x, y, z, material);
    }

    public static final Registry<? extends Registry<?>> REGISTRY = ROOT;
    private static final List<Identifier> VANILLA_ORDER = List.copyOf(ROOT.keySet());

    private static <T> Registry<T> register(ResourceKey<Registry<T>> key) {
        return Registry.register(ROOT, key.identifier(), new MappedRegistry<>(key));
    }

    public static List<Identifier> getVanillaRegistrationOrder() {
        return VANILLA_ORDER;
    }

    public static void validate() {
        var menus = net.minecraft.core.registries.BuiltInRegistries.MENU.keySet();
        if (!menus.equals(MENU_SCREEN.keySet()))
            throw new IllegalStateException("Menu bindings differ: " + menus + " vs " + MENU_SCREEN.keySet());
        validate(PARTICLE_PROVIDER, net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE);
        validate(BLOCK_ENTITY_RENDERER, net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE);
        validate(ENTITY_RENDERER, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE);
    }

    private static void validate(Registry<?> children, Registry<?> parents) {
        for (var id : children.keySet())
            if (!parents.containsKey(id)) throw new IllegalStateException("Unbound " + children.key() + " " + id);
    }

    public static void declarations() {
        ModEvents.broadcast(ModelEvent.RegisterStandalone::new);
        ModEvents.broadcast(RegisterColorHandlersEvent.ColorResolvers::new);
        ModEvents.broadcast(RegisterColorHandlersEvent.BlockTintSources::new);
        ModEvents.broadcast(RegisterColorHandlersEvent.ItemColors::new);
        ModEvents.broadcast(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent::new);
        ModEvents.broadcast(EntityRenderersEvent.RegisterLayerDefinitions::new);
        ModEvents.broadcast(EntityRenderersEvent.CreateSkullModels::new);
        ModEvents.broadcast(EntityRenderersEvent.AddLayers::new);
        ModEvents.broadcast(RegisterKeyMappingsEvent::new);
    }
}
