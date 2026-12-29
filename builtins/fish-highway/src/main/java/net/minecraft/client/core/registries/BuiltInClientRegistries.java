package net.minecraft.client.core.registries;

import static net.neoforged.neoforge.client.registries.NeoForgeClientRegistries.UNBAKED_MODEL_LOADER;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.core.*;
import net.minecraft.resources.*;

import org.moddedmite.fishloader.api.event.ModEvents;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.neoforged.neoforge.client.event.*;

public final class BuiltInClientRegistries {
    public static final Registry<ScreenConstructor<?, ?>> MENU_SCREEN = new MappedRegistry<>(ClientRegistries.MENU_SCREEN);
    public static void validate() {
        var menus = net.minecraft.core.registries.BuiltInRegistries.MENU.keySet();
        if (!menus.equals(MENU_SCREEN.keySet()))
            throw new IllegalStateException("Menu bindings differ: " + menus + " vs " + MENU_SCREEN.keySet());
        MENU_SCREEN.freeze();
        UNBAKED_MODEL_LOADER.freeze();
        validate(PARTICLE_PROVIDER, net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE);
        validate(BLOCK_ENTITY_RENDERER, net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE);
        validate(ENTITY_RENDERER, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE);
    }
    public static final Registry<EntityRendererProvider<?>> ENTITY_RENDERER = new MappedRegistry<>(ClientRegistries.ENTITY_RENDERER);
    public static final Registry<BlockEntityRendererProvider<?>> BLOCK_ENTITY_RENDERER = new MappedRegistry<>(ClientRegistries.BLOCK_ENTITY_RENDERER);
    public static final Registry<ParticleProvider<?>> PARTICLE_PROVIDER = new MappedRegistry<>(ClientRegistries.PARTICLE_PROVIDER);

    private static void validate(Registry<?> children, Registry<?> parents) {
        for (var id : children.keySet())
            if (!parents.containsKey(id)) throw new IllegalStateException("Unbound " + children.key() + " " + id);
        children.freeze();
    }
    public static java.util.List<Registry<?>> tables() {
        return java.util.List.of(MENU_SCREEN, ENTITY_RENDERER, BLOCK_ENTITY_RENDERER, PARTICLE_PROVIDER, UNBAKED_MODEL_LOADER);
    }

    public static void declarations() {
        ModEvents.broadcast(RegisterBlockModelsEvent::new);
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
