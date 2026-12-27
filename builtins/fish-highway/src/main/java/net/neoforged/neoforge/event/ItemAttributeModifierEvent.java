package net.neoforged.neoforge.event;

import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemAttributeModifiers.Entry;

public final class ItemAttributeModifierEvent extends net.neoforged.bus.api.Event {
    private final ItemStack stack;
    private final ItemAttributeModifiers defaults;
    private final List<Entry> entries;
    public ItemAttributeModifierEvent(ItemStack stack, ItemAttributeModifiers defaults) {
        this.stack = stack;
        this.defaults = defaults;
        entries = new ArrayList<>(defaults.modifiers());
    }
    public ItemStack getItemStack() { return stack; }
    public ItemAttributeModifiers getDefaultModifiers() { return defaults; }
    public List<Entry> getModifiers() { return List.copyOf(entries); }
    public boolean addModifier(Entry entry) {
        if (entries.stream().anyMatch(e -> matches(e, entry))) return false;
        return entries.add(entry);
    }
    private boolean matches(Entry a, Entry b) {
        return a.attribute().value() == b.attribute().value() && a.slot() == b.slot() && a.id().equals(b.id());
    }
    public boolean removeModifier(Holder<Attribute> key, Identifier id) {
        return entries.removeIf(e -> e.attribute().value() == key.value() && e.id().equals(id));
    }
    public void replaceModifier(Entry entry) {
        entries.removeIf(e -> matches(e, entry));
        entries.add(entry);
    }
    public void clearModifiers() { entries.clear(); }
    public ItemAttributeModifiers build() { return entries.equals(defaults.modifiers()) ? defaults : new ItemAttributeModifiers(entries); }
}
