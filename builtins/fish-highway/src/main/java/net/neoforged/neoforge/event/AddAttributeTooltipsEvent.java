package net.neoforged.neoforge.event;

import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.tooltip.TooltipContext;

public final class AddAttributeTooltipsEvent extends Event {
    private final ItemStack stack;
    private final TooltipContext context;
    private final Consumer<String> output;
    private final boolean show;
    public AddAttributeTooltipsEvent(ItemStack stack, Consumer<String> output, TooltipContext context, boolean show) {
        this.stack = stack;
        this.output = output;
        this.context = context;
        this.show = show;
    }
    public ItemStack getStack() { return stack; }
    public TooltipContext getContext() { return context; }
    public boolean shouldShow() { return show; }
    public void addTooltipLines(String... lines) {
        for (String line : lines) output.accept(line);
    }
}
