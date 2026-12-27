package net.neoforged.neoforge.common.extensions;

import net.minecraft.Entity;
import net.neoforged.neoforge.capabilities.EntityCapability;

public interface IEntityExtension {
    default <T, C> T getCapability(EntityCapability<T, C> capability, C context) {
        return capability.getCapability((Entity) this, context);
    }

    default <T> T getCapability(EntityCapability<T, Void> capability) {
        return capability.getCapability((Entity) this, null);
    }

    default boolean shouldRiderSit() { return true; }
    default boolean canRiderInteract() { return true; }
}
