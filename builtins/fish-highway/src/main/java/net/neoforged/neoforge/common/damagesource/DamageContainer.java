package net.neoforged.neoforge.common.damagesource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.DamageSource;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

/** Mutable state for one hit. Nested hits have independent containers. */
public final class DamageContainer {
    public enum Reduction {
        INVULNERABILITY, ARMOR, ENCHANTMENTS, MOB_EFFECTS, ABSORPTION, INNATE_RESISTANCE
    }

    private final DamageSource source;
    private final float original;
    private final EnumMap<Reduction, Float> reductions = new EnumMap<>(Reduction.class);
    private final EnumMap<Reduction, List<IReductionFunction>> modifiers = new EnumMap<>(Reduction.class);
    private float amount, blocked, shieldDamage, inflicted;
    private int invulnerabilityTicks = 20;
    private boolean sideEffects = true;

    public DamageContainer(DamageSource source, float original) {
        this.source = source;
        this.original = amount = original;
    }

    public DamageSource getSource() { return source; }
    public float getOriginalDamage() { return original; }
    public float getNewDamage() { return amount; }
    public void setNewDamage(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid damage " + value);
        amount = value;
    }
    public int getPostAttackInvulnerabilityTicks() { return invulnerabilityTicks; }
    public void setPostAttackInvulnerabilityTicks(int ticks) {
        if (ticks < 0) throw new IllegalArgumentException("Negative invulnerability duration");
        invulnerabilityTicks = ticks;
    }
    public boolean shouldCauseSideEffects() { return sideEffects; }
    public void setShouldCauseSideEffects(boolean value) { sideEffects = value; }
    public float getBlockedDamage() { return blocked; }
    public float getShieldDamage() { return shieldDamage; }
    public float getInflictedDamage() { return inflicted; }
    public float getReduction(Reduction type) { return reductions.getOrDefault(type, 0F); }

    public void addModifier(Reduction type, IReductionFunction modifier) {
        modifiers.computeIfAbsent(type, ignored -> new ArrayList<>()).add(Objects.requireNonNull(modifier));
    }

    public void setReduction(Reduction type, float reduction) {
        var functions = modifiers.get(type);
        if (functions != null) {
            for (var function : functions) {
                reduction = function.modify(this, reduction);
                if (!Float.isFinite(reduction)) throw new IllegalArgumentException("Invalid reduction for " + type);
            }
        }
        if (type == Reduction.ABSORPTION) reduction = Math.clamp(reduction, 0F, amount);
        reductions.put(type, reduction);
        setNewDamage(Math.max(0, amount - reduction));
    }

    public void setBlockedDamage(LivingShieldBlockEvent event) {
        if (!event.getBlocked()) return;
        blocked = event.getBlockedDamage();
        shieldDamage = Math.max(0, event.shieldDamage());
        setNewDamage(Math.max(0, amount - blocked));
    }

    public void captureInflictedDamage() { inflicted = amount; }
}
