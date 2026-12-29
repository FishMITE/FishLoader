package net.minecraft.world.item.component;

import net.minecraft.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.codec.*;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.registries.BuiltInRegistries;

public record ItemAttributeModifiers(List<Entry> modifiers) {
    public static final ItemAttributeModifiers EMPTY = new ItemAttributeModifiers(List.of());
    public enum Operation { ADD_VALUE, ADD_MULTIPLIED_BASE, ADD_MULTIPLIED_TOTAL }
    public record Entry(Holder<Attribute> attribute, Identifier id, double amount, Operation operation, EquipmentSlot slot) {
        public Entry {
            Objects.requireNonNull(id);
            Objects.requireNonNull(slot);
            Objects.requireNonNull(operation);
            if (!Double.isFinite(amount) || BuiltInRegistries.ATTRIBUTE.getKey(attribute.value()) == null)
                throw new IllegalArgumentException("Invalid modifier " + id);
        }
        private UUID uuid() {
            String key = "fish/equipment|" + BuiltInRegistries.ATTRIBUTE.getKey(attribute.value()) + "|" + id + "|" + slot;
            return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        }
        public AttributeModifier create() {
            return new AttributeModifier(uuid(),
                    id.toString(), amount, operation.ordinal()).setSaved(false);
        }
    }
    public ItemAttributeModifiers {
        modifiers = List.copyOf(modifiers);
        if (modifiers.size() > 256) throw new IllegalArgumentException("Too many equipment modifiers");
        var seen = new HashSet<UUID>();
        for (var entry : modifiers) if (!seen.add(entry.uuid()))
            throw new IllegalArgumentException("Duplicate equipment modifier " + entry.id());
    }
    private static Identifier key(Entry entry) {
        return BuiltInRegistries.ATTRIBUTE.getKey(entry.attribute.value());
    }

    private static Holder<Attribute> resolve(Identifier id) {
        var registry = BuiltInRegistries.ATTRIBUTE;
        return registry.getHolder(id).orElseThrow(() -> new IllegalArgumentException("Unknown attribute " + id));
    }

    private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(ItemAttributeModifiers::key),
            Identifier.CODEC.fieldOf("id").forGetter(Entry::id),
            Codec.DOUBLE.fieldOf("amount").forGetter(Entry::amount),
            Codec.STRING.xmap((String s) -> Operation.valueOf(s.toUpperCase(java.util.Locale.ROOT)),
                    op -> op.name().toLowerCase(java.util.Locale.ROOT)).fieldOf("operation").forGetter(Entry::operation),
            Codec.STRING.xmap((String s) -> EquipmentSlot.valueOf(s.toUpperCase(java.util.Locale.ROOT)),
                    slot -> slot.name().toLowerCase(java.util.Locale.ROOT)).fieldOf("slot").forGetter(Entry::slot)
    ).apply(i, (type, id, amount, operation, slot) -> new Entry(resolve(type), id, amount, operation, slot)));

    private static final StreamCodec<StreamCodec.IO, Entry> ENTRY_STREAM = StreamCodec.of((io, entry) -> {
        Identifier.STREAM_CODEC.encode(io, key(entry));
        Identifier.STREAM_CODEC.encode(io, entry.id);
        io.output().writeDouble(entry.amount);
        io.output().writeByte(entry.operation.ordinal());
        io.output().writeByte(entry.slot.ordinal());
    }, io -> new Entry(resolve(Identifier.STREAM_CODEC.decode(io)), Identifier.STREAM_CODEC.decode(io),
            io.input().readDouble(), Operation.values()[io.input().readUnsignedByte()],
            EquipmentSlot.values()[io.input().readUnsignedByte()]));

    public static final Codec<ItemAttributeModifiers> CODEC = ENTRY_CODEC.listOf(0, 256)
            .xmap(ItemAttributeModifiers::new, ItemAttributeModifiers::modifiers);
    public static final StreamCodec<StreamCodec.IO, ItemAttributeModifiers> STREAM_CODEC =
            ByteBufCodecs.list(ENTRY_STREAM, 256).map(ItemAttributeModifiers::new, ItemAttributeModifiers::modifiers);

    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private final List<Entry> entries = new ArrayList<>();
        public Builder add(Holder<Attribute> attribute, Identifier id, double amount, Operation operation, EquipmentSlot slot) {
            entries.add(new Entry(attribute, id, amount, operation, slot));
            return this;
        }
        public ItemAttributeModifiers build() { return new ItemAttributeModifiers(entries); }
    }
}
