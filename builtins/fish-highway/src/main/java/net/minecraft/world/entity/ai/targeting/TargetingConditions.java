package net.minecraft.world.entity.ai.targeting;

import net.minecraft.EntityLivingBase;
import net.minecraft.EntityPlayer;
import net.minecraft.WorldServer;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.CombatBridge;

public final class TargetingConditions {
    public static final TargetingConditions DEFAULT = forCombat();
    private final boolean combat;
    private double range = -1;
    private boolean sight = true;
    private boolean visibility = true;
    private Selector selector;

    private TargetingConditions(boolean combat) { this.combat = combat; }
    public static TargetingConditions forCombat() { return new TargetingConditions(true); }
    public static TargetingConditions forNonCombat() { return new TargetingConditions(false); }

    public TargetingConditions copy() {
        var copy = new TargetingConditions(combat).range(range).selector(selector);
        copy.sight = sight;
        copy.visibility = visibility;
        return copy;
    }

    public TargetingConditions range(double range) { this.range = range; return this; }
    public TargetingConditions selector(Selector filter) { selector = filter; return this; }
    public TargetingConditions ignoreLineOfSight() { sight = false; return this; }
    public TargetingConditions ignoreInvisibilityTesting() { visibility = false; return this; }

    public boolean test(WorldServer level, EntityLivingBase body, EntityLivingBase target) {
        if (target == body || target.worldObj != level || !target.isEntityAlive()) return false;
        if (selector != null && !selector.test(target, level)) return false;
        if (body == null) return !combat || !(target instanceof EntityPlayer player && player.capabilities.disableDamage);
        if (body.worldObj != level || combat && !CombatBridge.canAttack(body, target)) return false;
        if (range > 0) {
            double radius = visibility && target.isInvisible() ? Math.min(2, range) : range;
            if (body.getDistanceSqToEntity(target) > radius * radius) return false;
        }
        return !sight || body.canSeeEntity(target);
    }

    @FunctionalInterface
    public interface Selector {
        boolean test(EntityLivingBase target, WorldServer level);
    }
}
