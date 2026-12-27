package net.neoforged.neoforge.event;

import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.tooltip.TooltipContext;

public final class GatherSkippedAttributeTooltipsEvent extends Event {
    private final ItemStack stack;
    private final TooltipContext context;
    private final Set<Identifier> ids = new HashSet<>();
    private final Set<EquipmentSlot> groups = new HashSet<>();
    private boolean all;

    public GatherSkippedAttributeTooltipsEvent(ItemStack stack, TooltipContext context) {
        this.stack = stack;
        this.context = context;
    }
    public ItemStack getStack() { return stack; }
    public TooltipContext getContext() { return context; }
    public void skipId(Identifier id) { ids.add(id); }
    public void skipGroup(EquipmentSlot group) { groups.add(group); }
    public void setSkipAll(boolean skip) { all = skip; }
    public boolean isSkippingAll() { return all; }
    public boolean isSkipped(Identifier id) { return all || ids.contains(id); }
    public boolean isSkipped(EquipmentSlot slot) { return all || groups.contains(slot); }
}
