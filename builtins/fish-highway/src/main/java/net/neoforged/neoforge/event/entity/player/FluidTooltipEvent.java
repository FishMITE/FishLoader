package net.neoforged.neoforge.event.entity.player;

import java.util.List;
import net.minecraft.EntityPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.tooltip.TooltipContext;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidTooltipEvent extends Event {
    private final FluidStack stack;
    private final TooltipContext context;
    private final List<String> lines;
    public FluidTooltipEvent(FluidStack stack, TooltipContext context, List<String> lines) {
        this.stack = stack;
        this.context = context;
        this.lines = lines;
    }
    public EntityPlayer getEntity() { return context.player(); }
    public FluidStack getFluidStack() { return stack; }
    public TooltipContext getContext() { return context; }
    public List<String> getToolTip() { return lines; }
    public boolean isAdvanced() { return context.advanced(); }
}
