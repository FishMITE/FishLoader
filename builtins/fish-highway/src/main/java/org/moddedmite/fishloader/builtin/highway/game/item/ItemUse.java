package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.neoforged.neoforge.common.ToolUseResult;
import net.minecraft.*;
import net.minecraft.world.item.ItemCooldowns;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import static net.minecraft.core.component.DataComponents.*;
import static org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.nativeValues;

/** A successful interaction, completed use or release owns exactly one settlement. */
public final class ItemUse {
    private static final java.util.List<net.minecraft.core.component.DataComponentType<?>> USE_PROPERTIES =
            java.util.List.of(CONSUMABLE, FOOD, net.minecraft.core.component.MiteDataComponents.NUTRITION,
                    USE_REMAINDER, USE_COOLDOWN, POTION_CONTENTS, BLOCKS_ATTACKS);

    public static boolean sameUse(ItemStack started, ItemStack current) {
        var a = started.getComponents();
        var b = current.getComponents();
        for (var type : USE_PROPERTIES) if (!java.util.Objects.equals(a.get(type), b.get(type))) return false;
        return true;
    }

    private static final ScopedValue<ItemUse> ACTIVE = ScopedValue.newInstance();
    private final EntityPlayer player;
    private final ItemStack source, before, remainder;
    private final int slot;
    private final Container menu;
    private boolean converted, equipped, finished, released;

    private ItemUse(EntityPlayer player, ItemStack source) {
        this.player = player;
        this.source = source;
        slot = player.inventory.currentItem;
        menu = player.openContainer;
        before = source.copy();
        var template = before.get(USE_REMAINDER);
        remainder = template == null || player.inCreativeMode() ? null : template.create();
    }

    /** Override R196's inventory-first conversion only when the stack controls the return. */
    public static boolean convert(EntityPlayer player) {
        var use = ACTIVE.isBound() ? ACTIVE.get() : null;
        if (use == null || use.player != player || use.source != player.getHeldItemStack()) return false;
        if (!use.before.has(USE_REMAINDER) && !nativeValues(use.before).has(USE_REMAINDER)) return false;
        if (!use.converted && !player.inCreativeMode() && use.source.stackSize > 0) {
            if (--use.source.stackSize == 0) player.setHeldItemStack(null);
            use.converted = true;
        }
        return true;
    }

    public static boolean run(EntityPlayer player, ItemStack stack, boolean finish, BooleanSupplier action) {
        return perform(player, stack, finish, () -> action.getAsBoolean() ? ToolUseResult.SUCCESS : ToolUseResult.PASS)
                == ToolUseResult.SUCCESS;
    }

    static void equipped(EntityPlayer player, ItemStack stack) {
        var use = ACTIVE.isBound() ? ACTIVE.get() : null;
        if (use != null && use.player == player && use.source == stack) use.equipped = true;
    }

    public static void released(EntityPlayer player, ItemStack stack) {
        var use = ACTIVE.isBound() ? ACTIVE.get() : null;
        if (use != null && use.player == player && use.source == stack) use.released = true;
    }

    public static void release(EntityPlayer player, ItemStack stack, int remaining, Runnable action) {
        if (player.worldObj.isRemote) { action.run(); return; }
        if (player.getHeldItemStack() != stack || ItemCooldowns.of(player).isOnCooldown(stack)) return;
        if (!stack.has(USE_COOLDOWN) && !stack.has(USE_REMAINDER) && !nativeValues(stack).has(USE_REMAINDER)) {
            action.run();
            return;
        }
        var use = new ItemUse(player, stack);
        ScopedValue.where(ACTIVE, use).run(action);
        if (!use.finished && (use.released || use.consumed()
                || ((net.neoforged.neoforge.common.extensions.IItemExtension)use.before.getItem())
                        .didReleaseUsing(use.before, stack, player, remaining)))
            Placement.afterCommit(player.worldObj, () -> use.commit(false));
    }

    public static ToolUseResult perform(EntityPlayer player, ItemStack stack, boolean finish, Supplier<ToolUseResult> action) {
        if (stack == null) return action.get();
        if (ItemCooldowns.of(player).isOnCooldown(stack)) return ToolUseResult.PASS;
        if (player.worldObj.isRemote) return action.get();
        var parent = ACTIVE.isBound() ? ACTIVE.get() : null;
        boolean nested = parent != null && parent.source == stack && parent.player == player;
        if (nested && !finish) return action.get();
        if (!finish && !stack.has(USE_COOLDOWN) && !stack.has(USE_REMAINDER)
                && !nativeValues(stack).has(USE_REMAINDER)) return action.get();
        var use = new ItemUse(player, stack);
        var result = ScopedValue.where(ACTIVE, use).call(action::get);
        if (result != ToolUseResult.SUCCESS || !finish && player.rightClickCancelled()) {
            if (use.converted && stack.stackSize == use.before.stackSize - 1) {
                var current = player.inventory.mainInventory[use.slot];
                if (current == stack || current == null) {
                    stack.stackSize++;
                    if (current == null) player.inventory.setInventorySlotContents(use.slot, stack);
                }
            }
            return result;
        }
        if (finish && nested) parent.finished = true;
        if (!use.finished && (finish || !player.isUsingItem() && (player.openContainer == use.menu || use.consumed())))
            Placement.afterCommit(player.worldObj, () -> use.commit(finish));
        return result;
    }

    private boolean consumed() {
        if (equipped) return false;
        if (converted || source.stackSize < before.stackSize) return true;
        if (before.stackSize != 1 || player.inventory.mainInventory[slot] != null) return false;
        // A callback may move the whole stack to another slot without using it.
        for (var stack : player.inventory.mainInventory) if (stack == source) return false;
        for (var stack : player.inventory.armorInventory) if (stack == source) return false;
        return true;
    }

    private void commit(boolean finish) {
        var food = before.get(CONSUMABLE);
        var current = player.inventory.mainInventory[slot];
        if (finish && food != null && !equipped && !converted && !player.inCreativeMode()
                && current == source && before.itemID == source.itemID && source.stackSize == before.stackSize) {
            // A modded finish callback may apply effects without invoking Item's conversion.
            if (--source.stackSize == 0) player.inventory.setInventorySlotContents(slot, null);
            current = player.inventory.mainInventory[slot];
        }
        if (consumed() && !player.inCreativeMode() && remainder != null) {
            if (current == null || current == source && source.stackSize <= 0)
                player.inventory.setInventorySlotContents(slot, remainder);
            else {
                player.inventory.addItemStackToInventory(remainder);
                if (remainder.stackSize > 0) player.dropPlayerItem(remainder);
            }
        }
        if (finish && food != null) {
            var potion = before.get(POTION_CONTENTS);
            // ItemPotion already applies its effects in the native finish callback.
            if (potion != null && !(before.getItem() instanceof ItemPotion))
                potion.applyToLivingEntity(player, 1F);
            for (var effect : food.onConsumeEffects()) effect.apply(player);
            if (player instanceof ServerPlayer server)
                net.minecraft.advancements.triggers.CriteriaTriggers.CONSUME_ITEM.trigger(server, before);
        }
        var cooldown = before.get(USE_COOLDOWN);
        if (cooldown != null) cooldown.apply(before, player);
    }
}
