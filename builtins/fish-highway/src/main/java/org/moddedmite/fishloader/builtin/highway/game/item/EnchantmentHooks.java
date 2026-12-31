package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.Damage;
import net.minecraft.DamageSource;
import net.minecraft.ItemStack;
import net.minecraft.World;
import java.util.List;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.*;
import static net.minecraft.world.item.enchantment.EnchantmentEffectComponents.*;

/** Server-side dispatch. Nested hits may trigger other effects, but cannot re-enter the same dispatch. */
public final class EnchantmentHooks {
    private record Dispatch(Entity owner, EquipmentSlot slot, Identifier id, DataComponentType<?> type, Dispatch parent) {}
    private static final ScopedValue<Dispatch> ACTIVE = ScopedValue.newInstance();
    private static final ScopedValue<Boolean> UPDATING = ScopedValue.newInstance();

    private static boolean recursive(Entity owner, EquipmentSlot slot, Identifier id, DataComponentType<?> type) {
        int depth = 0;
        for (var d = ACTIVE.isBound() ? ACTIVE.get() : null; d != null; d = d.parent) {
            if (++depth >= 16 || d.owner == owner && d.slot == slot && d.type == type && d.id.equals(id)) return true;
        }
        return false;
    }
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private EnchantmentHooks() {}

    /** Numeric R196 gameplay reads are distinct from the stored level and the public holder query.
     * A data-only definition never feeds a second bonus into the original host calculation. */
    public static int hostLevel(ItemStack stack, net.minecraft.Enchantment enchantment, int stored) {
        if (stored <= 0) return 0;
        var key = BuiltInRegistries.NATIVE_ENCHANTMENT.getKey(enchantment);
        if (key == null) return stored;
        var registry = EnchantmentHelper.registries().lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        if (registry == null || registry.size() == 0) return stored;
        var def = registry.getValue(key);
        if (def == null) return 0;
        var mapping = def.effects().get(HOST_LEVEL);
        if (mapping == null || !EnchantmentHelper.supports(def, stack, false)) return 0;
        int level = Math.min(stored, def.maxLevel());
        return Math.clamp((int)mapping.calculate(level), 0, def.maxLevel());
    }

    /** R196 chooses the highest rank per enchantment across equipped items. */
    public static float multiplier(EntityLivingBase owner, DataComponentType<LevelBasedValue> type) {
        var registry = EnchantmentHelper.registries().registryOrThrow(Registries.ENCHANTMENT);
        Map<Identifier, Integer> ranks = null;
        for (var slot : SLOTS) {
            var stack = owner.getCurrentItemOrArmor(slot.index());
            if (stack == null || stack.stackSize <= 0) continue;
            for (var entry : EnchantmentHelper.getDataEnchantments(stack, false).levels().entrySet()) {
                var def = registry.getValue(entry.getKey());
                if (def == null || !def.effects().has(type) || !def.matchesSlot(slot)
                        || !EnchantmentHelper.supports(def, stack, false)) continue;
                if (ranks == null) ranks = new LinkedHashMap<>();
                ranks.merge(entry.getKey(), Math.min(entry.getValue(), def.maxLevel()), Math::max);
            }
        }
        float result = 1;
        if (ranks != null) for (var entry : ranks.entrySet()) {
            var multiplier = registry.getValueOrThrow(entry.getKey()).effects().get(type);
            result *= multiplier.calculate(entry.getValue());
        }
        return Float.isFinite(result) ? Math.max(0, result) : 1;
    }

    public static void beforeHit(EntityLivingBase victim, Damage damage) {
        var source = damage.getSource().getResponsibleEntity();
        float amount = damage.getAmount();
        if (source instanceof EntityLivingBase attacker && source == damage.getSource().getImmediateEntity())
            amount = visit(attacker, victim, DAMAGE, amount, damage.getSource(), EnchantmentTarget.ATTACKER);
        float protection = visit(victim, source, DAMAGE_PROTECTION, 0, damage.getSource(), EnchantmentTarget.VICTIM);
        amount *= 1 - Math.clamp(protection, 0F, 20F) / 25F;
        if (amount != damage.getAmount() && Float.isFinite(amount)) damage.setAmount(Math.max(0, amount));
    }

