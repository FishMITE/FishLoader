package net.neoforged.neoforge.common.extensions;

import net.minecraft.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;

public interface IMaterialExtension {
    default boolean is(TagKey<Material> tag) {
        var self = (Material) (Object) this;
        return BuiltInRegistries.MATERIAL.getKey(self) != null
                && BuiltInRegistries.MATERIAL.wrapAsHolder(self).is(tag);
    }

    default Material setDamageVsEntity(float damage) {
        throw new AssertionError();
    }

    default Material setHarvestEfficiency(float efficiency) {
        throw new AssertionError();
    }

    default Material setArmorProtection(int protection) {
        throw new AssertionError();
    }

    default int getToolHarvestLevel() { throw new AssertionError(); }

    default float getCustomHarvestEfficiency() {
        return Float.NaN;
    }

    default int getCustomArmorProtection() {
        return -1;
    }
}
