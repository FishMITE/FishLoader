package net.minecraft.world.attribute;

import net.minecraft.core.BlockPos;
import net.minecraft.Vec3;

public interface EnvironmentAttributeReader {
    EnvironmentAttributeReader EMPTY = new EnvironmentAttributeReader() {
        @Override
        public <Value> Value getDimensionValue(EnvironmentAttribute<Value> attribute) {
            return attribute.defaultValue();
        }

        @Override
        public <Value> Value getValue(EnvironmentAttribute<Value> attribute, Vec3 pos, SpatialAttributeInterpolator biomeInterpolator) {
            return attribute.defaultValue();
        }
    };

    <Value> Value getDimensionValue(EnvironmentAttribute<Value> attribute);

    default <Value> Value getValue(EnvironmentAttribute<Value> attribute, BlockPos pos) {
        return this.getValue(attribute, Vec3.createVectorHelper(pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5));
    }

    default <Value> Value getValue(EnvironmentAttribute<Value> attribute, Vec3 pos) {
        return this.getValue(attribute, pos, null);
    }

    <Value> Value getValue(EnvironmentAttribute<Value> attribute, Vec3 pos, SpatialAttributeInterpolator biomeInterpolator);

}
