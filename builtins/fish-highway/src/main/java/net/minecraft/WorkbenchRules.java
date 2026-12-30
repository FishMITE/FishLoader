package net.minecraft;

import net.minecraft.world.level.block.WorkbenchBlock;
import net.minecraft.world.item.crafting.MiteRules;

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
        if (menu instanceof MITEContainerCrafting crafting && menu.getSlot(0).getStack() != null)
            return allows(new MiteRules.Craft(crafting.player,menu,crafting.current_crafting_result,menu.getSlot(0).getStack()), recipe);
        return meetsRequirement(menu, recipe == null ? null : recipe.getMaterialToCheckToolBenchHardnessAgainst());
    }

    private static boolean meetsRequirement(Container menu, Material required) {
        boolean allowed=required==null || !(menu instanceof ContainerPlayer);
        if (menu instanceof ContainerWorkbench bench) {
            var custom=custom(menu);
            allowed=meets(custom==null ? BlockWorkbench.getToolMaterial(bench.getBlockMetadata())
                    : custom.tier().material(),required);
        }
        return allowed;
    }

    public static boolean allows(MiteRules.Craft context, IRecipe recipe) {
        var required = recipe == null ? null : recipe.getMaterialToCheckToolBenchHardnessAgainst();
        boolean allowed = meetsRequirement(context.menu(), required);
        var output = context.output();
        if (context.bench() instanceof net.neoforged.neoforge.common.extensions.IBlockExtension bench)
            allowed=bench.acceptsCraft(context,required,allowed);
        return net.minecraft.world.item.crafting.MiteRules.item(output).meetsWorkbenchRequirement(context,required,allowed);
    }
}
