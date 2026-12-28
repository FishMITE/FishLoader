package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

public final class Shearing {
    private Shearing() {}

    public static boolean attempt(Entity target, EntityPlayer player, ItemStack stack) {
        if (!(target instanceof IShearable shearable) || stack == null || player.getHeldItemStack() != stack
                || player.worldObj != target.worldObj || !target.isEntityAlive()) return false;
        var tool = (IItemStackExtension) (Object) stack;
        if (!tool.canPerformAction(ItemAbilities.SHEARS_HARVEST)) return false;
        var pos = new BlockPos(target.getBlockPosX(), target.getBlockPosY(), target.getBlockPosZ());
        var world = target.worldObj;
        if (!shearable.isShearable(player, stack, world, pos) || player.getHeldItemStack() != stack) return false;
        if (!world.isRemote) {
            for (var drop : shearable.onSheared(player, stack, world, pos))
                shearable.spawnShearedDrop(world, pos, drop);
            int wear = shearable.getShearingDamage(player,stack);
            if (wear > 0 && player.getHeldItemStack() == stack) player.tryDamageHeldItem(DamageSource.generic,wear);
        }
        return true;
    }
}
