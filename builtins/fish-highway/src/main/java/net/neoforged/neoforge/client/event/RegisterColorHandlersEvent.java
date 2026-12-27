package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import java.util.*;
import java.util.function.*;

public abstract class RegisterColorHandlersEvent extends Event implements IModBusEvent {

    public interface BlockTint { int color(IBlockAccess world, int x, int y, int z); }
    public static final class BlockTintSources extends RegisterColorHandlersEvent {
        private static final Map<Block,BlockTint> colors = new IdentityHashMap<>();
        public void register(BlockTint tint, Block... blocks) {
            for (var block : blocks) if (colors.putIfAbsent(block, tint) != null)
                throw new IllegalArgumentException("Duplicate block tint");
        }
        public static BlockTint of(Block block) { return colors.get(block); }
    }
    public static final class ItemColors extends RegisterColorHandlersEvent {
        private static final Map<Item,ToIntBiFunction<ItemStack,Integer>> colors = new IdentityHashMap<>();
        public void register(ToIntBiFunction<ItemStack,Integer> tint, Item... items) {
            for (var item : items) if (colors.putIfAbsent(item, tint) != null)
                throw new IllegalArgumentException("Duplicate item tint");
        }
        public static ToIntBiFunction<ItemStack,Integer> of(Item item) { return colors.get(item); }
    }
}
