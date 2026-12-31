package net.minecraft.world.item.enchantment;

import net.minecraft.Entity;
import net.minecraft.DamageSource;
import net.minecraft.Vec3;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import static net.minecraft.world.level.storage.loot.parameters.LootContextParams.*;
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
                                 Optional<Entity> target, RandomGenerator random, Optional<DamageSource> damage,
                                 Optional<Boolean> active, Entity subject) {
    /** Item-only triggers have no entity, origin or equipment slot. For ammo_use the tool is the arrow. */
    public static EnchantmentContext item(HolderLookup.Provider registries, Identifier id, int level, World world, ItemStack tool) {
        return new EnchantmentContext(registries, id, level, world, tool, null, null, Optional.empty(),
                world.rand, Optional.empty(), Optional.empty(), null);
    }

    public LootContext lootContext() {
        if (subject == null) {
            var item = new LootParams.Builder(world).withParameter(TOOL, stack)
                    .withParameter(ENCHANTMENT_LEVEL, level).create(LootContextParamSets.ENCHANTED_ITEM);
            return new LootContext.Builder(item).withRegistries(registries).create(Optional.empty());
        }
        var params = new LootParams.Builder(world)
                .withParameter(THIS_ENTITY, subject)
                .withParameter(ORIGIN, Vec3.createVectorHelper(subject.posX, subject.posY, subject.posZ))
                .withParameter(ENCHANTMENT_LEVEL, level);
        var set = LootContextParamSets.ENCHANTED_ENTITY;
        if (damage.isPresent()) {
            var source = damage.get();
            params.withParameter(DAMAGE_SOURCE, source)
                    .withOptionalParameter(ATTACKING_ENTITY, source.getResponsibleEntity())
                    .withOptionalParameter(DIRECT_ATTACKING_ENTITY, source.getImmediateEntity());
            set = LootContextParamSets.ENCHANTED_DAMAGE;
        } else if (active.isPresent()) {
            params.withParameter(ENCHANTMENT_ACTIVE, active.get());
            set = LootContextParamSets.ENCHANTED_LOCATION;
        }
        return new LootContext.Builder(params.create(set)).withRegistries(registries).create(Optional.empty());
    }

    public EnchantmentContext {
        if (level < 1 || level > 255) throw new IllegalArgumentException("Invalid enchantment level " + level);
        Objects.requireNonNull(registries);
        Objects.requireNonNull(enchantment);
        Objects.requireNonNull(world);
        Objects.requireNonNull(stack);

        Objects.requireNonNull(target);
        Objects.requireNonNull(random);
        Objects.requireNonNull(damage);
        Objects.requireNonNull(active);
        if (subject == null) {
            if (slot != null || owner != null || target.isPresent() || damage.isPresent() || active.isPresent())
                throw new IllegalArgumentException("Unexpected entity parameters for enchanted item");
        } else {
            Objects.requireNonNull(slot);
            Objects.requireNonNull(owner);
        }
    }
}
