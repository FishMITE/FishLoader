package net.neoforged.neoforge.event.enchanting;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class EnchantmentLevelSetEvent extends Event {
    private final EntityPlayer entity;
    private final ItemStack item;
    private final int enchantRow;
    private final int power;
    private final int originalLevel;
    private int level;
    public EnchantmentLevelSetEvent(EntityPlayer entity, ItemStack item, int enchantRow, int power, int originalLevel, int level) {
        this.entity = entity;
        this.item = item;
        this.enchantRow = enchantRow;
        this.power = power;
        this.originalLevel = originalLevel;
        this.level = level;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getItem() { return item; }
    public int getEnchantRow() { return enchantRow; }
    public int getPower() { return power; }
    public int getOriginalLevel() { return originalLevel; }
    public int getLevel() { return level; }
    public void setLevel(int value) { level = value; }
}
