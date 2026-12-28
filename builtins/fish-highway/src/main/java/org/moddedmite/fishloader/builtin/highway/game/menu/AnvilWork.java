package org.moddedmite.fishloader.builtin.highway.game.menu;

import net.minecraft.*;

public interface AnvilWork {
    record Offer(ItemStack left, ItemStack right, ItemStack output, String name, int count, ItemStack remainder) {}
    boolean fish$refreshDefinitions();
    boolean fish$approve(EntityPlayer player, boolean quick);
    boolean fish$finish(EntityPlayer player);
    void fish$done();
    int fish$damage(int original);
}
