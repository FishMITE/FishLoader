package org.moddedmite.fishloader.builtin.highway.game.events;

import java.util.function.Supplier;
import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IItemEntityExtension;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Only user-initiated drops, excluding death, crafting remainders and container cleanup. */
public final class TossHooks {
    private static final ScopedValue<TossHooks> ACTIVE = ScopedValue.newInstance();
    private ItemStack stack;
    private final boolean includeThrowerName;

    private TossHooks(ItemStack stack, boolean includeThrowerName) {
        this.stack = stack;
        this.includeThrowerName = includeThrowerName;
    }

    public static EntityItem toss(ItemStack stack, Supplier<EntityItem> drop) {
        return toss(stack, false, drop);
    }

    public static EntityItem toss(ItemStack stack, boolean includeThrowerName, Supplier<EntityItem> drop) {
        return ScopedValue.where(ACTIVE, new TossHooks(stack, includeThrowerName)).call(drop::get);
    }

    public static boolean cancelled(EntityPlayer player, ItemStack stack, EntityItem item) {
        if (player.worldObj.isRemote || !ACTIVE.isBound() || ACTIVE.get().stack != stack) return false;
        ACTIVE.get().stack = null;
        if (ACTIVE.get().includeThrowerName)
            ((IItemEntityExtension)item).setThrowerName(player.getCommandSenderName());
        return EVENT_BUS.post(new ItemTossEvent(item, player)).isCanceled();
    }
}
