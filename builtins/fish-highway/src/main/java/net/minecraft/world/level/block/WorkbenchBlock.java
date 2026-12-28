package net.minecraft.world.level.block;

import net.minecraft.BlockWorkbench;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

public class WorkbenchBlock extends BlockWorkbench {
    public final Identifier tierId;

    public WorkbenchBlock(Identifier tierId) {
        super(ConstructionContext.takeBlockId());
        this.tierId = java.util.Objects.requireNonNull(tierId);
        setUnlocalizedName(ConstructionContext.defaultName());
        setTextureName(ConstructionContext.defaultTexture(null));
    }

    public WorkbenchTier tier() {
        return BuiltInRegistries.WORKBENCH_TIER.getValueOrThrow(tierId);
    }
}
