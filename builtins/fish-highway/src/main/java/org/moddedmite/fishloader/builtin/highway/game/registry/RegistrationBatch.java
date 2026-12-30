package org.moddedmite.fishloader.builtin.highway.game.registry;

import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.util.BitSet;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Supplier;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Allocates and publishes a complete batch under the registry write guard. */
public final class RegistrationBatch {
    private record Key(Identifier name, boolean block) {}
    private final TreeMap<Key, Entry<?>> entries = new TreeMap<>(
            java.util.Comparator.comparing(Key::name).thenComparing(Key::block));
    private boolean started;
    private boolean complete;

    public RegistrationBatch() {}

    public <T extends Item> Supplier<T> item(Identifier name, Supplier<T> factory) {
        Objects.requireNonNull(factory);
        return add(name, false, true, context -> {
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
        return addBlock(name, factory, Objects.requireNonNull(form));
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
                    id -> (id < Block.blocksList.length && Block.blocksList[id] != null) || BLOCK.get(id).isPresent()
                            || legacyBlocks.reserved(id),
                    id -> (id < Item.itemsList.length && Item.itemsList[id] != null) || ITEM.get(id).isPresent()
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

    private static <T> void validate(Registry<T> registry, Identifier name) {
        ((MappedRegistry<T>) registry).validateWrite(ResourceKey.create(registry.key(), name));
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
