package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.neoforged.neoforge.common.ToolUseResult;
import net.minecraft.*;
import net.minecraft.world.item.ItemCooldowns;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import static net.minecraft.core.component.DataComponents.*;
import static net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.nativeValues;

/** One use owns the pre-use stack and exactly one conversion. */
public final class ItemUse {
    private static final ScopedValue<ItemUse> ACTIVE = ScopedValue.newInstance();
    private final EntityPlayer player;
    private final ItemStack source, before, remainder;
    private boolean converted, finished;

    private ItemUse(EntityPlayer player, ItemStack source) {
        this.player = player;
        this.source = source;
        before = source.copy();
        var template = before.get(USE_REMAINDER);
        remainder = template == null ? null : template.create();
    }

    public static ItemStack convert(EntityPlayer player, ItemStack original) {
        var use = ACTIVE.orElse(null);
        if (use == null || use.player != player || use.source != player.getHeldItemStack() || use.converted) return original;
        use.converted = true;
        if (player.inCreativeMode()) return original;
        if (use.remainder != null || nativeValues(use.before).has(USE_REMAINDER)) return use.remainder;
        return original;
    }

    public static boolean run(EntityPlayer player, ItemStack stack, boolean finish, BooleanSupplier action) {
        return perform(player, stack, finish, () -> action.getAsBoolean() ? ToolUseResult.SUCCESS : ToolUseResult.PASS)
                == ToolUseResult.SUCCESS;
    }

    static void equipped(EntityPlayer player, ItemStack stack) {
        var use = ACTIVE.orElse(null);
        if (use != null && use.player == player && use.source == stack) use.converted = true;
    }

    public static ToolUseResult perform(EntityPlayer player, ItemStack stack, boolean finish, Supplier<ToolUseResult> action) {
        if (stack == null) return action.get();
        if (!finish && ItemCooldowns.of(player).isOnCooldown(stack)) return ToolUseResult.PASS;
        if (player.worldObj.isRemote) return action.get();
        var parent = ACTIVE.orElse(null);
        boolean nested = parent != null && parent.source == stack && parent.player == player;
        if (nested && !finish) return action.get();
        if (!finish && !stack.has(USE_COOLDOWN) && !stack.has(USE_REMAINDER)
                && !nativeValues(stack).has(USE_REMAINDER)) return action.get();
        var use = new ItemUse(player, stack);
        var result = ScopedValue.where(ACTIVE, use).call(action::get);
        if (result != ToolUseResult.SUCCESS) return result;
        if (finish && nested) parent.finished = true;
        if (!use.finished && (finish || !player.isUsingItem() && !player.rightClickCancelled()))
            Placement.afterCommit(player.worldObj, () -> use.commit(finish));
        return result;
    }

    private void commit(boolean finish) {
        var food = before.get(CONSUMABLE);
        if (finish && food != null && !converted && !player.inCreativeMode()
                && player.getHeldItemStack() == source && before.itemID == source.itemID && source.stackSize == before.stackSize) {
            player.convertOneOfHeldItem(remainder);
            converted = true;
        }
        if (!converted && !player.inCreativeMode() && remainder != null && source.stackSize < before.stackSize) {
            var held = player.getHeldItemStack();
            if (held == null || held == source && source.stackSize <= 0) player.setHeldItemStack(remainder);
            else player.inventory.addItemStackToInventoryOrDropIt(remainder);
        }
        if (finish && food != null) for (var effect : food.onConsumeEffects()) effect.apply(player);
        var cooldown = before.get(USE_COOLDOWN);
        if (cooldown != null) ItemCooldowns.of(player).addCooldown(before, cooldown.ticks());
    }
}
