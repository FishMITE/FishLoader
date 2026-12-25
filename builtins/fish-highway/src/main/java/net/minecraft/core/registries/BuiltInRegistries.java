package net.minecraft.core.registries;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;

/** MITE constructors have already assigned a slot before Registry.register receives the object. */
public final class BuiltInRegistries {
    private abstract static class GameRegistry<T> extends MappedRegistry<T> {
        GameRegistry(ResourceKey<? extends Registry<T>> key) {
            super(key);
        }

        @Override
        public void validateWrite(ResourceKey<T> name) {
            RegistryBootstrap.checkWritable();
            super.validateWrite(name);
        }

        @Override
        public Registry<T> freeze() {
            if (!RegistryBootstrap.freezing() && !isFrozen()) {
                throw new IllegalStateException("Only the loader may freeze both built-in registries together");
            }
            return super.freeze();
        }
    }

    public static final Registry<Block> BLOCK = new GameRegistry<>(Registries.BLOCK) {
        @Override
        public void validateWrite(ResourceKey<Block> name) {
            super.validateWrite(name);
            if (BlockSerialization.AIR.equals(name.identifier().toString())) {
                throw new IllegalArgumentException("minecraft:air is reserved for the empty block slot");
            }
        }

        @Override
        protected int idForRegistration(Block block) {
            int id = block.blockID;
            // Air is a null slot and the current section format stores only 12 bits.
            if (id <= 0 || id >= RuntimeSlots.BLOCK_COUNT || id >= Block.blocksList.length || Block.blocksList[id] != block) {
                throw new IllegalArgumentException("Not the registered MITE block in slot " + id);
            }
            return id;
        }
    };

    public static final Registry<Item> ITEM = new GameRegistry<>(Registries.ITEM) {
        @Override
        protected int idForRegistration(Item item) {
            int id = item.itemID;
            if (id < 0 || id >= RuntimeSlots.ITEM_COUNT || id >= Item.itemsList.length || Item.itemsList[id] != item) {
                throw new IllegalArgumentException("Not the registered MITE item in slot " + id);
            }
            return id;
        }
    };

    static {
        RegistryBootstrap.initialize(BLOCK, ITEM);
    }

    /** Class initialization performs the binding on first use, including direct field access. */
    public static void bootStrap() {}

    public static void freeze() {
        RegistryBootstrap.finish();
    }

    public static boolean isFrozen() {
        return RegistryBootstrap.frozen();
    }

    private BuiltInRegistries() {}
}
