package org.moddedmite.fishloader.builtin.highway.game;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Supplier;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Register MITE content on the game initialization thread. Every block includes an item form. */
public final class Highway {
    private Highway() {}

    public static <T extends Item> T registerItem(Identifier name, Supplier<T> factory) {
        var batch = batch();
        var item = batch.item(name, factory);
        batch.register();
        return item.get();
    }

    public static <B extends Block> B registerBlock(Identifier name, Supplier<B> factory) {
        return registerBlock(name, factory, ItemBlock::new);
    }

    public static <B extends Block> B registerBlock(Identifier name, Supplier<B> factory,
                                                    Function<? super B, ? extends ItemBlock> form) {
        var batch = batch();
        var block = batch.block(name, factory, form);
        batch.register();
        return block.get();
    }

    public static Batch batch() {
        return new Batch();
    }

    /** Collect factories, then allocate in Identifier order. Handles become readable after register(). */
    public static final class Batch {
        private final TreeMap<Identifier, Entry<?>> entries = new TreeMap<>();
        private boolean started;
        private boolean complete;

        private Batch() {}

        public <T extends Item> Supplier<T> item(Identifier name, Supplier<T> factory) {
            Objects.requireNonNull(factory);
            return add(name, false, context -> {
                T item = factory.get();
                verifyItem(context.slot(), item, name);
                return item;
            });
        }

        public <B extends Block> Supplier<B> block(Identifier name, Supplier<B> factory) {
            return block(name, factory, ItemBlock::new);
        }

        public <B extends Block> Supplier<B> block(Identifier name, Supplier<B> factory,
                                                  Function<? super B, ? extends ItemBlock> form) {
            Objects.requireNonNull(factory);
            Objects.requireNonNull(form);
            return add(name, true, context -> {
                B block = factory.get();
                int slot = context.slot();
                if (block == null || block.blockID != slot || Block.blocksList[slot] != block) {
                    throw new IllegalStateException("Wrong block for " + name + " in slot " + slot);
                }
                var init = (BlockInitialization) block;
                init.highway$initializeBlock();
                context.expectBlockItem();
                ItemBlock item = form.apply(block);
                verifyItem(slot, item, name);
                if (item.getBlock() != block) throw new IllegalStateException("Wrong ItemBlock for " + name);
                init.highway$initializeBrightness();
                item.setCraftingDifficultyAsComponent(block.getCraftingDifficultyAsComponent(0));
                item.setMaxStackSize(block.getItemStackLimit());
                return block;
            });
        }

        private <T> Supplier<T> add(Identifier name, boolean block, Function<ConstructionContext, T> factory) {
            if (started) throw new IllegalStateException("Batch already started");
            var entry = new Entry<>(name, block, factory);
            if (entries.putIfAbsent(name, entry) != null) throw new IllegalArgumentException("Duplicate item key " + name);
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
                        id -> id >= Block.blocksList.length || Block.blocksList[id] != null || BLOCK.byId(id) != null
                                || legacyBlocks.reserved(id),
                        id -> id >= Item.itemsList.length || Item.itemsList[id] != null || ITEM.byId(id) != null
                                || legacyItems.reserved(id));
                for (var entry : entries.values()) {
                    if (entry.block) validate(BLOCK, entry.name);
                    validate(ITEM, entry.name);
                    entry.slot = entry.block ? allocator.reserveBlock() : allocator.reserveItem();
                }
                ConstructionContext.claim(allocator.reservations());
                try {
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
        final Function<ConstructionContext, T> factory;
        int slot;
        T value;
        Item item;

        Entry(Identifier name, boolean block, Function<ConstructionContext, T> factory) {
            this.name = name;
            this.block = block;
            this.factory = factory;
        }

        void construct() {
            if (Item.itemsList[slot] != null || (block && Block.blocksList[slot] != null)) {
                throw new IllegalStateException("Reserved slot changed for " + name);
            }
            var context = new ConstructionContext(name, slot, block);
            value = context.construct(() -> factory.apply(context));
            item = Item.itemsList[slot];
        }

        void verify() {
            verifyItem(slot, item, name);
            if (block && Block.blocksList[slot] != value) {
                throw new IllegalStateException("Block replaced before registration of " + name);
            }
        }

        void publish() {
            if (block) Registry.register(BLOCK, name, (Block) value);
            Registry.register(ITEM, name, item);
        }
    }
}
