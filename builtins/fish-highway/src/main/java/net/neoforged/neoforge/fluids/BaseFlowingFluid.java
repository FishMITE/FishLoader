package net.neoforged.neoforge.fluids;

import java.util.function.Supplier;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;

public class BaseFlowingFluid extends FlowingFluid {
    private final Supplier<? extends LiquidBlock> supplier;
    public BaseFlowingFluid(Properties properties, Supplier<? extends LiquidBlock> supplier) {
        super(properties);
        this.supplier = supplier;
    }
    public LiquidBlock block() { return supplier.get(); }
}
