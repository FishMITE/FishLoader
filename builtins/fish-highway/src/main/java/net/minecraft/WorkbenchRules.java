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
        if (recipe == null) return true;
        Material required = recipe.getMaterialToCheckToolBenchHardnessAgainst();
        if (required == null) return true;
        if (!(menu instanceof ContainerWorkbench bench)) return !(menu instanceof ContainerPlayer);
        var custom = custom(menu);
        return meets(custom == null ? BlockWorkbench.getToolMaterial(bench.getBlockMetadata())
                : custom.tier().material(), required);
    }
}
