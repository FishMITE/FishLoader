package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.minecraft.world.level.ColorResolver;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import java.util.*;
import java.util.function.*;

public abstract class RegisterColorHandlersEvent extends Event implements IModBusEvent {

    public interface BlockTint { int color(IBlockAccess world, int x, int y, int z); }
    public static final class ColorResolvers extends RegisterColorHandlersEvent {
        private static final Set<ColorResolver> resolvers = Collections.newSetFromMap(new IdentityHashMap<>());

        public void register(ColorResolver resolver) {
            if (!resolvers.add(Objects.requireNonNull(resolver))) throw new IllegalArgumentException("Duplicate color resolver");
        }

        public static int getBlockTint(IBlockAccess view, int x, int z, ColorResolver resolver) {
            if (!resolvers.contains(resolver)) throw new IllegalArgumentException("Unregistered color resolver");
            return resolver.getColor(view.getBiomeGenForCoords(x, z), x, z);
        }
    }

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
