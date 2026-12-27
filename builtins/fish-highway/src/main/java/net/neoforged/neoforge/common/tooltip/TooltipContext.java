package net.neoforged.neoforge.common.tooltip;

import java.util.*;
import net.minecraft.EntityPlayer;
import net.minecraft.Slot;
import net.minecraft.core.component.DataComponentType;

/** Player and slot can be absent in previews. Visibility belongs to this tooltip only. */
public final class TooltipContext {
    private final EntityPlayer player;
    private final boolean advanced;
    private final Slot slot;
    private final Set<DataComponentType<?>> hidden = new HashSet<>();
    public TooltipContext(EntityPlayer player, boolean advanced, Slot slot) {
        this.player = player;
        this.advanced = advanced;
        this.slot = slot;
    }
    public EntityPlayer player() { return player; }
    public boolean advanced() { return advanced; }
    public Slot slot() { return slot; }
    public void hide(DataComponentType<?> type) { hidden.add(type); }
    public boolean shows(DataComponentType<?> type) { return !hidden.contains(type); }
}
