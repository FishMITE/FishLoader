package net.minecraft.world.level.material;

import net.minecraft.Entity;
import net.minecraft.world.level.block.LiquidBlock;

public abstract class FlowingFluid extends Fluid {
    protected FlowingFluid(Properties properties) { super(properties); }
    public abstract LiquidBlock block();
    /** Full-height, non-collectible pour. The first tick starts flow before normal decay. */
    public FluidState getPour() { return state(15); }
    public FluidState getSource() { return defaultFluidState(); }
    public FluidState getFlowing(int amount) {
        if (amount<1 || amount>8) throw new IllegalArgumentException();
        return state(amount==8 ? 8 : 8-amount);
    }
    public void entityInside(Entity entity, double depth) {}
}
