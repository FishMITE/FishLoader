package net.neoforged.neoforge.event.entity.player;

import java.util.List;
import net.minecraft.*;

public final class ItemTooltipEvent extends PlayerEvent {
    private final List<String> lines;
    private final ItemStack stack;
    private final boolean advanced;
    private final Slot slot;
    public Slot getSlot() { return slot; }
    public record Context(EntityPlayer player, boolean advanced, Slot slot) {}
    public Context getContext() { return new Context(getEntity(), advanced, slot); }
    public ItemTooltipEvent(EntityPlayer player, ItemStack stack, List<String> lines, boolean advanced) {
        this(player, stack, lines, advanced, null);
    }
    public ItemTooltipEvent(EntityPlayer player, ItemStack stack, List<String> lines, boolean advanced, Slot slot) {
        super(player);
        this.slot = slot;
        this.stack = stack;
        this.lines = lines;
        this.advanced = advanced;
    }
    public List<String> getToolTip() { return lines; }
    public ItemStack getItemStack() { return stack; }
    public boolean isAdvanced() { return advanced; }
}
