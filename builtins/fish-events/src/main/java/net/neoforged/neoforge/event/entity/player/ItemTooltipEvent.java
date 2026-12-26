package net.neoforged.neoforge.event.entity.player;

import java.util.List;
import net.minecraft.*;

public final class ItemTooltipEvent extends PlayerEvent {
    private final List<String> lines;
    private final ItemStack stack;
    private final boolean advanced;
    public ItemTooltipEvent(EntityPlayer player, ItemStack stack, List<String> lines, boolean advanced) {
        super(player);
        this.stack = stack;
        this.lines = lines;
        this.advanced = advanced;
    }
    public List<String> getToolTip() { return lines; }
    public ItemStack getItemStack() { return stack; }
    public boolean isAdvanced() { return advanced; }
}
