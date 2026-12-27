package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.world.level.block.WorkbenchBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ContainerWorkbench.class)
public abstract class WorkbenchMenuMixin implements WorkbenchRules.Access {
    @Shadow private int x;
    @Shadow private int y;
    @Shadow private int z;

    @Override public WorkbenchBlock highway$bench() {
        var menu = (ContainerWorkbench)(Object)this;
        return menu.world.getBlock(x, y, z) instanceof WorkbenchBlock block ? block : null;
    }

    // Preserve the vanilla distance check.
    @Redirect(method = "canInteractWith", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;getBlockId(III)I"))
    private int highway$recognize(World world, int x, int y, int z) {
        return highway$bench() == null ? world.getBlockId(x, y, z) : Block.workbench.blockID;
    }
}
