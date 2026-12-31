package net.minecraft.world.attribute;

import java.util.ArrayList;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;

public class SpatialAttributeInterpolator {
    @FunctionalInterface
    public interface BiomeResolver {
        EnvironmentAttributeMap getAttributes(int x, int y, int z);
    }

    // Preserve identity and first encounter order even for equal maps.
    private final ArrayList<EnvironmentAttributeMap> sources = new ArrayList<>();
    private double[] weights = new double[8];

    public void clear() {
        sources.clear();
    }

    public SpatialAttributeInterpolator sampleBiomes(BiomeResolver biomeResolver, Vec3 position) {
        clear();
        GaussianSampler.sample(position.scale(0.25), (x, y, z, weight) -> {
            if (weight > 0) accumulate(weight, biomeResolver.getAttributes(x * 4 + 2, y * 4 + 2, z * 4 + 2));
        });
        return this;
    }

    public SpatialAttributeInterpolator accumulate(double weight, EnvironmentAttributeMap attributes) {
        int i = 0;
        while (i < sources.size() && sources.get(i) != attributes) i++;
        if (i == sources.size()) {
            sources.add(attributes);
            if (i == weights.length) weights = java.util.Arrays.copyOf(weights, i * 2);
            weights[i] = 0;
        }
        weights[i] += weight;
        return this;
    }

    boolean contains(EnvironmentAttribute<?> key) {
        for (var source : sources) if (source.contains(key)) return true;
        return false;
    }

    public <Value> Value applyAttributeLayer(EnvironmentAttribute<Value> attribute, Value baseValue) {
        if (this.sources.isEmpty()) {
            return baseValue;
        }

        if (this.sources.size() == 1) {
            EnvironmentAttributeMap sourceAttributes = this.sources.get(0);
            return sourceAttributes.applyModifier(attribute, baseValue);
        }

        LerpFunction<Value> lerp = attribute.type().spatialLerp();
        Value resultValue = null;
        double accumulatedWeight = 0.0;

        for (int i = 0; i < sources.size(); i++) {
            EnvironmentAttributeMap sourceAttributes = sources.get(i);
            double sourceWeight = weights[i];
            Value sourceValue = sourceAttributes.applyModifier(attribute, baseValue);
            accumulatedWeight += sourceWeight;
            if (resultValue == null) {
                resultValue = sourceValue;
            } else {
                float relativeFraction = (float)(sourceWeight / accumulatedWeight);
                resultValue = lerp.apply(relativeFraction, resultValue, sourceValue);
            }
        }

        return Objects.requireNonNull(resultValue);
    }
}
