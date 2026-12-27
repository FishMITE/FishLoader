package net.neoforged.neoforge.common;

import java.util.List;
import net.minecraft.*;
import net.minecraft.core.BlockPos;

/** Entity shearing. Only the eligibility check is called on the client. */
public interface IShearable {
    boolean isShearable(EntityPlayer player, ItemStack stack, World world, BlockPos pos);
    List<ItemStack> onSheared(EntityPlayer player, ItemStack stack, World world, BlockPos pos);

    default int getShearingDamage(EntityPlayer player, ItemStack tool) { return 0; }

    default void spawnShearedDrop(World world, BlockPos pos, ItemStack stack) {
        var entity = (Entity) this;
        var drop = entity.dropItemStack(stack, 1F);
        if (drop == null) return;
        var random = entity instanceof EntityLivingBase living ? living.getRNG() : world.rand;
        drop.motionY += random.nextFloat() * .05F;
        drop.motionX += (random.nextFloat() - random.nextFloat()) * .1F;
        drop.motionZ += (random.nextFloat() - random.nextFloat()) * .1F;
    }
}
