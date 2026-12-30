package net.minecraft.world.level.storage.loot;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.util.context.ContextKeySet;

public final class LootParams {
    @FunctionalInterface
    public interface DynamicDrop {
        void add(Consumer<ItemStack> output);
    }

    private final World level;
    private final Map<ContextKey<?>, Object> params;
    private final Map<Identifier, DynamicDrop> dynamicDrops;
    private final float luck;

    private LootParams(World level, Map<ContextKey<?>, Object> params,
                       Map<Identifier, DynamicDrop> dynamicDrops, float luck) {
        this.level = level;
        this.params = Map.copyOf(params);
        this.dynamicDrops = Map.copyOf(dynamicDrops);
        this.luck = luck;
    }

    public World getLevel() { return level; }
    public float getLuck() { return luck; }
    public boolean hasParameter(ContextKey<?> param) { return params.containsKey(param); }

    @SuppressWarnings("unchecked")
    public <T> T getParameter(ContextKey<T> param) {
        Object val = params.get(param);
        if (val == null) throw new NoSuchElementException("Missing loot parameter: " + param.name());
        return (T) val;
    }

    @SuppressWarnings("unchecked")
    public <T> T getOptionalParameter(ContextKey<T> param) {
        return (T) params.get(param);
    }

    public void addDynamicDrops(Identifier id, Consumer<ItemStack> consumer) {
        var drop = dynamicDrops.get(id);
        if (drop != null) drop.add(consumer);
    }

    public static final class Builder {
        private final World level;
        private final Map<ContextKey<?>, Object> params = new LinkedHashMap<>();
        private final Map<Identifier, DynamicDrop> dynamicDrops = new LinkedHashMap<>();
        private float luck;

        public Builder(World level) { this.level = level; }

        public World getLevel() { return level; }

        public <T> Builder withParameter(ContextKey<T> param, T value) {
            params.put(Objects.requireNonNull(param), Objects.requireNonNull(value));
            return this;
        }

        public <T> Builder withOptionalParameter(ContextKey<T> param, T value) {
            if (value == null) params.remove(param);
            else params.put(param, value);
            return this;
        }

        public <T> T getParameter(ContextKey<T> param) {
            @SuppressWarnings("unchecked")
            T val = (T) params.get(param);
            if (val == null) throw new NoSuchElementException("Missing loot parameter: " + param.name());
            return val;
        }

        public <T> T getOptionalParameter(ContextKey<T> param) {
            @SuppressWarnings("unchecked")
            T val = (T) params.get(param);
            return val;
        }

        public Builder withDynamicDrop(Identifier id, DynamicDrop drop) {
            dynamicDrops.put(Objects.requireNonNull(id), Objects.requireNonNull(drop));
            return this;
        }

        public Builder withLuck(float luck) { this.luck = luck; return this; }

        public LootParams create(ContextKeySet paramSet) {
            if (paramSet != null) {
                for (var req : paramSet.required()) {
                    if (!params.containsKey(req)) {
                        throw new IllegalArgumentException("Missing required loot parameter " + req.name() + " for " + paramSet);
                    }
                }
            }
            return new LootParams(level, params, dynamicDrops, luck);
        }
    }
}
