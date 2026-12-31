package net.neoforged.neoforge.registries;

import net.minecraft.core.component.predicates.DataComponentPredicate;

import java.util.*;
import java.util.function.*;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistrationDiagnostics;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.Item$Properties;
import net.minecraft.ItemBlock;
import net.minecraft.MapColor;
import net.minecraft.Material;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.Curse;
import net.minecraft.Entity;
import net.minecraft.TileEntity;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.bus.api.IEventBus;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.core.registries.BuiltInRegistries;

/** Declarations are inert until the matching mod bus event. */
public class DeferredRegister<T> {
    private record Entry<T>(DeferredHolder<T, ? extends T> holder, Consumer<Registry<T>> publish) {}
    private final ResourceKey<? extends Registry<T>> key;
    private final String namespace;
    private final Map<Identifier, Entry<T>> entries = new LinkedHashMap<>();
    private boolean attached;
    private boolean dispatched;
    private final Map<Identifier, Identifier> aliases = new LinkedHashMap<>();

    public void addAlias(Identifier from, Identifier to) {
        if (dispatched || attached && !RegistryBootstrap.acceptingDeclarations())
            throw new IllegalStateException("Late alias " + from);
        var previous = aliases.putIfAbsent(Objects.requireNonNull(from), Objects.requireNonNull(to));
        if (previous != null && !previous.equals(to)) throw new IllegalArgumentException("Conflicting alias " + from);
    }

