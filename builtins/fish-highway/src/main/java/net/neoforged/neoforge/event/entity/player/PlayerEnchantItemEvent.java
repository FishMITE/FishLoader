package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public class PlayerEnchantItemEvent extends Event {
    private final EntityPlayer entity;
    private final ItemStack input;
    private final ItemStack enchantedItem;
    private final int xpSpent;

    public PlayerEnchantItemEvent(EntityPlayer entity, ItemStack input, ItemStack enchantedItem, int xpSpent) {
        this.entity = entity;
        this.input = input;
        this.enchantedItem = enchantedItem;
        this.xpSpent = xpSpent;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getInput() { return input; }
    public ItemStack getEnchantedItem() { return enchantedItem; }
    public int getXpSpent() { return xpSpent; }


    /** Stored ranks after the table has selected the final book entries. */
    @SuppressWarnings("unchecked")
    public java.util.Map<Enchantment,Integer> getEnchantments() {
        java.util.Map<Integer,Integer> ranks = enchantedItem.getItem() == Item.enchantedBook
                ? EnchantmentHelper.getStoredEnchantmentsMap(enchantedItem)
                : EnchantmentHelper.getEnchantmentsMap(enchantedItem);
        var result = new java.util.LinkedHashMap<Enchantment,Integer>();
        ranks.forEach((id,rank) -> result.put(Enchantment.get(id),rank));
        return java.util.Collections.unmodifiableMap(result);
    }

    /** Fish pre-commit hook. The enclosing event reports successful enchants only. */
    public static final class Pre extends Event implements ICancellableEvent {
        private final java.util.Map<Enchantment,Integer> replacements = new java.util.LinkedHashMap<>();
        /** Empty keeps the R196 roll. Nonempty replaces the ordinary item/book candidates. */
        public java.util.Map<Enchantment,Integer> getEnchantments() { return replacements; }
        private final EntityPlayer entity;
        private final ItemStack item;
        private final int slot;
        private int level;
        public Pre(EntityPlayer entity, ItemStack item, int slot, int level) {
            this.entity = entity;
            this.item = item;
            this.slot = slot;
            this.level = level;
        }
        public EntityPlayer getEntity() { return entity; }
        public ItemStack getItem() { return item; }
        public int getSlot() { return slot; }
        public int getLevel() { return level; }
        public void setLevel(int value) { level = value; }
    }
}
