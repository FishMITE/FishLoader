package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.Packet;
import net.minecraft.network.codec.StreamCodec;
import java.io.IOException;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.ResourceStack;

/** Immutable inventory component. Empty slots are explicit, including trailing slots. */
public final class ItemContainerContents {
    public static final int MAX_SIZE = 256;
    public static final ItemContainerContents EMPTY = new ItemContainerContents(List.of());
    private static final ResourceStack<ItemResource> EMPTY_SLOT = new ResourceStack<>(ItemResource.EMPTY, 0);
    public static final Codec<ResourceStack<ItemResource>> SLOT_CODEC =
            RecordCodecBuilder.<ResourceStack<ItemResource>>create(b -> b.group(
                    ItemResource.CODEC.optionalFieldOf("item", ItemResource.EMPTY).forGetter(ResourceStack::resource),
                    Codec.intRange(0, Integer.MAX_VALUE).fieldOf("count").forGetter(ResourceStack::amount)
            ).apply(b, ResourceStack::new)).validate(slot -> slot.resource().isEmpty() == (slot.amount() == 0)
                    ? DataResult.success(slot) : DataResult.error(() -> "Inconsistent slot count"));
    public static final Codec<ItemContainerContents> CODEC = SLOT_CODEC.listOf(0, MAX_SIZE)
            .xmap(ItemContainerContents::new, contents -> contents.slots);

    private static final ScopedValue<Integer> DEPTH = ScopedValue.newInstance();
    private static int nextDepth() throws IOException {
        int next = DEPTH.orElse(0) + 1;
        if (next > 16) throw new IOException("Container nesting exceeds 16");
        return next;
    }
    public static final StreamCodec<StreamCodec.IO, ItemContainerContents> STREAM_CODEC = StreamCodec.ofChecked((io, contents) ->
            ScopedValue.where(DEPTH, nextDepth()).call(() -> {
                io.output().writeShort(contents.getSlots());
                for (var slot : contents.slots) {
                    io.output().writeInt(slot.amount());
                    if (slot.amount() > 0) Packet.writeItemStack(slot.resource().toStack(), io.output());
                }
                return null;
            }), io -> ScopedValue.where(DEPTH, nextDepth()).call(() -> {
                int count = io.input().readUnsignedShort();
                if (count > MAX_SIZE) throw new IOException("Too many slots");
                var slots = new ArrayList<ResourceStack<ItemResource>>(count);
                for (int i = 0; i < count; i++) {
                    int amount = io.input().readInt();
                    if (amount < 0) throw new IOException("Negative slot count");
                    if (amount == 0) slots.add(EMPTY_SLOT);
                    else {
                        var item = ItemResource.of(Packet.readItemStack(io.input()));
                        if (item.isEmpty()) throw new IOException("Missing slot item");
                        slots.add(new ResourceStack<>(item, amount));
                    }
                }
                return new ItemContainerContents(slots);
            }));

    private final List<ResourceStack<ItemResource>> slots;

    private ItemContainerContents(List<ResourceStack<ItemResource>> slots) {
        if (slots.size() > MAX_SIZE) throw new IllegalArgumentException("Container exceeds 256 slots");
        this.slots = List.copyOf(slots);
    }

    public static ItemContainerContents fromItems(List<ItemStack> items) {
        var result = new ArrayList<ResourceStack<ItemResource>>(items.size());
        for (var stack : items) {
            var item = ItemResource.of(stack);
            result.add(item.isEmpty() ? EMPTY_SLOT : new ResourceStack<>(item, stack.stackSize));
        }
        return new ItemContainerContents(result);
    }

    public int getSlots() { return slots.size(); }
    public ResourceStack<ItemResource> getSlot(int index) { return slots.get(index); }
    public ItemStack copyStackInSlot(int index) {
        var slot = slots.get(index);
        return slot.resource().toStack(slot.amount());
    }

    public ItemContainerContents withSlot(int index, ItemResource resource, int amount) {
        Objects.checkIndex(index, MAX_SIZE);
        if (amount < 0 || amount > 0 && resource.isEmpty()) throw new IllegalArgumentException("Invalid stack");
        var result = new ArrayList<>(slots);
        while (result.size() <= index) result.add(EMPTY_SLOT);
        result.set(index, amount == 0 ? EMPTY_SLOT : new ResourceStack<>(resource, amount));
        return new ItemContainerContents(result);
    }

    public boolean equals(Object other) {
        return other instanceof ItemContainerContents contents && slots.equals(contents.slots);
    }

    public int hashCode() { return slots.hashCode(); }
}
