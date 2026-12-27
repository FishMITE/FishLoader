package net.minecraft.world.item.component;

import net.minecraft.*;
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
        var seen = new HashSet<UUID>();
        for (var entry : modifiers) if (!seen.add(entry.uuid()))
            throw new IllegalArgumentException("Duplicate equipment modifier " + entry.id());
    }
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
