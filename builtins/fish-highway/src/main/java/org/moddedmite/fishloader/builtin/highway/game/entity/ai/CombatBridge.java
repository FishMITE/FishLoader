package org.moddedmite.fishloader.builtin.highway.game.entity.ai;

import net.minecraft.*;

public final class CombatBridge {
    private CombatBridge() {}

    public static boolean canAttack(EntityLivingBase body, EntityLivingBase target) {
        return body != target && body.worldObj == target.worldObj && target.isEntityAlive()
                && !body.isOnSameTeam(target)
                && (!(body instanceof EntityLiving mob) || mob.canAttackClass(target.getClass()))
                && !(target instanceof EntityPlayer player && player.capabilities.disableDamage);
    }

    public static boolean ranged(EntityLiving body) {
        return body instanceof IRangedAttackMob && body.getHeldItem() instanceof ItemBow;
    }

    public static boolean withinRange(EntityLiving body, EntityLivingBase target) {
        if (!ranged(body)) return body.hasLineOfStrikeAndTargetIsWithinStrikingDistance(target);
        double range = body.getEntityAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE.value());
        return body.getDistanceSqToEntity(target) <= range * range && body.canSeeEntity(target);
    }
}
