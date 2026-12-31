package net.minecraft.world.attribute;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.World;
import net.minecraft.world.phys.Vec3;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;

public class EnvironmentAttributeProbe {
    private final Map<EnvironmentAttribute<?>, EnvironmentAttributeProbe.ValueProbe<?>> valueProbes = new IdentityHashMap<>();
    private final Function<EnvironmentAttribute<?>, EnvironmentAttributeProbe.ValueProbe<?>> valueProbeFactory = x$0 -> new EnvironmentAttributeProbe.ValueProbe<>(
        x$0
    );
    private EnvironmentAttributeSystem level;
    private Vec3 position;
    private final SpatialAttributeInterpolator biomeInterpolator = new SpatialAttributeInterpolator();

    public void reset() {
        this.level = null;
        this.position = null;
        this.biomeInterpolator.clear();
        this.valueProbes.clear();
    }

    public void tick(World world, Vec3 position) {
        var state = ((TimelineReload.Access)world).highway$timelines();
        var level = state.get();
        if (this.level != level) reset();
        this.level = level;
        this.position = position;
        this.valueProbes.values().removeIf(EnvironmentAttributeProbe.ValueProbe::tick);
        this.biomeInterpolator.sampleBiomes(state::attributesAt, position);
    }

    public boolean hasBiomeValue(EnvironmentAttribute<?> key) {
        return biomeInterpolator.contains(key);
    }

    public <Value> Value getValue(EnvironmentAttribute<Value> attribute, float partialTicks) {
        EnvironmentAttributeProbe.ValueProbe<Value> valueProbe = (EnvironmentAttributeProbe.ValueProbe<Value>)this.valueProbes
            .computeIfAbsent(attribute, this.valueProbeFactory);
        return valueProbe.get(attribute, partialTicks);
    }

    private class ValueProbe<Value> {
        private Value lastValue;
        private Value newValue;

        public ValueProbe(EnvironmentAttribute<Value> attribute) {
            Value value = this.getValueFromLevel(attribute);
            this.lastValue = value;
            this.newValue = value;
        }

        private Value getValueFromLevel(EnvironmentAttribute<Value> attribute) {
            return EnvironmentAttributeProbe.this.level != null && EnvironmentAttributeProbe.this.position != null
                ? EnvironmentAttributeProbe.this.level
                    .getValue(attribute, net.minecraft.Vec3.createVectorHelper(position.x, position.y, position.z), EnvironmentAttributeProbe.this.biomeInterpolator)
                : attribute.defaultValue();
        }

        public boolean tick() {
            if (this.newValue == null) {
                return true;
            }

            this.lastValue = this.newValue;
            this.newValue = null;
            return false;
        }

        public Value get(EnvironmentAttribute<Value> attribute, float partialTicks) {
            if (this.newValue == null) {
                this.newValue = this.getValueFromLevel(attribute);
            }

            return attribute.type().partialTickLerp().apply(partialTicks, this.lastValue, this.newValue);
        }
    }
}
