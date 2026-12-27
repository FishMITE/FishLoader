package net.neoforged.neoforge.common.tooltip;

import java.util.function.Consumer;
import net.minecraft.ItemStack;

@FunctionalInterface
public interface TooltipAppender {
    void append(ItemStack stack, TooltipContext context, Consumer<String> output);
}
