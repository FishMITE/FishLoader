package net.minecraft.world.level.block;

import java.util.Objects;
import net.minecraft.Material;
import net.minecraft.core.Registry;
import static net.minecraft.core.registries.BuiltInRegistries.WORKBENCH_TIER;

/** R196 compares tool material durability, independently of the crafting speed bonus. */
public record WorkbenchTier(Material material, float speedBonus) {
    public WorkbenchTier {
        Objects.requireNonNull(material);
        if (!Float.isFinite(speedBonus) || speedBonus < 0) throw new IllegalArgumentException("Invalid speed bonus");
    }

    public static void bootstrap() {
        register("flint", Material.flint, .2f);
        register("obsidian", Material.obsidian, .2f);
        register("copper", Material.copper, .3f);
        register("silver", Material.silver, .3f);
        register("gold", Material.gold, .3f);
        register("iron", Material.iron, .4f);
        register("ancient_metal", Material.ancient_metal, .5f);
        register("mithril", Material.mithril, .6f);
        register("adamantium", Material.adamantium, .7f);
    }

    private static void register(String name, Material material, float speed) {
        Registry.register(WORKBENCH_TIER, "mite:" + name, new WorkbenchTier(material, speed));
    }
}
