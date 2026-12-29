package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.EntityLivingBase;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import static net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.*;

/** Collect R196's additive protection terms during their native evaluation, before armor wear. */
public final class DamageDefense {
    public static final ScopedValue<DamageDefense> CURRENT = ScopedValue.newInstance();
    public final EntityLivingBase target;
    public final DamageContainer container;
    public float innate, enchantedArmor, armor;

    public DamageDefense(EntityLivingBase target, DamageContainer container) {
        this.target = target;
        this.container = container;
    }

    public float apply(float total, float effective) {
        // Piercing removes equipment protection first. Preserve any excess protection for
        // R196's full-deflection roll, which compares it to the incoming damage.
        float remaining = effective;
        float natural = Math.min(remaining, Math.max(0, innate));
        remaining -= natural;
        float effects = Math.min(remaining, Math.max(0, total - innate - enchantedArmor));
        remaining -= effects;
        float magic = Math.min(remaining, Math.max(0, enchantedArmor - armor));
        float mundane = remaining - magic;
        container.setReduction(INNATE_RESISTANCE, natural);
        container.setReduction(ARMOR, mundane);
        container.setReduction(ENCHANTMENTS, magic);
        container.setReduction(MOB_EFFECTS, effects);
        float change = (container.getReduction(INNATE_RESISTANCE) - natural)
                + (container.getReduction(ARMOR) - mundane)
                + (container.getReduction(ENCHANTMENTS) - magic)
                + (container.getReduction(MOB_EFFECTS) - effects);
        return Math.max(0, effective + change);
    }
}
