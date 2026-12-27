package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.minecraft.world.entity.*;
import java.util.*;

public final class LivingEquipmentChangeEvent extends net.neoforged.bus.api.Event {
    private final EntityLivingBase entity;
    private final EquipmentSlot slot;
    private final ItemStack from, to;
    public LivingEquipmentChangeEvent(EntityLivingBase entity, EquipmentSlot slot, ItemStack from, ItemStack to) {
        this.entity = entity;
        this.slot = slot;
        this.from = ItemStack.copyItemStack(from);
        this.to = ItemStack.copyItemStack(to);
    }
    public EntityLivingBase getEntity() { return entity; }
    public EquipmentSlot getSlot() { return slot; }
    public ItemStack getFrom() { return ItemStack.copyItemStack(from); }
    public ItemStack getTo() { return ItemStack.copyItemStack(to); }
}
