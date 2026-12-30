package net.minecraft.world.attribute;

import java.util.*;
import net.minecraft.Vec3;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.timeline.Timeline;

public final class EnvironmentAttributeSystem implements EnvironmentAttributeReader {
    private final Map<EnvironmentAttribute<?>, List<EnvironmentAttributeLayer<?>>> layers = new HashMap<>();
    private int tick;

    private EnvironmentAttributeSystem(Builder builder) {
        builder.layers.forEach((key, list) -> layers.put(key, List.copyOf(list)));
    }

    public static Builder builder() { return new Builder(); }
    public void invalidateTickCache() { tick++; }

    @Override public <T> T getDimensionValue(EnvironmentAttribute<T> attribute) {
        return getValue(attribute, null, null);
    }

    @Override @SuppressWarnings("unchecked")
    public <T> T getValue(EnvironmentAttribute<T> attribute, Vec3 pos, SpatialAttributeInterpolator weights) {
        T value = attribute.defaultValue();
        for (var raw : layers.getOrDefault(attribute, List.of())) {
            var layer = (EnvironmentAttributeLayer<T>)raw;
            if (layer instanceof EnvironmentAttributeLayer.Constant<T> constant)
                value = constant.applyConstant(value);
            else if (layer instanceof EnvironmentAttributeLayer.TimeBased<T> timed)
                value = timed.applyTimeBased(value, tick);
            else if (pos != null && layer instanceof EnvironmentAttributeLayer.Positional<T> spatial)
                value = spatial.applyPositional(value, pos, weights);
        }
        return value;
    }

    public static final class Builder {
        private final Map<EnvironmentAttribute<?>, List<EnvironmentAttributeLayer<?>>> layers = new HashMap<>();

        private <T> Builder add(EnvironmentAttribute<T> attribute, EnvironmentAttributeLayer<T> layer) {
            layers.computeIfAbsent(attribute, ignored -> new ArrayList<>()).add(layer);
            return this;
        }

        public <T> Builder addConstantLayer(EnvironmentAttribute<T> attribute, EnvironmentAttributeLayer.Constant<T> layer) {
            return add(attribute, layer);
        }

        private <T> void addConstantLayer(EnvironmentAttributeMap map, EnvironmentAttribute<T> key) {
            addConstantLayer(key, map.get(key)::applyModifier);
        }

        public Builder addConstantLayer(EnvironmentAttributeMap map) {
            for (var key : map.keySet()) addConstantLayer(map, key);
            return this;
        }

        public <T> Builder addTimeBasedLayer(EnvironmentAttribute<T> attribute, EnvironmentAttributeLayer.TimeBased<T> layer) {
            return add(attribute, layer);
        }

        public <T> Builder addPositionalLayer(EnvironmentAttribute<T> attribute, EnvironmentAttributeLayer.Positional<T> layer) {
            if (!attribute.isPositional()) throw new IllegalArgumentException("Attribute is dimension-wide");
            return add(attribute, layer);
        }

        private <T> void track(EnvironmentAttribute<T> key, Timeline timeline, ClockManager manager) {
            addTimeBasedLayer(key, timeline.createTrackSampler(key, manager));
        }

        public Builder addTimelineLayer(Holder<Timeline> timeline, ClockManager manager) {
            for (var key : timeline.value().attributes()) track(key, timeline.value(), manager);
            return this;
        }

        public EnvironmentAttributeSystem build() { return new EnvironmentAttributeSystem(this); }
    }
}
