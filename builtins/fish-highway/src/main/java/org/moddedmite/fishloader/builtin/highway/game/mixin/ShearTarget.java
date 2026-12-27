package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.IShearable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntitySheep.class)
abstract class ShearTarget implements IShearable {
    public boolean isShearable(EntityPlayer player, ItemStack stack, World world, BlockPos pos) {
        var sheep = (EntitySheep) (Object) this;
        return sheep.isEntityAlive() && !sheep.isChild() && !sheep.getSheared();
    }

    public List<ItemStack> onSheared(EntityPlayer player, ItemStack stack, World world, BlockPos pos) {
        var sheep = (EntitySheep) (Object) this;
        sheep.setSheared(true);
        var drops = new ArrayList<ItemStack>();
        for (int n = 1 + sheep.getRNG().nextInt(3); n > 0; n--)
            drops.add(new ItemStack(Block.cloth.blockID, 1, sheep.getFleeceColor()));
        sheep.playSound("mob.sheep.shear", 1, 1);
        return drops;
    }

    @Override public int getShearingDamage(EntityPlayer player, ItemStack tool) { return 50; }
}
