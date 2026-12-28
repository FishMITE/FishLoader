package net.minecraft.world.item.enchantment;

import net.minecraft.Entity;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** A single effect invocation. The caller owns the world, stack and random source. */
public record EnchantmentContext(HolderLookup.Provider registries, Identifier enchantment, int level,
                                 World world, ItemStack stack, EquipmentSlot slot, Entity owner,
                                 Optional<Entity> target, RandomGenerator random) {
    public EnchantmentContext {
        if (level < 1) throw new IllegalArgumentException("Non-positive level");
        Objects.requireNonNull(registries);
        Objects.requireNonNull(enchantment);
        Objects.requireNonNull(world);
        Objects.requireNonNull(stack);
        Objects.requireNonNull(slot);
        Objects.requireNonNull(owner);
        Objects.requireNonNull(target);
        Objects.requireNonNull(random);
    }
}
