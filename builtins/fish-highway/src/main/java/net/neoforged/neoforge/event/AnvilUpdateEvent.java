package net.neoforged.neoforge.event;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class AnvilUpdateEvent extends Event implements ICancellableEvent {
    private final EntityPlayer entity;
    private final ItemStack left;
    private final ItemStack right;
    private final String name;
    private final BlockAnvil anvil;
    private ItemStack output;
    private int materialCost;
    private ItemStack remainder;
    public AnvilUpdateEvent(EntityPlayer entity, ItemStack left, ItemStack right, String name, BlockAnvil anvil, ItemStack output, int materialCost, ItemStack remainder) {
        this.entity = entity;
        this.left = left;
        this.right = right;
        this.name = name;
        this.anvil = anvil;
        this.output = output;
        this.materialCost = materialCost;
        this.remainder = remainder;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getLeft() { return left; }
    public ItemStack getRight() { return right; }
    public String getName() { return name; }
    public BlockAnvil getAnvil() { return anvil; }
    public ItemStack getOutput() { return output; }
    public void setOutput(ItemStack value) { output = value; }
    public int getMaterialCost() { return materialCost; }
    public void setMaterialCost(int value) { materialCost = value; }
    public ItemStack getRemainder() { return remainder; }
    public void setRemainder(ItemStack value) { remainder = value; }
}