    public static void afterHit(EntityLivingBase victim, Damage damage) {
        var source = damage.getSource().getResponsibleEntity();
        var direct = damage.getSource().getImmediateEntity();
        if (source instanceof EntityLivingBase attacker && source == direct)
            visit(attacker, victim, POST_ATTACK, 0, damage.getSource(), EnchantmentTarget.ATTACKER);
        if (direct instanceof EntityLivingBase damaging)
            visit(damaging, victim, POST_ATTACK, 0, damage.getSource(), EnchantmentTarget.DAMAGING_ENTITY);
        visit(victim, source, POST_ATTACK, 0, damage.getSource(), EnchantmentTarget.VICTIM);
    }

    public interface Equipped {
        void highway$clearLocationEffects();
    }

    public static boolean hasDefinitions() {
        var registry = EnchantmentHelper.registries().lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        return registry != null && registry.size() != 0;
    }

    private record Key(EquipmentSlot slot, Identifier id, int index) {}
    private record Active(EnchantmentContext context, EnchantmentLocationBasedEffect effect) {}

    /** Owned by one living entity. Identity changes on unequip, rank change or a new registry snapshot. */
    public static final class Locations {
        private Map<Key, Active> previous = Map.of();

        public void clear() {
            var active = previous;
            previous = Map.of();
            if (!active.isEmpty()) ScopedValue.where(UPDATING, true).run(() ->
                    active.values().forEach(old -> old.effect.onDeactivated(old.context)));
        }

        public void update(EntityLivingBase owner) {
            if (UPDATING.isBound()) return;
            ScopedValue.where(UPDATING, true).run(() -> visit(owner, owner, TICK, 0, null, null));
            var lookup = EnchantmentHelper.registries();
            var registry = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
            if ((registry == null || registry.size() == 0) && previous.isEmpty()) return;
            ScopedValue.where(UPDATING, true).run(() -> {
                Map<Key, Active> next = null;
                if (registry != null && !owner.isDead) for (var slot : SLOTS) {
                    var stack = owner.getCurrentItemOrArmor(slot.index());
                    if (stack == null || stack.stackSize <= 0) continue;
                    for (var entry : EnchantmentHelper.getDataEnchantments(stack, false).levels().entrySet()) {
                        var def = registry.getValue(entry.getKey());
                        if (def == null || !def.matchesSlot(slot)) continue;
                        var attributes = def.effects().get(ATTRIBUTES);
                        var locations = def.effects().get(LOCATION_CHANGED);
                        if ((attributes == null && locations == null) || !EnchantmentHelper.supports(def, stack, false)) continue;
                        int level = Math.min(entry.getValue(), def.maxLevel());
                        int index = 0;
                        if (attributes != null && !attributes.isEmpty()) {
                            if (next == null) next = new LinkedHashMap<>();
                            var context = new EnchantmentContext(lookup, entry.getKey(), level,
                                    owner.worldObj, stack, slot, owner, Optional.empty(), owner.getRNG(),
                                    Optional.empty(), Optional.empty(), owner);
                            for (var attribute : attributes)
                                next.put(new Key(slot, entry.getKey(), index++), new Active(context, attribute));
                        }
                        if (locations == null) continue;
                        for (var effect : locations) {
                            var key = new Key(slot, entry.getKey(), index++);
                            var old = previous.get(key);
                            boolean active = old != null && old.effect == effect.effect() && old.context.stack() == stack
                                    && old.context.registries() == lookup && old.context.world() == owner.worldObj
                                    && old.context.level() == level;
                            var context = new EnchantmentContext(lookup, entry.getKey(), level,
                                    owner.worldObj, stack, slot, owner, Optional.empty(), owner.getRNG(),
                                    Optional.empty(), Optional.of(active), owner);
                            if (!effect.matches(context)) continue;
                            if (next == null) next = new LinkedHashMap<>();
                            next.put(key, new Active(context, effect.effect()));
                        }
                    }
                }
                var current = next == null ? Map.<Key, Active>of() : next;
                previous.forEach((key, old) -> {
                    if (!same(old, current.get(key))) old.effect.onDeactivated(old.context);
                });
                current.forEach((key, active) -> active.effect.onChanged(active.context, same(previous.get(key), active)));
                previous = current;
            });
        }

