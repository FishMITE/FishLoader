package net.neoforged.neoforge.event.enchanting;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class EnchantedEntityLootEvent extends Event {
    private final EntityLivingBase entity;
    private final DamageSource damageSource;
    private int enchantmentLevel;

    public EnchantedEntityLootEvent(EntityLivingBase entity, DamageSource damageSource, int enchantmentLevel) {
        this.entity = entity;
        this.damageSource = damageSource;
        this.enchantmentLevel = enchantmentLevel;
    }
    public EntityLivingBase getEntity() { return entity; }
    public DamageSource getDamageSource() { return damageSource; }
    public int getEnchantmentLevel() { return enchantmentLevel; }
    public void setEnchantmentLevel(int value) { enchantmentLevel = value; }
    public Enchantment getEnchantment() { return Enchantment.looting; }
}
