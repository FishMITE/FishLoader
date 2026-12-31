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

import java.util.function.Supplier;
import java.util.function.Function;

public class DependentDeferredRegister<A, B> extends DeferredRegister<B> {
    public static <A, B> DependentDeferredRegister<A, B> createDependent(ResourceKey<? extends Registry<B>> registryKey, String namespace) {
        return new DependentDeferredRegister<>(registryKey, namespace);
    }

    protected DependentDeferredRegister(ResourceKey<? extends Registry<B>> registryKey, String namespace) {
        super(registryKey, namespace);
    }

    public final <I extends B> DeferredHolder<B, I> register(Holder<A> holder, Supplier<? extends I> sup) {
        return super.register(resolveName(holder), sup);
    }

    public final <I extends B> DeferredHolder<B, I> register(Holder<A> holder, Function<Identifier, ? extends I> func) {
        return super.register(resolveName(holder), func);
    }

    private String resolveName(Holder<A> holder) {
        Identifier identifier = holder.key().identifier();
        if (!identifier.getNamespace().equals(getNamespace())) {
            throw new IllegalArgumentException("Common object's namespace does not match register namespace " + getNamespace());
        }
        return identifier.getPath();
    }

    public static MenuScreen createMenuScreens(String namespace) { return new MenuScreen(namespace); }
    public static final class MenuScreen extends DependentDeferredRegister<MenuType<?>, ScreenConstructor<?, ?>> {
        private MenuScreen(String namespace) { super(ClientRegistries.MENU_SCREEN, namespace); }
        public <M extends AbstractContainerMenu, S extends GuiContainer & MenuAccess<M>>
        DeferredHolder<ScreenConstructor<?, ?>, ScreenConstructor<M,S>> registerScreen(
                DeferredHolder<MenuType<?>, MenuType<M>> holder, ScreenConstructor<M,S> factory) {
            return super.register(holder, () -> factory);
        }
    }

    public static EntityRenderers createEntityRenderers(String namespace) { return new EntityRenderers(namespace); }
    public static final class EntityRenderers extends DependentDeferredRegister<EntityType<?>, EntityRendererProvider<?>> {
        private EntityRenderers(String namespace) { super(ClientRegistries.ENTITY_RENDERER, namespace); }
        public <T extends Entity> DeferredHolder<EntityRendererProvider<?>, EntityRendererProvider<T>> registerRenderer(
                DeferredHolder<EntityType<?>, ? extends EntityType<T>> holder, EntityRendererProvider<T> factory) {
            return super.register(holder, () -> factory);
        }
    }

    public static BlockEntityRenderers createBlockEntityRenderers(String namespace) { return new BlockEntityRenderers(namespace); }
    public static final class BlockEntityRenderers extends DependentDeferredRegister<BlockEntityType<?>, BlockEntityRendererProvider<?>> {
        private BlockEntityRenderers(String namespace) { super(ClientRegistries.BLOCK_ENTITY_RENDERER, namespace); }
        public <T extends TileEntity> DeferredHolder<BlockEntityRendererProvider<?>, BlockEntityRendererProvider<T>> registerRenderer(
                DeferredHolder<BlockEntityType<?>, ? extends BlockEntityType<T>> holder, BlockEntityRendererProvider<T> factory) {
            return super.register(holder, () -> factory);
        }
    }

    public static ParticleProviders createParticleProviders(String namespace) { return new ParticleProviders(namespace); }
    public static final class ParticleProviders extends DependentDeferredRegister<ParticleType<?>, ParticleProvider<?>> {
        private ParticleProviders(String namespace) {
            super(ClientRegistries.PARTICLE_PROVIDER, namespace);
        }

        public <O extends ParticleOptions, I extends ParticleProvider<O>> DeferredHolder<ParticleProvider<?>, ParticleProvider<O>> registerProvider(
                DeferredHolder<ParticleType<?>, ? extends ParticleType<O>> holder, Supplier<? extends I> sup) {
            return super.register(holder, sup);
        }

        public <O extends ParticleOptions> DeferredHolder<ParticleProvider<?>, ParticleProvider<O>> registerSpriteRegistration(
                DeferredHolder<ParticleType<?>, ? extends ParticleType<O>> holder,
                ParticleResources.SpriteParticleRegistration<O> registration) {
            return super.register(holder, () -> ParticleResources.instantiateSpriteParticleRegistration(holder.value(), registration));
        }
    }
}
