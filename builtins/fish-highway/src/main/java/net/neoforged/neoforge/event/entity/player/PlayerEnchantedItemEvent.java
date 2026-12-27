package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;

/** Compatibility name for the completed enchantment. */
public final class PlayerEnchantedItemEvent extends PlayerEnchantItemEvent {
    public PlayerEnchantedItemEvent(EntityPlayer player, ItemStack input, ItemStack result, int spent) {
        super(player,input,result,spent);
    }
}
