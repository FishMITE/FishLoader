package net.neoforged.neoforge.client.registries;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.core.registries.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.neoforged.neoforge.registries.*;

import net.minecraft.core.particles.*;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class DependentDeferredRegister {
    public static MenuScreen createMenuScreens(String namespace) { return new MenuScreen(namespace); }
    public static final class MenuScreen extends DeferredRegister<ScreenConstructor<?, ?>> {
        private MenuScreen(String namespace) { super(ClientRegistries.MENU_SCREEN, namespace); }
        public <M extends AbstractContainerMenu, S extends GuiContainer & MenuAccess<M>>
        DeferredHolder<ScreenConstructor<?, ?>, ScreenConstructor<M,S>> registerScreen(
                DeferredHolder<MenuType<?>, MenuType<M>> holder, ScreenConstructor<M,S> factory) {
            if (!holder.getId().getNamespace().equals(getNamespace())) throw new IllegalArgumentException("Foreign menu");
            return register(holder.getId().getPath(), () -> factory);
        }
    }

    public static EntityRenderers createEntityRenderers(String namespace) { return new EntityRenderers(namespace); }
    public static final class EntityRenderers extends DeferredRegister<EntityRendererProvider<?>> {
        private EntityRenderers(String namespace) { super(ClientRegistries.ENTITY_RENDERER, namespace); }
        public <T extends Entity> DeferredHolder<EntityRendererProvider<?>, EntityRendererProvider<T>> registerRenderer(
                DeferredHolder<EntityType<?>, ? extends EntityType<T>> holder, EntityRendererProvider<T> factory) {
            if (!holder.getId().getNamespace().equals(getNamespace())) throw new IllegalArgumentException("Foreign binding");
            return register(holder.getId().getPath(), () -> factory);
        }
    }

    public static BlockEntityRenderers createBlockEntityRenderers(String namespace) { return new BlockEntityRenderers(namespace); }
    public static final class BlockEntityRenderers extends DeferredRegister<BlockEntityRendererProvider<?>> {
        private BlockEntityRenderers(String namespace) { super(ClientRegistries.BLOCK_ENTITY_RENDERER, namespace); }
        public <T extends TileEntity> DeferredHolder<BlockEntityRendererProvider<?>, BlockEntityRendererProvider<T>> registerRenderer(
                DeferredHolder<BlockEntityType<?>, ? extends BlockEntityType<T>> holder, BlockEntityRendererProvider<T> factory) {
            if (!holder.getId().getNamespace().equals(getNamespace())) throw new IllegalArgumentException("Foreign binding");
            return register(holder.getId().getPath(), () -> factory);
        }
    }

    public static ParticleProviders createParticleProviders(String namespace) { return new ParticleProviders(namespace); }
    public static final class ParticleProviders extends DeferredRegister<ParticleProvider<?>> {
        private ParticleProviders(String namespace) { super(ClientRegistries.PARTICLE_PROVIDER, namespace); }
        public <T extends ParticleOptions> DeferredHolder<ParticleProvider<?>, ParticleProvider<T>> registerProvider(
                DeferredHolder<ParticleType<?>, ? extends ParticleType<T>> holder, java.util.function.Supplier<? extends ParticleProvider<T>> factory) {
            if (!holder.getId().getNamespace().equals(getNamespace())) throw new IllegalArgumentException("Foreign binding");
            return register(holder.getId().getPath(), () -> factory.get());
        }
        public <T extends ParticleOptions> DeferredHolder<ParticleProvider<?>, ParticleProvider<T>> registerSpriteRegistration(
                DeferredHolder<ParticleType<?>, ? extends ParticleType<T>> holder,
                java.util.function.Function<SpriteSet, ParticleProvider<T>> factory) {
            return registerProvider(holder, () -> factory.apply(ParticleSprites.bind(holder.getId())));
        }
    }
}