        private static boolean same(Active old, Active next) {
            return old != null && next != null && old.effect == next.effect && old.context.stack() == next.context.stack()
                    && old.context.world() == next.context.world() && old.context.level() == next.context.level()
                    && old.context.registries() == next.context.registries();
        }
    }

    private static int count(float result, int original) {
        return Float.isFinite(result) ? Math.max(0, (int)result) : original;
    }

    public static int itemCount(World world, ItemStack source, ItemStack tool,
            DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> type, int original) {
        if (world == null || world.isRemote || source == null || tool == null) return original;
        float result = item(world, source, tool, null, null, type, original,
                (def, context, input) -> process(def.effects(), type, context, input));
        return count(result, original);
    }

    public static float projectileValue(EntityLivingBase shooter, ItemStack bow,
            DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> type, float initial) {
        float value = item(shooter.worldObj, bow, bow, shooter, shooter, type, initial,
                (def, context, input) -> process(def.effects(), type, context, input));
        return Float.isFinite(value) ? Math.max(0, value) : initial;
    }

    public static void projectileSpawned(EntityLivingBase shooter, ItemStack bow, Entity arrow) {
        if (bow == null) return;
        item(shooter.worldObj, bow, bow, shooter, arrow, PROJECTILE_SPAWNED, 0, (def, context, input) -> {
            forEach(def.effects(), PROJECTILE_SPAWNED, context, effect -> effect.apply(context, arrow));
            return input;
        });
    }

    public static boolean hasEffect(ItemStack stack, DataComponentType<?> type) {
        if (stack == null) return false;
        var levels = EnchantmentHelper.getDataEnchantments(stack, false).levels();
        if (levels.isEmpty()) return false;
        var registry = EnchantmentHelper.registries().lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        if (registry == null) return false;
        for (var id : levels.keySet()) {
            var def = registry.getValue(id);
            if (def != null && def.effects().has(type) && EnchantmentHelper.supports(def, stack, false)) return true;
        }
        return false;
    }

    private interface ItemEffect {
        float apply(EnchantmentDefinition definition, EnchantmentContext context, float input);
    }

    private static float item(World world, ItemStack stack, ItemStack tool, EntityLivingBase owner, Entity subject,
                              DataComponentType<?> type, float value, ItemEffect effect) {
        var levels = EnchantmentHelper.getDataEnchantments(stack, false).levels();
        if (levels.isEmpty() || world.isRemote) return value;
        var lookup = EnchantmentHelper.registries();
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        if (registry == null) return value;
        for (var entry : levels.entrySet()) {
            var id = entry.getKey();
            var def = registry.getValue(id);
            if (def == null || !def.effects().has(type) || !EnchantmentHelper.supports(def, stack, false)) continue;
            int level = Math.min(entry.getValue(), def.maxLevel());
            var slot = owner == null ? null : EquipmentSlot.MAINHAND;
            if (recursive(owner, slot, id, type)) continue;
            var context = owner == null ? EnchantmentContext.item(lookup, id, level, world, tool)
                    : new EnchantmentContext(lookup, id, level, world, stack, slot, owner, Optional.of(subject),
                            owner.getRNG(), Optional.empty(), Optional.empty(), subject);
            var dispatch = new Dispatch(owner, slot, id, type, ACTIVE.isBound() ? ACTIVE.get() : null);
            float input = value;
            value = ScopedValue.where(ACTIVE, dispatch).call(() -> effect.apply(def, context, input));
        }
        return value;
    }

