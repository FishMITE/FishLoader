package net.neoforged.neoforge.transfer.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.core.Holder;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.neoforged.neoforge.transfer.resource.DataComponentHolderResource;

/** Immutable R196 stack identity. Only the transfer amount carries quantity. */
public final class ItemResource implements DataComponentHolderResource<Item> {
    public static final ItemResource EMPTY = new ItemResource(null);
    public static final Codec<ItemResource> CODEC = Codec.PASSTHROUGH.<ItemResource>comapFlatMap(input -> {
        try {
            if (!(input.convert(NbtOps.INSTANCE).getValue() instanceof NBTTagCompound tag))
                return DataResult.error(() -> "Expected item compound");
            if (tag.hasNoTags()) return DataResult.error(() -> "Empty item");
            var result = of(ItemStack.loadItemStackFromNBT(tag));
            return result.isEmpty() ? DataResult.error(() -> "Invalid stack") : DataResult.success(result);
        } catch (RuntimeException ex) {
            return DataResult.error(() -> "Cannot decode item: " + ex.getMessage());
        }
    }, resource -> new Dynamic<>(NbtOps.INSTANCE, resource.isEmpty()
            ? new NBTTagCompound() : resource.toStack().writeToNBT(new NBTTagCompound())))
            .validate(r -> r.isEmpty() ? DataResult.error(() -> "Empty item") : DataResult.success(r));
    public static final Codec<ItemResource> OPTIONAL_CODEC = CODEC.optionalFieldOf("stack", EMPTY).codec();

    public static final StreamCodec<RegistryFriendlyByteBuf,ItemResource> OPTIONAL_STREAM_CODEC = StreamCodec.ofChecked(
            (buf, value) -> net.minecraft.Packet.writeItemStack(value.toStack(), buf.output()),
            buf -> of(net.minecraft.Packet.readItemStack(buf.input())));
    public static final StreamCodec<RegistryFriendlyByteBuf,ItemResource> STREAM_CODEC = StreamCodec.ofChecked((buf, value) -> {
        if (value.isEmpty()) throw new IOException("Empty ItemResource");
        OPTIONAL_STREAM_CODEC.encode(buf, value);
    }, buf -> {
        var value = OPTIONAL_STREAM_CODEC.decode(buf);
        if (value.isEmpty()) throw new IOException("Empty ItemResource");
        return value;
    });

    private final ItemStack stack;

    private ItemResource(ItemStack owned) {
        stack = owned;
        if (owned != null) {
            owned.stackSize = 1;
            // R196 includes the enclosing field name in NBT equality. Saving renames it to "tag".
            if (owned.stackTagCompound != null) owned.stackTagCompound.setName("tag");
        }
    }

    public static ItemResource of(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 ? EMPTY : new ItemResource(stack.copy());
    }

    public static ItemResource of(Item item) { return new ItemResource(new ItemStack(item)); }
    public static ItemResource of(Holder<Item> item) { return of(item.value()); }
    public static ItemResource of(Item item, DataComponentPatch patch) { return of(item).withMergedPatch(patch); }
    public static ItemResource of(Holder<Item> item, DataComponentPatch patch) { return of(item.value(), patch); }

    public boolean isEmpty() { return stack == null; }
    public Item value() { return getItem(); }
    public Item getItem() { return isEmpty() ? null : stack.getItem(); }
    public Holder<Item> typeHolder() { return BuiltInRegistries.ITEM.wrapAsHolder(Objects.requireNonNull(getItem())); }
    public boolean is(Item item) { return !isEmpty() && item == getItem(); }
    public int getMaxStackSize() { return isEmpty() ? 0 : stack.getMaxStackSize(); }
    public boolean test(Predicate<ItemStack> predicate) { return predicate.test(toStack()); }
    public ItemStack toStack() { return toStack(1); }

    /** R196 uses null for an empty slot. */
    public ItemStack toStack(int count) {
        if (isEmpty() || count <= 0) return null;
        var result = stack.copy();
        result.stackSize = count;
        return result;
    }

    private static MutableDataComponentHolder components(ItemStack stack) {
        return (MutableDataComponentHolder) (Object) stack;
    }

    public DataComponentMap getComponents() {
        return isEmpty() ? DataComponentMap.EMPTY :
                DataComponentMap.builder().addAll(components(stack).getComponents()).build();
    }

    public DataComponentPatch getComponentsPatch() {
        return isEmpty() ? DataComponentPatch.EMPTY : components(stack).getComponentsPatch();
    }

    public boolean isComponentsPatchEmpty() { return getComponentsPatch().isEmpty(); }

    public ItemResource withMergedPatch(DataComponentPatch patch) {
        if (isEmpty() || patch.isEmpty()) return this;
        var copy = toStack();
        components(copy).applyComponents(patch);
        return new ItemResource(copy);
    }

    public <D> ItemResource with(DataComponentType<D> type, D data) {
        if (isEmpty()) return this;
        var copy = toStack();
        if (data == null) components(copy).remove(type);
        else components(copy).set(type, data);
        return new ItemResource(copy);
    }

    public <D> ItemResource with(Supplier<? extends DataComponentType<D>> type, D data) {
        return with(type.get(), data);
    }

    public ItemResource without(DataComponentType<?> type) { return with(type, null); }
    public ItemResource without(Supplier<? extends DataComponentType<?>> type) { return without(type.get()); }

    public boolean matches(ItemStack other) {
        if (other == null || other.stackSize <= 0) return isEmpty();
        return !isEmpty() && stack.itemID == other.itemID && stack.getItemSubtype() == other.getItemSubtype()
                && stack.getItemDamage() == other.getItemDamage() && stack.getQuality() == other.getQuality()
                && stack.isArtifact() == other.isArtifact()
                && sameTag(other.stackTagCompound)
                && getComponentsPatch().equals(components(other).getComponentsPatch());
    }

    private boolean sameTag(NBTTagCompound tag) {
        if (tag == null || stack.stackTagCompound == null) return tag == stack.stackTagCompound;
        return stack.stackTagCompound.equals("tag".equals(tag.getName()) ? tag : tag.copy().setName("tag"));
    }

    public boolean equals(Object other) {
        return this == other || other instanceof ItemResource r && matches(r.stack);
    }

    public int hashCode() {
        return isEmpty() ? 0 : Objects.hash(stack.itemID, stack.getItemSubtype(), stack.getItemDamage(),
                stack.getQuality(), stack.isArtifact(), stack.stackTagCompound, getComponentsPatch());
    }
}
