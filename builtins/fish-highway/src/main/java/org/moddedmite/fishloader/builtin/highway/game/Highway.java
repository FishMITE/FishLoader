package org.moddedmite.fishloader.builtin.highway.game;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.TerrainPass;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.Block;
import net.minecraft.IBlockAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.Entity;
import net.minecraft.TileEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.Curse;
import net.minecraft.Material;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.util.BitSet;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.IntFunction;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Register MITE content on the game initialization thread. Blocks include an item form unless registered with blockOnly. */
public final class Highway {
    private Highway() {}

    public interface CachedStates {
        BlockState highway$cachedState(int x, int y, int z);
    }

    /** Matches the registered item independently of subtype, damage and NBT. */
    public static boolean is(net.minecraft.ItemStack stack, net.minecraft.tags.TagKey<Item> tag) {
        if (stack == null) return false;
        Item item = stack.getItem();
        return item != null && ITEM.wrapAsHolder(item).is(tag);
    }

    /** Read full state from the current rendering cache without requesting neighboring chunks. */
    public static BlockState getBlockState(IBlockAccess view, int x, int y, int z) {
        if (view instanceof CachedStates cache) return cache.highway$cachedState(x, y, z);
        if (view instanceof WorldBlockStateAccess world) return world.getBlockState(new BlockPos(x, y, z));
        var block = view.getBlock(x, y, z);
        return block == null ? BlockState.AIR : BlockState.of(block, view.getBlockMetadata(x, y, z));
    }

    /** Call after block registration, before freeze. Placement still decides the legacy metadata. */
    public static void preserveOnItem(Block block, Property<?>... properties) {
        BlockItemState.register(block, properties);
    }

    private static final TreeMap<String, TerrainPass> TERRAIN = new TreeMap<>();

    /** Register a deterministic terrain pass before registry freeze. */
    public static void registerTerrainPass(Identifier name, TerrainPass pass) {
        RegistryBootstrap.checkWritable();
        if (TERRAIN.putIfAbsent(name.toString(), Objects.requireNonNull(pass)) != null) {
            throw new IllegalArgumentException("Duplicate terrain pass " + name);
        }
    }

    public static void generateTerrain(net.minecraft.Chunk chunk) {
        if (TERRAIN.isEmpty() || !BuiltInRegistries.isFrozen()) return;
        var terrain = new TerrainPass.Terrain(chunk);
        for (var pass : TERRAIN.values()) pass.generate(chunk.worldObj, terrain);
    }

    /** Exact class lookup. Subclasses must have their own binding. */
    public static Optional<EntityType<?>> getEntityType(Class<? extends Entity> type) {
        BuiltInRegistries.bootStrap();
        return Optional.ofNullable(EntityBindings.entity(Objects.requireNonNull(type)));
    }

    public static Optional<BlockEntityType<?>> getBlockEntityType(Block block) {
        BuiltInRegistries.bootStrap();
        return Optional.ofNullable(EntityBindings.blockEntity(Objects.requireNonNull(block)));
    }

    public static Optional<BlockEntityType<?>> getBlockEntityType(Class<? extends TileEntity> type) {
        BuiltInRegistries.bootStrap();
        return Optional.ofNullable(EntityBindings.blockEntity(Objects.requireNonNull(type)));
    }

    public static <T extends TileEntity> BlockEntityType<T> registerBlockEntityType(
            Identifier name, Class<T> implementation, BlockEntityType.Builder<T> builder) {
        return registerBlockEntityType(blockEntityTypeKey(name), implementation, builder);
    }

