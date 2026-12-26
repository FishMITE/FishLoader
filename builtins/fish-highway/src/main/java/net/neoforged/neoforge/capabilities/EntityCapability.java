package net.neoforged.neoforge.capabilities;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.Entity;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.resources.Identifier;

public final class EntityCapability<T, C> extends BaseCapability<T, C> {
    private static final CapabilityRegistry<EntityCapability<?, ?>> REGISTRY =
            new CapabilityRegistry<>(EntityCapability::new);
    final Map<EntityType<?>, List<ICapabilityProvider<Entity, C, T>>> providers = new IdentityHashMap<>();

    private EntityCapability(Identifier name, Class<T> type, Class<C> context) {
        super(name, type, context);
    }

    @SuppressWarnings("unchecked")
    public static <T, C> EntityCapability<T, C> create(Identifier name, Class<T> type, Class<C> context) {
        return (EntityCapability<T, C>) REGISTRY.create(name, type, context);
    }

    public static <T> EntityCapability<T, Void> createVoid(Identifier name, Class<T> type) {
        return create(name, type, Void.class);
    }

    public static <T> EntityCapability<T, Direction> createSided(Identifier name, Class<T> type) {
        return create(name, type, Direction.class);
    }

    public static List<EntityCapability<?, ?>> getAll() { return REGISTRY.getAll(); }

    public T getCapability(Entity entity, C context) {
        var type = Highway.getEntityType(entity.getClass()).orElse(null);
        if (type == null) return null;
        for (var provider : providers.getOrDefault(type, List.of())) {
            try {
                T result = provider.getCapability(entity, context);
                if (result != null) return result;
            } catch (RuntimeException ex) {
                throw providerFailure(provider, type.key(), ex);
            }
        }
        return null;
    }
}