    protected DeferredRegister(ResourceKey<? extends Registry<T>> key, String namespace) {
        this.key = Objects.requireNonNull(key);
        this.namespace = Identifier.fromNamespaceAndPath(namespace, "check").getNamespace();
    }

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> key, String namespace) {
        return new DeferredRegister<>(key, namespace);
    }

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        return create(registry.key(), namespace);
    }

    public ResourceKey<? extends Registry<T>> getRegistryKey() { return key; }
    public Identifier getRegistryName() { return key.identifier(); }
    public String getNamespace() { return namespace; }
    public TagKey<T> createTagKey(String path) { return createTagKey(Identifier.fromNamespaceAndPath(namespace, path)); }
    public TagKey<T> createTagKey(Identifier id) { return TagKey.create(key, id); }

    public Collection<DeferredHolder<T, ? extends T>> getEntries() {
        return entries.values().stream().map(Entry::holder).toList();
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> factory) {
        Objects.requireNonNull(factory);
        return register(name, id -> factory.get());
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Function<Identifier, ? extends I> factory) {
        Objects.requireNonNull(factory);
        var id = id(name);
        return declare(this.<I>createHolder(key, id), registry -> {
            if (registry.containsKey(id)) throw new IllegalArgumentException("Already registered " + id);
            if (registry == BuiltInRegistries.BLOCK)
                Highway.registerBlockOnly(id, () -> (Block) factory.apply(id));
            else if (registry == BuiltInRegistries.ITEM)
                Highway.registerItem(id, () -> (Item) factory.apply(id));
            else Registry.register(registry, id, Objects.requireNonNull(factory.apply(id), "Null factory result"));
        });
    }

    protected <I extends T> DeferredHolder<T, I> createHolder(ResourceKey<? extends Registry<T>> registryKey, Identifier key) {
        return DeferredHolder.create(registryKey, key);
    }

    final Identifier id(String name) { return Identifier.fromNamespaceAndPath(namespace, name); }

    final <H extends DeferredHolder<T, ? extends T>> H declare(H holder, Consumer<Registry<T>> publish) {
        var id = holder.getId();
        if (dispatched || attached && !RegistryBootstrap.acceptingDeclarations())
            throw new IllegalStateException("Late declaration " + id + " in " + key);
        if (entries.putIfAbsent(id, new Entry<T>(holder, publish)) != null)
            throw new IllegalArgumentException("Duplicate declaration " + holder.key() + " at "
                    + entries.get(id).holder().declarationSource() + " and " + holder.declarationSource());
        return holder;
    }

    public void register(IEventBus bus) {
        if (attached) throw new IllegalStateException("Already attached " + namespace + " to " + key);
        RegistryBootstrap.track(this, bus);
        bus.addListener(RegisterEvent.class, this::dispatch);
        attached = true;
    }

    @SuppressWarnings("unchecked")
    private void dispatch(RegisterEvent event) {
        if (!key.equals(event.getRegistryKey())) return;
        if (dispatched) throw new IllegalStateException("Repeated RegisterEvent for " + key);
        dispatched = true;
        Registry<T> registry = (Registry<T>) event.getRegistry();
        aliases.forEach(registry::addAlias);
        for (var entry : entries.values()) {
            var holder = entry.holder();

            RegistrationDiagnostics.publish(holder, () -> {
                entry.publish().accept(registry);
                holder.bind(false);
            });
        }
        entries.replaceAll((id, entry) -> new Entry<>(entry.holder(), null));
    }

    // A lambda whose descriptor mentions a game class resolves it immediately.
    // Keep the outer factory erased so headless datagen can load declarations.
    private static <A, B> Function<A, B> lazy(Supplier<Function<A, B>> factory) {
        return value -> factory.get().apply(value);
    }

    private static <T> IntFunction<T> lazyInt(Supplier<IntFunction<T>> factory) {
        return value -> factory.get().apply(value);
    }

    public static Items createItems(String namespace) { return new Items(namespace); }

    public static class Items extends DeferredRegister<Item> {
        protected Items(String namespace) { super(Registries.ITEM, namespace); }

        @Override
        public <I extends Item> DeferredItem<I> register(String name, Supplier<? extends I> factory) {
            Objects.requireNonNull(factory);
            return register(name, id -> factory.get());
        }

        @Override
        @SuppressWarnings("unchecked")
        public <I extends Item> DeferredItem<I> register(String name, Function<Identifier, ? extends I> factory) {
            return (DeferredItem<I>) super.register(name, factory);
        }

        @Override
        protected <I extends Item> DeferredItem<I> createHolder(ResourceKey<? extends Registry<Item>> registryKey, Identifier key) {
            return DeferredItem.createItem(ResourceKey.create(registryKey, key));
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item$Properties, ? extends I> factory) {
            return register(name, lazy(() -> id -> factory.apply(new Item$Properties().setId(ResourceKey.create(Registries.ITEM, id)))));
        }

        public DeferredItem<Item> registerSimpleItem(String name) {
            return registerItem(name, lazy(() -> Item::new));
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item$Properties, ? extends I> factory, UnaryOperator<Item$Properties> properties) {
            return register(name, lazy(() -> id -> factory.apply(properties.apply(new Item$Properties()).setId(ResourceKey.create(Registries.ITEM, id)))));
        }

        public DeferredItem<Item> registerSimpleItem(String name, UnaryOperator<Item$Properties> properties) {
            return registerItem(name, lazy(() -> Item::new), properties);
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item$Properties, ? extends I> factory, Supplier<Item$Properties> properties) {
            return register(name, lazy(() -> id -> factory.apply(properties.get().setId(ResourceKey.create(Registries.ITEM, id)))));
        }

        public DeferredItem<Item> registerSimpleItem(String name, Supplier<Item$Properties> properties) {
            return registerItem(name, lazy(() -> Item::new), properties);
        }

        public DeferredItem<ItemBlock> registerSimpleBlockItem(String name, Supplier<? extends Block> block, Supplier<Item$Properties> properties) {
            return registerItem(name, props -> new ItemBlock(block.get(), props), () -> properties.get().useBlockDescriptionPrefix());
        }

        public DeferredItem<ItemBlock> registerSimpleBlockItem(String name, Supplier<? extends Block> block, UnaryOperator<Item$Properties> properties) {
            return registerSimpleBlockItem(name, block, () -> properties.apply(new Item$Properties()));
        }

        public DeferredItem<ItemBlock> registerSimpleBlockItem(String name, Supplier<? extends Block> block) {
            return registerSimpleBlockItem(name, block, UnaryOperator.identity());
        }

        public DeferredItem<ItemBlock> registerSimpleBlockItem(Holder<Block> block, Supplier<Item$Properties> properties) {
            return registerSimpleBlockItem(block.unwrapKey().orElseThrow().identifier().getPath(), block::value, properties);
        }

        public DeferredItem<ItemBlock> registerSimpleBlockItem(Holder<Block> block, UnaryOperator<Item$Properties> properties) {
            return registerSimpleBlockItem(block, () -> properties.apply(new Item$Properties()));
        }

        public DeferredItem<ItemBlock> registerSimpleBlockItem(Holder<Block> block) {
            return registerSimpleBlockItem(block, UnaryOperator.identity());
        }
    }

    public static Blocks createBlocks(String namespace) { return new Blocks(namespace); }

    public static class Blocks extends DeferredRegister<Block> {
        protected Blocks(String namespace) { super(Registries.BLOCK, namespace); }

        @Override
        public <I extends Block> DeferredBlock<I> register(String name, Supplier<? extends I> factory) {
            Objects.requireNonNull(factory);
            return register(name, id -> factory.get());
        }

        @Override
        @SuppressWarnings("unchecked")
        public <I extends Block> DeferredBlock<I> register(String name, Function<Identifier, ? extends I> factory) {
            return (DeferredBlock<I>) super.register(name, factory);
        }

        @Override
        protected <I extends Block> DeferredBlock<I> createHolder(ResourceKey<? extends Registry<Block>> registryKey, Identifier key) {
            return DeferredBlock.createBlock(ResourceKey.create(registryKey, key));
        }

        public <I extends Block> DeferredBlock<I> registerBlock(String name, Function<Properties, ? extends I> factory) {
            return register(name, lazy(() -> id -> factory.apply(Properties.of().material(Material.stone).setId(ResourceKey.create(Registries.BLOCK, id)))));
        }

        public DeferredBlock<Block> registerSimpleBlock(String name) {
            return registerBlock(name, lazy(() -> Block::new));
        }

        public <I extends Block> DeferredBlock<I> registerBlock(String name, Function<Properties, ? extends I> factory, UnaryOperator<Properties> properties) {
            return register(name, lazy(() -> id -> factory.apply(properties.apply(Properties.of().material(Material.stone)).setId(ResourceKey.create(Registries.BLOCK, id)))));
        }

        public DeferredBlock<Block> registerSimpleBlock(String name, UnaryOperator<Properties> properties) {
            return registerBlock(name, lazy(() -> Block::new), properties);
        }

        public <I extends Block> DeferredBlock<I> registerBlock(String name, Function<Properties, ? extends I> factory, Supplier<Properties> properties) {
            return register(name, lazy(() -> id -> factory.apply(properties.get().setId(ResourceKey.create(Registries.BLOCK, id)))));
        }

        public DeferredBlock<Block> registerSimpleBlock(String name, Supplier<Properties> properties) {
            return registerBlock(name, lazy(() -> Block::new), properties);
        }
    }

    public static Entities createEntities(String namespace) { return new Entities(namespace); }
    public static BlockEntities createBlockEntities(String namespace) { return new BlockEntities(namespace); }
    public static MobEffects createMobEffects(String namespace) { return new MobEffects(namespace); }
    public static NativeEnchantments createNativeEnchantments(String namespace) { return new NativeEnchantments(namespace); }
    public static Materials createMaterials(String namespace) { return new Materials(namespace); }
    public static Curses createCurses(String namespace) { return new Curses(namespace); }

    public static ComponentPredicates createDataComponentPredicates(String namespace) {
        return new ComponentPredicates(namespace);
    }

    public static final class ComponentPredicates extends DeferredRegister<DataComponentPredicate.Type<?>> {
        private ComponentPredicates(String namespace) { super(Registries.DATA_COMPONENT_PREDICATE_TYPE, namespace); }

        public <P extends DataComponentPredicate> DeferredHolder<DataComponentPredicate.Type<?>, DataComponentPredicate.Type<P>>
                registerPredicate(DataComponentPredicate.NamedType<P> definition) {
            if (!getNamespace().equals(definition.id().getNamespace()))
                throw new IllegalArgumentException("Wrong predicate namespace " + definition.id());
            return register(definition.id().getPath(), () -> definition);
        }

        public <P extends DataComponentPredicate> DeferredHolder<DataComponentPredicate.Type<?>, DataComponentPredicate.Type<P>>
                registerPredicate(String name, Class<P> valueClass, com.mojang.serialization.Codec<P> codec) {
            return register(name, () -> new DataComponentPredicate.ConcreteType<>(valueClass, codec));
        }
    }

    public static DataComponents createDataComponents(String namespace) {
        return createDataComponents(Registries.DATA_COMPONENT_TYPE, namespace);
    }

    public static DataComponents createDataComponents(ResourceKey<Registry<DataComponentType<?>>> key, String namespace) {
        return new DataComponents(key, namespace);
    }

    public static final class DataComponents extends DeferredRegister<DataComponentType<?>> {
        private DataComponents(ResourceKey<Registry<DataComponentType<?>>> key, String namespace) { super(key, namespace); }

        public <D> DeferredHolder<DataComponentType<?>, DataComponentType<D>> registerComponentType(
                net.minecraft.data.recipes.ComponentData.Key<D> key, UnaryOperator<DataComponentType.Builder<D>> configure) {
            if (!getNamespace().equals(key.id().getNamespace()))
                throw new IllegalArgumentException("Wrong component namespace " + key.id());
            return registerComponentType(key.type(configure));
        }

        public <D> DeferredHolder<DataComponentType<?>, DataComponentType<D>> registerComponentType(DataComponentType<D> type) {
            if (type.declaredId() == null || !getNamespace().equals(type.declaredId().getNamespace()))
                throw new IllegalArgumentException("Expected a component named in " + getNamespace());
            return register(type.declaredId().getPath(), () -> type);
        }

        public <D> DeferredHolder<DataComponentType<?>, DataComponentType<D>> registerComponentType(
                String name, UnaryOperator<DataComponentType.Builder<D>> configure) {
            return register(name, () -> configure.apply(DataComponentType.<D>builder()).build());
        }
    }

    public static final class Entities extends DeferredRegister<EntityType<?>> {
        private Entities(String namespace) { super(Registries.ENTITY_TYPE, namespace); }

        public <E extends Entity> DeferredHolder<EntityType<?>, EntityType<E>> registerEntityType(
                String name, Class<E> type, EntityType.EntityFactory<E> factory, MobCategory category) {
            return registerEntityType(name, type, factory, category, UnaryOperator.identity());
        }

        public <E extends Entity> DeferredHolder<EntityType<?>, EntityType<E>> registerEntityType(
                String name, Class<E> type, EntityType.EntityFactory<E> factory, MobCategory category,
                UnaryOperator<EntityType.Builder<E>> configure) {
            return register(name, id -> configure.apply(EntityType.Builder.of(factory, category))
                    .build(Highway.entityTypeKey(id), type));
        }
    }

    public static final class BlockEntities extends DeferredRegister<BlockEntityType<?>> {
        private BlockEntities(String namespace) { super(Registries.BLOCK_ENTITY_TYPE, namespace); }

        @SafeVarargs
        public final <E extends TileEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<E>> registerBlockEntityType(
                String name, Class<E> type, Supplier<E> factory, Supplier<? extends Block>... blocks) {
            var targets = List.of(blocks);
            return register(name, id -> BlockEntityType.Builder.of(factory,
                    targets.stream().map(Supplier::get).toArray(Block[]::new)).build(Highway.blockEntityTypeKey(id), type));
        }
    }

    public static final class MobEffects extends DeferredRegister<Potion> {
        private MobEffects(String namespace) { super(Registries.MOB_EFFECT, namespace); }

        public <E extends Potion> DeferredHolder<Potion, E> registerMobEffect(String name, IntFunction<E> factory) {
            Objects.requireNonNull(factory);
            var id = id(name);
            return declare(this.<E>createHolder(Registries.MOB_EFFECT, id), registry -> {
                if (registry.containsKey(id)) throw new IllegalArgumentException("Already registered " + id);
                Highway.registerMobEffect(id, factory);
            });
        }
    }

    public static final class NativeEnchantments extends DeferredRegister<Enchantment> {
        private NativeEnchantments(String namespace) { super(Registries.NATIVE_ENCHANTMENT, namespace); }

        public <E extends Enchantment> DeferredHolder<Enchantment, E> registerNativeEnchantment(String name, IntFunction<E> factory) {
            Objects.requireNonNull(factory);
            var id = id(name);
            return declare(this.<E>createHolder(Registries.NATIVE_ENCHANTMENT, id), registry -> {
                if (registry.containsKey(id)) throw new IllegalArgumentException("Already registered " + id);
                Highway.registerNativeEnchantment(id, factory);
            });
        }
    }

    public static final class Materials extends DeferredRegister<Material> {
        private Materials(String namespace) { super(Registries.MATERIAL, namespace); }

        public DeferredHolder<Material, Material> registerMaterial(String name, UnaryOperator<Material> configure) {
            Objects.requireNonNull(configure);
            return register(name, lazy(() -> id -> Objects.requireNonNull(
                    configure.apply(new Material(id.getNamespace() + "." + id.getPath())),
                    "Null material result")));
        }

        public DeferredHolder<Material, Material> registerMaterial(String name, MapColor color, UnaryOperator<Material> configure) {
            Objects.requireNonNull(configure);
            return register(name, lazy(() -> id -> Objects.requireNonNull(
                    configure.apply(new Material(id.getNamespace() + "." + id.getPath(), color)),
                    "Null material result")));
        }
    }

    public static final class Curses extends DeferredRegister<Curse> {
        private Curses(String namespace) { super(Registries.CURSE, namespace); }

        public <E extends Curse> DeferredHolder<Curse, E> registerCurse(String name, IntFunction<E> factory) {
            Objects.requireNonNull(factory);
            var id = id(name);
            return declare(this.<E>createHolder(Registries.CURSE, id), registry -> {
                if (registry.containsKey(id)) throw new IllegalArgumentException("Already registered " + id);
                Highway.registerCurse(id, factory);
            });
        }

        public DeferredHolder<Curse, Curse> registerSimpleCurse(String name) {
            var id = id(name);
            String key = id.getNamespace() + "." + id.getPath();
            return registerCurse(name, lazyInt(() -> slot -> new Curse(slot, key)));
        }
    }
}