    public static <T extends TileEntity> BlockEntityType<T> registerBlockEntityType(
            ResourceKey<BlockEntityType<?>> key, Class<T> implementation, BlockEntityType.Builder<T> builder) {
        return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, key, builder.build(key, implementation));
    }

    public static <T extends Entity> EntityType<T> registerEntityType(
            Identifier name, Class<T> implementation, EntityType.Builder<T> builder) {
        return registerEntityType(entityTypeKey(name), implementation, builder);
    }

    public static <T extends Entity> EntityType<T> registerEntityType(
            ResourceKey<EntityType<?>> key, Class<T> implementation, EntityType.Builder<T> builder) {
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key, implementation));
    }

    public static ResourceKey<BlockEntityType<?>> blockEntityTypeKey(Identifier name) {
        return ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, name);
    }

    public static ResourceKey<Potion> potionKey(Identifier name) {
        return ResourceKey.create(Registries.POTION, name);
    }

    public static ResourceKey<Enchantment> enchantmentKey(Identifier name) {
        return ResourceKey.create(Registries.ENCHANTMENT, name);
    }

    public static ResourceKey<Material> materialKey(Identifier name) {
        return ResourceKey.create(Registries.MATERIAL, name);
    }

    public static ResourceKey<Curse> curseKey(Identifier name) {
        return ResourceKey.create(Registries.CURSE, name);
    }

    /** The MITE constructor must already have placed the value in Material.materials. */
    public static <T extends Material> T registerMaterial(Identifier name, T material) {
        BuiltInRegistries.bootStrap();
        return Registry.register(BuiltInRegistries.MATERIAL, materialKey(name), Objects.requireNonNull(material));
    }

    /** The MITE constructor must already have placed the value in its legacy numeric array. */
    public static Potion registerPotion(Identifier name, Potion potion) {
        BuiltInRegistries.bootStrap();
        return Registry.register(BuiltInRegistries.POTION, potionKey(name), Objects.requireNonNull(potion));
    }

    /** The MITE constructor must already have placed the value in its legacy numeric array. */
    public static Enchantment registerEnchantment(Identifier name, Enchantment enchantment) {
        BuiltInRegistries.bootStrap();
        return Registry.register(BuiltInRegistries.ENCHANTMENT, enchantmentKey(name), Objects.requireNonNull(enchantment));
    }

    /** The MITE constructor must already have placed the value in Curse.cursesList. */
    public static Curse registerCurse(Identifier name, Curse curse) {
        BuiltInRegistries.bootStrap();
        return Registry.register(BuiltInRegistries.CURSE, curseKey(name), Objects.requireNonNull(curse));
    }

    /** Allocates a free legacy slot before invoking the MITE constructor factory. */
    public static <T extends Curse> T registerCurse(Identifier name, IntFunction<T> factory) {
        BuiltInRegistries.bootStrap();
        Objects.requireNonNull(factory);
        for (int id = 17; id < Curse.cursesList.length; id++) {
            if (Curse.cursesList[id] != null) continue;
            T curse = Objects.requireNonNull(factory.apply(id), "Curse factory returned null for " + name);
            if (curse.id != id || Curse.cursesList[id] != curse) {
                throw new IllegalStateException("Curse factory did not claim allocated slot " + id + " for " + name);
            }
            return Registry.register(BuiltInRegistries.CURSE, curseKey(name), curse);
        }
        throw new IllegalStateException("No free MITE curse slot for " + name);
    }

    /** Allocates a free legacy slot before invoking the MITE constructor factory. */
    public static <T extends Potion> T registerPotion(Identifier name, IntFunction<T> factory) {
        BuiltInRegistries.bootStrap();
        Objects.requireNonNull(factory);
        for (int id = 24; id < Potion.potionTypes.length; id++) {
            if (Potion.potionTypes[id] != null) continue;
            T potion = Objects.requireNonNull(factory.apply(id), "Potion factory returned null for " + name);
            if (potion.getId() != id || Potion.potionTypes[id] != potion) {
                throw new IllegalStateException("Potion factory did not claim allocated slot " + id + " for " + name);
            }
            return Registry.register(BuiltInRegistries.POTION, potionKey(name), potion);
        }
        throw new IllegalStateException("No free MITE potion slot for " + name);
    }

    /** Allocates a free legacy slot before invoking the MITE constructor factory. */
    public static <T extends Enchantment> T registerEnchantment(Identifier name, IntFunction<T> factory) {
        BuiltInRegistries.bootStrap();
        Objects.requireNonNull(factory);
        for (int id = Enchantment.enchantmentsList.length - 1; id >= 0; id--) {
            if (Enchantment.enchantmentsList[id] != null) continue;
            T enchantment = Objects.requireNonNull(factory.apply(id), "Enchantment factory returned null for " + name);
            if (enchantment.effectId != id || Enchantment.enchantmentsList[id] != enchantment) {
                throw new IllegalStateException("Enchantment factory did not claim allocated slot " + id + " for " + name);
            }
            return Registry.register(BuiltInRegistries.ENCHANTMENT, enchantmentKey(name), enchantment);
        }
        throw new IllegalStateException("No free MITE enchantment slot for " + name);
    }

    public static ResourceKey<EntityType<?>> entityTypeKey(Identifier name) {
        return ResourceKey.create(Registries.ENTITY_TYPE, name);
    }

    public static ResourceKey<Item> itemKey(Identifier name) {
        return ResourceKey.create(Registries.ITEM, name);
    }

    public static ResourceKey<Block> blockKey(Identifier name) {
        return ResourceKey.create(Registries.BLOCK, name);
    }

    /** A same-named standalone item is not a block form. Vanilla forms can have different names. */
    public static Optional<ItemBlock> getBlockItem(Block block) {
        int slot = BLOCK.getId(Objects.requireNonNull(block));
        if (slot >= 0 && ITEM.byId(ConstructionContext.formId(block)) instanceof ItemBlock form && form.getBlock() == block) {
            return Optional.of(form);
        }
        return Optional.empty();
    }

    private static <T> Identifier checkedName(ResourceKey<T> key, ResourceKey<Registry<T>> registry) {
        if (!key.isFor(registry)) throw new IllegalArgumentException(key + " does not belong to " + registry);
        return key.identifier();
    }

    public static <T extends Item> T registerItem(ResourceKey<Item> key, Supplier<T> factory) {
        return registerItem(checkedName(key, Registries.ITEM), factory);
    }

    public static <T extends Item> T registerItem(Identifier name, Supplier<T> factory) {
        var batch = batch();
        var item = batch.item(name, factory);
        batch.register();
        return item.get();
    }

    public static <B extends Block> B registerBlock(ResourceKey<Block> key, Supplier<B> factory) {
        return registerBlock(checkedName(key, Registries.BLOCK), factory);
    }

    public static <B extends Block> B registerBlock(Identifier name, Supplier<B> factory) {
        return registerBlock(name, factory, ItemBlock::new);
    }

    public static <B extends Block> B registerBlock(ResourceKey<Block> key, Supplier<B> factory,
                                                    Function<? super B, ? extends ItemBlock> form) {
        return registerBlock(checkedName(key, Registries.BLOCK), factory, form);
    }

    public static <B extends Block> B registerBlock(Identifier name, Supplier<B> factory,
                                                    Function<? super B, ? extends ItemBlock> form) {
        var batch = batch();
        var block = batch.block(name, factory, form);
        batch.register();
        return block.get();
    }

    public static <B extends Block> B registerBlockOnly(ResourceKey<Block> key, Supplier<B> factory) {
        return registerBlockOnly(checkedName(key, Registries.BLOCK), factory);
    }

    public static <B extends Block> B registerBlockOnly(Identifier name, Supplier<B> factory) {
        var batch = batch();
        var block = batch.blockOnly(name, factory);
        batch.register();
        return block.get();
    }

    public static Batch batch() {
        return new Batch();
    }

    /** Collect factories, then allocate in Identifier order. Handles become readable after register(). */
    public static final class Batch {
        private record Key(Identifier name, boolean block) {}
        private final TreeMap<Key, Entry<?>> entries = new TreeMap<>(
                java.util.Comparator.comparing(Key::name).thenComparing(Key::block));
        private boolean started;
        private boolean complete;

        private Batch() {}

        public <T extends Item> Supplier<T> item(ResourceKey<Item> key, Supplier<T> factory) {
            return item(checkedName(key, Registries.ITEM), factory);
        }

        public <T extends Item> Supplier<T> item(Identifier name, Supplier<T> factory) {
            Objects.requireNonNull(factory);
            return add(name, false, true, context -> {
                T item = factory.get();
                verifyItem(context.slot(), item, name);
                return item;
            });
        }

        public <B extends Block> Supplier<B> block(ResourceKey<Block> key, Supplier<B> factory) {
            return block(checkedName(key, Registries.BLOCK), factory);
        }

        public <B extends Block> Supplier<B> block(Identifier name, Supplier<B> factory) {
            return block(name, factory, ItemBlock::new);
        }

        public <B extends Block> Supplier<B> block(ResourceKey<Block> key, Supplier<B> factory,
                                                  Function<? super B, ? extends ItemBlock> form) {
            return block(checkedName(key, Registries.BLOCK), factory, form);
        }

        public <B extends Block> Supplier<B> block(Identifier name, Supplier<B> factory,
                                                  Function<? super B, ? extends ItemBlock> form) {
            return addBlock(name, factory, Objects.requireNonNull(form));
        }

        public <B extends Block> Supplier<B> blockOnly(ResourceKey<Block> key, Supplier<B> factory) {
            return blockOnly(checkedName(key, Registries.BLOCK), factory);
        }

        public <B extends Block> Supplier<B> blockOnly(Identifier name, Supplier<B> factory) {
            return addBlock(name, factory, null);
        }

        private <B extends Block> Supplier<B> addBlock(Identifier name, Supplier<B> factory,
                                                       Function<? super B, ? extends ItemBlock> form) {
            Objects.requireNonNull(factory);
            return add(name, true, form != null, context -> {
                B block = factory.get();
                int slot = context.slot();
                if (block == null || block.blockID != slot || Block.blocksList[slot] != block) {
                    throw new IllegalStateException("Wrong block for " + name + " in slot " + slot);
                }
                var init = (BlockInitialization) block;
                init.highway$initializeBlock();
                if (form == null) {
                    context.finishBlockOnly();
                    init.highway$initializeBrightness();
                    return block;
                }
                context.expectBlockItem();
                ItemBlock item = form.apply(block);
                verifyItem(context.itemSlot(), item, name);
                if (item.getBlock() != block) throw new IllegalStateException("Wrong ItemBlock for " + name);
                init.highway$initializeBrightness();
                item.setCraftingDifficultyAsComponent(block.getCraftingDifficultyAsComponent(0));
                item.setMaxStackSize(block.getItemStackLimit());
                return block;
            });
        }

        private <T> Supplier<T> add(Identifier name, boolean block, boolean hasItem, Function<ConstructionContext, T> factory) {
            if (started) throw new IllegalStateException("Batch already started");
            var key = new Key(name, block);
            var other = entries.get(new Key(name, !block));
            if (entries.containsKey(key) || (hasItem && other != null && other.hasItem)) {
                throw new IllegalArgumentException("Duplicate registration " + name);
            }
            var entry = new Entry<>(name, block, hasItem, factory);
            entries.put(key, entry);
            return () -> {
                if (!complete) throw new IllegalStateException("Not yet registered: " + name);
                return entry.value;
            };
        }

        public void register() {
            if (started) throw new IllegalStateException("Batch already started");
            RegistryBootstrap.beginWrite();
            try {
                started = true;
                RegistryBootstrap.checkWritable();
                var legacyBlocks = LegacyBindings.of(Block.class);
                var legacyItems = LegacyBindings.of(Item.class);
                var allocator = new RuntimeIdAllocator(
                        id -> (id < Block.blocksList.length && Block.blocksList[id] != null) || BLOCK.byId(id) != null
                                || legacyBlocks.reserved(id),
                        id -> (id < Item.itemsList.length && Item.itemsList[id] != null) || ITEM.byId(id) != null
                                || legacyItems.reserved(id));
                var blockOnly = new BitSet();
                for (var entry : entries.values()) {
                    if (entry.block) validate(BLOCK, entry.name);
                    if (entry.hasItem) validate(ITEM, entry.name);
                    entry.slot = entry.block ? allocator.reserveBlock() : allocator.reserveItem();
                    entry.itemSlot = entry.block && entry.hasItem ? allocator.reserveForm(entry.slot) : entry.slot;
                    if (!entry.hasItem) blockOnly.set(entry.slot);
                }
                ConstructionContext.claim(allocator.reservations(), blockOnly, allocator.blockReservations());
                try {
                    RuntimeTables.ensureBlocks(allocator.blockReservations().length());
                    RuntimeTables.ensureItems(allocator.reservations().length());
                    for (var entry : entries.values()) entry.construct();
                    // Another factory may have changed a public game array. Check the whole batch first.
                    for (var entry : entries.values()) entry.verify();
                    for (var entry : entries.values()) entry.publish();
                    complete = true;
                } catch (RuntimeException | Error error) {
                    // Constructors mutate global state. A failed launch must not retry against those arrays.
                    RegistryBootstrap.fail(error);
                    throw error;
                }
            } finally {
                RegistryBootstrap.endWrite();
            }
        }
    }

    private static <T> void validate(Registry<T> registry, Identifier name) {
        ((WritableRegistry<T>) registry).validateWrite(ResourceKey.create(registry.key(), name));
    }

    private static void verifyItem(int slot, Item item, Identifier name) {
        if (item == null || item.itemID != slot || Item.itemsList[slot] != item) {
            throw new IllegalStateException("Wrong item for " + name + " in slot " + slot);
        }
    }

    private static final class Entry<T> {
        final Identifier name;
        final boolean block;
        final boolean hasItem;
        final Function<ConstructionContext, T> factory;
        int slot;
        int itemSlot;
        T value;
        Item item;

        Entry(Identifier name, boolean block, boolean hasItem, Function<ConstructionContext, T> factory) {
            this.name = name;
            this.block = block;
            this.hasItem = hasItem;
            this.factory = factory;
        }

        void construct() {
            if ((hasItem && Item.itemsList[itemSlot] != null) || (block && Block.blocksList[slot] != null)) {
                throw new IllegalStateException("Reserved slot changed for " + name);
            }
            var context = new ConstructionContext(name, slot, block, itemSlot);
            value = context.construct(() -> factory.apply(context));
            item = hasItem ? Item.itemsList[itemSlot] : null;
        }

        void verify() {
            if (hasItem) verifyItem(itemSlot, item, name);
            if (block && Block.blocksList[slot] != value) {
                throw new IllegalStateException("Block replaced before registration of " + name);
            }
        }

        void publish() {
            if (block) Registry.register(BLOCK, name, (Block) value);
            if (hasItem) Registry.register(ITEM, name, item);
        }
    }
}
