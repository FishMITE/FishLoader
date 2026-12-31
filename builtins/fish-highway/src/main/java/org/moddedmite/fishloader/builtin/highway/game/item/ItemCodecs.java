package org.moddedmite.fishloader.builtin.highway.game.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.Item;
import net.minecraft.Items;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Static initializers and validation for the transformed R196 Item and ItemStack classes. */
public final class ItemCodecs {
    private ItemCodecs() {}

    // Item may initialize before Block. Bootstrapping the registries here would construct
    // block items via BlockState.AIR before R196 has allocated Item.itemsList.
    public static final Codec<Holder<Item>> CODEC = Codec.lazyInitialized(() -> BuiltInRegistries.ITEM.holderByNameCodec())
        .validate(item -> item.is(Items.AIR.builtInRegistryHolder()) ? DataResult.error(() -> "Item must not be minecraft:air") : DataResult.success(item));
    public static final StreamCodec<RegistryFriendlyByteBuf, Holder<Item>> STREAM_CODEC = ByteBufCodecs.holderRegistry(Registries.ITEM);
    public static final Codec<Holder<Item>> CODEC_WITH_BOUND_COMPONENTS = CODEC.validate(
        item -> !item.areComponentsBound()
            ? DataResult.error(() -> "Item " + item.getRegisteredName() + " does not have components yet")
            : DataResult.success(item)
    );

    public static DataResult<ItemStack> validateStrict(ItemStack stack) {
        var components = stack.getComponents();
        if (components.has(DataComponents.MAX_DAMAGE) && components.getOrDefault(DataComponents.MAX_STACK_SIZE, 1) > 1)
            return DataResult.error(() -> "Item cannot be both damageable and stackable");
        var contents = components.get(DataComponents.CONTAINER);
        if (contents != null) {
            for (int i = 0; i < contents.getSlots(); i++) {
                var slot = contents.getSlot(i);
                if (!slot.resource().isEmpty() && slot.amount() > slot.resource().getMaxStackSize())
                    return DataResult.error(() -> "Item stack with count of " + slot.amount()
                            + " was larger than maximum: " + slot.resource().getMaxStackSize());
            }
        }
        if (stack.getCount() > stack.getMaxStackSize())
            return DataResult.error(() -> "Item stack with stack size of " + stack.getCount()
                    + " was larger than maximum: " + stack.getMaxStackSize());
        if (stack.isItemStackDamageable() && stack.getItemDamage() >= stack.getMaxDamage())
            return DataResult.error(() -> "Item stack damage " + stack.getItemDamage()
                    + " was equal to or greater than maximum: " + stack.getMaxDamage());
        return DataResult.success(stack);
    }
}
