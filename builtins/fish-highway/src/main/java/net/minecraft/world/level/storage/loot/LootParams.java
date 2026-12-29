package net.minecraft.world.level.storage.loot;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;

public final class LootParams {
    @FunctionalInterface
    public interface DynamicDrop {
        void add(Consumer<ItemStack> output);
    }

    private final World level;
    private final Map<LootContextParam<?>, Object> params;
    private final Map<Identifier, DynamicDrop> dynamicDrops;
    private final float luck;

    private LootParams(World level, Map<LootContextParam<?>, Object> params,
                       Map<Identifier, DynamicDrop> dynamicDrops, float luck) {
        this.level = level;
        this.params = Map.copyOf(params);
        this.dynamicDrops = Map.copyOf(dynamicDrops);
        this.luck = luck;
    }

    public World getLevel() { return level; }
    public float getLuck() { return luck; }
    public boolean hasParameter(LootContextParam<?> param) { return params.containsKey(param); }

    @SuppressWarnings("unchecked")
    public <T> T getParameter(LootContextParam<T> param) {
        Object val = params.get(param);
        if (val == null) throw new NoSuchElementException("Missing loot parameter: " + param.name());
        return (T) val;
    }

    @SuppressWarnings("unchecked")
    public <T> T getOptionalParameter(LootContextParam<T> param) {
        return (T) params.get(param);
    }

    public void addDynamicDrops(Identifier id, Consumer<ItemStack> consumer) {
        var drop = dynamicDrops.get(id);
        if (drop != null) drop.add(consumer);
    }

    public static final class Builder {
        private final World level;
        private final Map<LootContextParam<?>, Object> params = new LinkedHashMap<>();
        private final Map<Identifier, DynamicDrop> dynamicDrops = new LinkedHashMap<>();
        private float luck;

        public Builder(World level) { this.level = level; }

        public World getLevel() { return level; }

        public <T> Builder withParameter(LootContextParam<T> param, T value) {
            params.put(Objects.requireNonNull(param), Objects.requireNonNull(value));
            return this;
        }

        public <T> Builder withOptionalParameter(LootContextParam<T> param, T value) {
            if (value == null) params.remove(param);
            else params.put(param, value);
            return this;
        }

        public <T> T getParameter(LootContextParam<T> param) {
            @SuppressWarnings("unchecked")
            T val = (T) params.get(param);
            if (val == null) throw new NoSuchElementException("Missing loot parameter: " + param.name());
            return val;
        }

        public <T> T getOptionalParameter(LootContextParam<T> param) {
            @SuppressWarnings("unchecked")
            T val = (T) params.get(param);
            return val;
        }

        public Builder withDynamicDrop(Identifier id, DynamicDrop drop) {
            dynamicDrops.put(Objects.requireNonNull(id), Objects.requireNonNull(drop));
            return this;
        }

        public Builder withLuck(float luck) { this.luck = luck; return this; }

        public LootParams create(LootContextParamSet paramSet) {
            if (paramSet != null) {
                for (var req : paramSet.getRequired()) {
                    if (!params.containsKey(req)) {
                        throw new IllegalArgumentException("Missing required loot parameter " + req.name() + " for " + paramSet);
                    }
                }
            }
            return new LootParams(level, params, dynamicDrops, luck);
        }
    }
}
