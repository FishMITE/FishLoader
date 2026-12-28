package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.Damage;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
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

    public static void beforeHit(EntityLivingBase victim, Damage damage) {
        var source = damage.getSource().getImmediateEntity();
        float amount = damage.getAmount();
        if (source instanceof EntityLivingBase attacker)
            amount = visit(attacker, victim, DAMAGE, amount);
        amount = visit(victim, source, INCOMING_DAMAGE, amount);
        if (amount != damage.getAmount() && Float.isFinite(amount)) damage.setAmount(Math.max(0, amount));
    }

    public static void afterHit(EntityLivingBase victim, Damage damage) {
        var source = damage.getSource().getImmediateEntity();
        if (source instanceof EntityLivingBase attacker)
            visit(attacker, victim, POST_ATTACK, 0);
        visit(victim, source, POST_HURT, 0);
    }

    public interface Equipped {
        void highway$clearLocationEffects();
    }

    public static boolean hasDefinitions() {
        var registry = EnchantmentHelper.registries().lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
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
            ScopedValue.where(UPDATING, true).run(() -> visit(owner, owner, TICK, 0));
            var lookup = EnchantmentHelper.registries();
            var registry = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
            if ((registry == null || registry.size() == 0) && previous.isEmpty()) return;
            ScopedValue.where(UPDATING, true).run(() -> {
                Map<Key, Active> next = null;
                if (registry != null && !owner.isDead) for (var slot : SLOTS) {
                    var stack = owner.getCurrentItemOrArmor(slot.index());
                    if (stack == null || stack.stackSize <= 0) continue;
                    for (var entry : EnchantmentHelper.getDataEnchantments(stack, false).levels().entrySet()) {
                        var def = registry.getValue(entry.getKey());
                        if (def == null || !def.slots().contains(slot) || !def.effects().has(LOCATION_CHANGED)
                                || !EnchantmentHelper.supports(def, stack, false)) continue;
                        var context = new EnchantmentContext(lookup, entry.getKey(), Math.min(entry.getValue(), def.maxLevel()),
                                owner.worldObj, stack, slot, owner, Optional.empty(), owner.getRNG());
                        int index = 0;
                        for (var effect : def.effects().get(LOCATION_CHANGED)) {
                            int ordinal = index++;
                            if (!effect.matches(context)) continue;
                            if (next == null) next = new LinkedHashMap<>();
                            next.put(new Key(slot, entry.getKey(), ordinal), new Active(context, effect.effect()));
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

    private static float visit(EntityLivingBase owner, Entity target, DataComponentType<?> component, float value) {
        var lookup = EnchantmentHelper.registries();
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        if (registry == null || registry.size() == 0) return value;
        for (var slot : SLOTS) {
            var stack = owner.getCurrentItemOrArmor(slot.index());
            if (stack == null || stack.stackSize <= 0) continue;
            var levels = EnchantmentHelper.getDataEnchantments(stack, false).levels();
            for (var entry : levels.entrySet()) {
                var def = registry.getValue(entry.getKey());
                if (def == null || !def.effects().has(component) || !def.slots().contains(slot)
                        || !EnchantmentHelper.supports(def, stack, false)) continue;
                var context = new EnchantmentContext(lookup, entry.getKey(), Math.min(entry.getValue(), def.maxLevel()),
                        owner.worldObj, stack, slot, owner, Optional.ofNullable(target), owner.getRNG());
                float input = value;
                if (recursive(owner, slot, entry.getKey(), component)) continue;
                var dispatch = new Dispatch(owner, slot, entry.getKey(), component, ACTIVE.isBound() ? ACTIVE.get() : null);
                value = ScopedValue.where(ACTIVE, dispatch).call(() -> {
                    if (component == DAMAGE || component == INCOMING_DAMAGE)
                        return process(def.effects(), component == DAMAGE ? DAMAGE : INCOMING_DAMAGE, context, input);
                    var type = component == POST_ATTACK ? POST_ATTACK : component == POST_HURT ? POST_HURT : TICK;
                    forEach(def.effects(), type, context, effect ->
                            effect.apply(context, type == POST_ATTACK ? target : owner));
                    return input;
                });
            }
        }
        return value;
    }
}
