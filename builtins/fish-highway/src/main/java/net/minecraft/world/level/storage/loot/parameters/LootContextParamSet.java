package net.minecraft.world.level.storage.loot.parameters;

import java.util.*;

public final class LootContextParamSet {
    private final Set<LootContextParam<?>> required;
    private final Set<LootContextParam<?>> all;

    private LootContextParamSet(Set<LootContextParam<?>> required, Set<LootContextParam<?>> optional) {
        this.required = Set.copyOf(required);
        var combined = new LinkedHashSet<LootContextParam<?>>(required);
        combined.addAll(optional);
        this.all = Collections.unmodifiableSet(combined);
    }

    public boolean isAllowed(LootContextParam<?> param) { return all.contains(param); }
    public Set<LootContextParam<?>> getRequired() { return required; }
    public Set<LootContextParam<?>> getAllowed() { return all; }

    @Override
    public String toString() {
        var sb = new StringBuilder("[");
        boolean first = true;
        for (var param : all) {
            if (!first) sb.append(", ");
            first = false;
            if (!required.contains(param)) sb.append('!');
            sb.append(param.name());
        }
        return sb.append(']').toString();
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final Set<LootContextParam<?>> required = new LinkedHashSet<>();
        private final Set<LootContextParam<?>> optional = new LinkedHashSet<>();

        public Builder required(LootContextParam<?> param) {
            if (optional.contains(param)) throw new IllegalArgumentException("Parameter " + param.name() + " is already optional");
            required.add(param);
            return this;
        }

        public Builder optional(LootContextParam<?> param) {
            if (required.contains(param)) throw new IllegalArgumentException("Parameter " + param.name() + " is already required");
            optional.add(param);
            return this;
        }

        public LootContextParamSet build() { return new LootContextParamSet(required, optional); }
    }
}