    public static int mobExperience(EntityLivingBase killer, EntityLivingBase victim, int xp) {
        if (killer == null || victim.worldObj.isRemote) return xp;
        return count(visit(killer, victim, MOB_EXPERIENCE, xp, null, EnchantmentTarget.ATTACKER), xp);
    }

    public static final ScopedValue<DamageSource> KILLING_BLOW = ScopedValue.newInstance();

    public static float equipmentChance(EntityLivingBase victim, float chance) {
        if (!KILLING_BLOW.isBound() || victim.worldObj.isRemote) return chance;
        var source = KILLING_BLOW.get();
        var attacker = source.getResponsibleEntity();
        float result = visit(victim, attacker, EQUIPMENT_DROPS, chance, source, EnchantmentTarget.VICTIM);
        if (attacker instanceof EntityLivingBase living)
            result = visit(living, victim, EQUIPMENT_DROPS, result, source, EnchantmentTarget.ATTACKER);
        return Float.isFinite(result) ? result : chance;
    }

    private static float visit(EntityLivingBase owner, Entity target, DataComponentType<?> component, float value,
                               DamageSource source, EnchantmentTarget side) {
        var lookup = EnchantmentHelper.registries();
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        if (registry == null || registry.size() == 0) return value;
        for (var slot : SLOTS) {
            var stack = owner.getCurrentItemOrArmor(slot.index());
            if (stack == null || stack.stackSize <= 0) continue;
            var levels = EnchantmentHelper.getDataEnchantments(stack, false).levels();
            for (var entry : levels.entrySet()) {
                var def = registry.getValue(entry.getKey());
                if (def == null || !def.effects().has(component) || !def.matchesSlot(slot)
                        || !EnchantmentHelper.supports(def, stack, false)) continue;
                var context = new EnchantmentContext(lookup, entry.getKey(), Math.min(entry.getValue(), def.maxLevel()),
                        owner.worldObj, stack, slot, owner, Optional.ofNullable(target), owner.getRNG(),
                        Optional.ofNullable(source), Optional.empty(),
                        side != null && side != EnchantmentTarget.VICTIM ? target : owner);
                float input = value;
                if (recursive(owner, slot, entry.getKey(), component)) continue;
                var dispatch = new Dispatch(owner, slot, entry.getKey(), component, ACTIVE.isBound() ? ACTIVE.get() : null);
                value = ScopedValue.where(ACTIVE, dispatch).call(() -> {
                    if (component == DAMAGE || component == DAMAGE_PROTECTION)
                        return process(def.effects(), component == DAMAGE ? DAMAGE : DAMAGE_PROTECTION, context, input);
                    if (component == MOB_EXPERIENCE) return process(def.effects(), MOB_EXPERIENCE, context, input);
                    if (component == EQUIPMENT_DROPS) {
                        float chance = input;
                        for (var effect : def.effects().get(EQUIPMENT_DROPS))
                            if (effect.enchanted() == side && effect.matches(context))
                                chance = effect.effect().process(context, chance);
                        return chance;
                    }
                    if (component == TICK) {
                        forEach(def.effects(), TICK, context, effect -> effect.apply(context, owner));
                    } else for (var post : def.effects().get(POST_ATTACK)) {
                        if (post.enchanted() != side || !post.matches(context)) continue;
                        var affected = switch (post.affected()) {
                            case VICTIM -> context.subject();
                            case ATTACKER -> source.getResponsibleEntity();
                            case DAMAGING_ENTITY -> source.getImmediateEntity();
                        };
                        if (affected != null) post.effect().apply(context, affected);
                    }
                    return input;
                });
            }
        }
        return value;
    }
}
