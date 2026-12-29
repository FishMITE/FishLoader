package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public interface IPlayerExtension {
    default net.minecraft.world.item.ItemCooldowns getCooldowns() {
        return net.minecraft.world.item.ItemCooldowns.of((EntityPlayer)this);
    }
    default boolean isFakePlayer() { return false; }

    default boolean hasCorrectToolForDrops(BlockState state, World level, BlockPos pos) {
        var player = (EntityPlayer)this;
        return player.worldObj == level && !state.isAir()
                && player.getCurrentPlayerStrVsBlock(pos.getX(), pos.getY(), pos.getZ(), true) > 0;
    }

    default boolean mayFly() { return ((EntityPlayer)this).capabilities.allowFlying; }

    default boolean isCloseEnough(Entity target, double distance) {
        var player = (EntityPlayer)this;
        var box = target.boundingBox;
        double radius = target.getCollisionBorderSize(player);
        double x = player.posX, y = player.posY + player.getEyeHeight(), z = player.posZ;
        x -= Math.clamp(x, box.minX - radius, box.maxX + radius);
        y -= Math.clamp(y, box.minY - radius, box.maxY + radius);
        z -= Math.clamp(z, box.minZ - radius, box.maxZ + radius);
        return distance > 0 && x*x + y*y + z*z < distance*distance;
    }

    default boolean meetsCraftingSkills(MiteRules.Craft context, boolean allowed) { return allowed; }
    default float getCraftingLevelBonus(MiteRules.Craft context, float bonus) { return bonus; }
    default boolean hasCraftingPenalty(MiteRules.Craft context, boolean clumsy) { return clumsy; }
    default int getCraftingTicks(MiteRules.Craft context, int ticks) { return ticks; }
    default int getCraftingExperience(MiteRules.Craft context, int cost) { return cost; }
    default boolean meetsRepairSkills(MiteRules.Repair context, boolean allowed) { return allowed; }
    default MiteRules.Food getFoodValues(ItemStack stack, MiteRules.Food values) { return values; }
}
