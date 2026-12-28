package org.moddedmite.fishloader.builtin.highway.game.entity.ai;

import java.util.Objects;
import net.minecraft.*;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.sensing.SensorType;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BrainSerialization;

/** Owned by a single mob. No world or entity lookup table. */
public final class BrainRuntime {
    private Brain<EntityLiving> brain;
    private boolean constructing;
    private boolean stopping;
    private boolean detached;
    private World ownerWorld;
    private DamageObservation damage;
    private BrainSerialization storage = new BrainSerialization();

    public Brain<?> peek() { return brain; }

    @SuppressWarnings("unchecked")
    private Brain<EntityLiving> create(EntityLiving mob, Brain.Packed packed) {
        if (constructing) throw new IllegalStateException("Recursive makeBrain: " + mob.getClass());
        constructing = true;
        try {
            return Objects.requireNonNull(((Brain.Owner<EntityLiving>) mob).makeBrain(packed));
        } finally {
            constructing = false;
        }
    }

    public Brain<EntityLiving> getOrCreate(EntityLiving mob) {
        if (constructing) throw new IllegalStateException("Recursive makeBrain: " + mob.getClass());
        if (stopping) return brain;
        if (brain != null && (detached || ownerWorld != mob.worldObj)) {
            if (!detached && ownerWorld instanceof WorldServer old) {
                detach(old, mob);
            }
            brain = create(mob, brain.pack());
            detached = false;
        }
        if (brain == null) brain = create(mob, Brain.Packed.EMPTY);
        ownerWorld = mob.worldObj;
        return brain;
    }

    public void hit(WorldServer level, DamageSource source) {
        if (brain == null || brain.hasSensor(SensorType.HURT_BY))
            damage = new DamageObservation(level, level.getTotalWorldTime(), source);
    }

    public DamageSource consume(WorldServer level) {
        var last = damage;
        damage = null;
        if (last == null || last.world() != level) return null;
        long age = level.getTotalWorldTime() - last.time();
        return age >= 0 && age < 40 ? last.source() : null;
    }

    @SuppressWarnings("unchecked")
    public void tick(WorldServer level, EntityLiving mob) {
        var current = getOrCreate(mob);
        if (!current.hasSensor(SensorType.HURT_BY)) damage = null;
        current.tick(level, mob);
        if (brain == current && !detached && mob.worldObj == level)
            ((Brain.Owner<EntityLiving>) mob).updateActivity(current);
    }

    public void detach(WorldServer level, EntityLiving mob) {
        if (damage != null && damage.world() == level) damage = null;
        if (ownerWorld != level || detached || brain == null) return;
        if (stopping) return;
        stopping = true;
        try {
            brain.stopAll(level, mob);
        } finally {
            stopping = false;
        }
        detached = true;
        ownerWorld = null;
    }

    public void restore(EntityLiving mob, NBTTagCompound tag) {
        var next = new BrainSerialization();
        var replacement = create(mob, next.read(tag));
        if (ownerWorld instanceof WorldServer level) detach(level, mob);
        next.accept(replacement);
        storage = next;
        brain = replacement;
        ownerWorld = mob.worldObj;
        detached = false;
    }

    public void save(NBTTagCompound tag) {
        if (brain != null) storage.write(tag, brain);
    }
}
