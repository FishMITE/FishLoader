package net.minecraft;

import net.minecraft.world.level.block.WorkbenchBlock;

public final class WorkbenchRules {
    private WorkbenchRules() {}

    public interface Access {
        WorkbenchBlock highway$bench();
    }

    public static WorkbenchBlock custom(Container menu) {
        return menu instanceof Access access ? access.highway$bench() : null;
    }

    public static boolean meets(Material tools, Material required) {
        return required == null || tools != null && tools.durability >= required.durability;
    }

    public static boolean allows(Container menu, IRecipe recipe) {
        Material required = recipe==null ? null : recipe.getMaterialToCheckToolBenchHardnessAgainst();
        boolean allowed=required==null || !(menu instanceof ContainerPlayer);
        if (menu instanceof ContainerWorkbench bench) {
            var custom=custom(menu);
            allowed=meets(custom==null ? BlockWorkbench.getToolMaterial(bench.getBlockMetadata())
                    : custom.tier().material(),required);
        }
        if (!(menu instanceof MITEContainerCrafting crafting) || menu.getSlot(0).getStack()==null) return allowed;
        var output=menu.getSlot(0).getStack();
        var context=new net.minecraft.world.item.crafting.MiteRules.Craft(crafting.player,menu,crafting.current_crafting_result,output);
        if (context.bench() instanceof net.neoforged.neoforge.common.extensions.IBlockExtension bench)
            allowed=bench.acceptsCraft(context,required,allowed);
        return net.minecraft.world.item.crafting.MiteRules.item(output).meetsWorkbenchRequirement(context,required,allowed);
    }
}
