package net.neoforged.neoforge.capabilities;

import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.Item;
import net.minecraft.resources.Identifier;

public final class ItemCapability<T, C> extends BaseCapability<T, C> {
    private static final CapabilityRegistry<ItemCapability<?, ?>> REGISTRY =
            new CapabilityRegistry<>(ItemCapability::new);
    final Map<Item, List<ICapabilityProvider<ItemStack, C, T>>> providers = new IdentityHashMap<>();

    private ItemCapability(Identifier name, Class<T> type, Class<C> context) {
        super(name, type, context);
    }

    @SuppressWarnings("unchecked")
    public static <T, C> ItemCapability<T, C> create(Identifier name, Class<T> type, Class<C> context) {
        return (ItemCapability<T, C>) REGISTRY.create(name, type, context);
    }

    public static <T> ItemCapability<T, Void> createVoid(Identifier name, Class<T> type) {
        return create(name, type, Void.class);
    }

    public static List<ItemCapability<?, ?>> getAll() { return REGISTRY.getAll(); }

    public T getCapability(ItemStack stack, C context) {
        if (stack == null || stack.stackSize <= 0) return null;
        for (var provider : providers.getOrDefault(stack.getItem(), List.of())) {
            try {
                T result = provider.getCapability(stack, context);
                if (result != null) return result;
            } catch (RuntimeException ex) {
                throw providerFailure(provider, stack.getItem().getClass().getName(), ex);
            }
        }
        return null;
    }
}
