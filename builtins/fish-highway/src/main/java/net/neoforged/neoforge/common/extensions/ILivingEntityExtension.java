package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.Brain;
import java.util.*;

public interface ILivingEntityExtension {
    /** Query without constructing a brain. */
    default java.util.Optional<Brain<?>> getBrainIfPresent() { return java.util.Optional.empty(); }

    /** Only mobs implementing Brain.Owner participate in the brain lifecycle. */
    default Brain<?> getBrain() {
        throw new IllegalStateException("Entity has no Brain.Owner");
    }

    default AttributeInstance getAttribute(Holder<Attribute> key) {
        return ((EntityLivingBase)this).getEntityAttribute(key.value());
    }
    private AttributeInstance requireAttribute(Holder<Attribute> key) {
        return Objects.requireNonNull(getAttribute(key), () -> "Missing " + key + " on " + getClass());
    }
    default double getAttributeValue(Holder<Attribute> key) { return requireAttribute(key).getAttributeValue(); }
    default double getAttributeBaseValue(Holder<Attribute> key) { return requireAttribute(key).getBaseValue(); }
    default ItemStack getItemBySlot(EquipmentSlot slot) { return ((EntityLivingBase)this).getCurrentItemOrArmor(slot.index()); }
}
