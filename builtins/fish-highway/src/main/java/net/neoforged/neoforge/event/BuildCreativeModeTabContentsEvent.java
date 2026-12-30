package net.neoforged.neoforge.event;

import net.minecraft.ItemStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters;
import net.minecraft.world.item.CreativeModeTab.TabVisibility;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static net.minecraft.world.item.CreativeModeTab.TabVisibility.*;

/** Posted on the mod buses when a client's creative catalogue is built. */
public final class BuildCreativeModeTabContentsEvent extends Event implements IModBusEvent, CreativeModeTab.Output {
    private final CreativeModeTab tab;
    private final ResourceKey<CreativeModeTab> key;
    private final ItemDisplayParameters parameters;
    private final SequencedSet<ItemResource> parent, search;

    public BuildCreativeModeTabContentsEvent(CreativeModeTab tab, ResourceKey<CreativeModeTab> key,
            ItemDisplayParameters parameters, SequencedSet<ItemResource> parent, SequencedSet<ItemResource> search) {
        this.tab = tab;
        this.key = key;
        this.parameters = parameters;
        this.parent = parent;
        this.search = search;
    }

    public CreativeModeTab getTab() { return tab; }
    public ResourceKey<CreativeModeTab> getTabKey() { return key; }
    public ItemDisplayParameters getParameters() { return parameters; }
    public List<ItemStack> getParentEntries() { return parent.stream().map(ItemResource::toStack).toList(); }
    public List<ItemStack> getSearchEntries() { return search.stream().map(ItemResource::toStack).toList(); }

    private static ItemResource entry(ItemStack stack) {
        if (stack == null || stack.getCount() != 1 || stack.getItem() == null)
            throw new IllegalArgumentException("Creative entries must contain exactly one item");
        return ItemResource.of(stack);
    }

    private void edit(TabVisibility visibility, Consumer<SequencedSet<ItemResource>> operation) {
        Objects.requireNonNull(visibility);
        if (visibility != SEARCH_TAB_ONLY) operation.accept(parent);
        if (visibility != PARENT_TAB_ONLY) operation.accept(search);
    }

    @Override public void accept(ItemStack stack, TabVisibility visibility) {
        var value = entry(stack);
        edit(visibility, entries -> entries.add(value));
    }

    public void insertFirst(ItemStack stack, TabVisibility visibility) {
        var value = entry(stack);
        edit(visibility, entries -> entries.addFirst(value));
    }

    public void insertBefore(ItemStack anchor, ItemStack stack) { insertBefore(anchor, stack, PARENT_AND_SEARCH_TABS); }
    public void insertBefore(ItemStack anchor, ItemStack stack, TabVisibility visibility) {
        insert(anchor, stack, visibility, -1);
    }
    public void insertAfter(ItemStack anchor, ItemStack stack) { insertAfter(anchor, stack, PARENT_AND_SEARCH_TABS); }
    public void insertAfter(ItemStack anchor, ItemStack stack, TabVisibility visibility) {
        insert(anchor, stack, visibility, 1);
    }
    public void replace(ItemStack anchor, ItemStack stack) { replace(anchor, stack, PARENT_AND_SEARCH_TABS); }
    public void replace(ItemStack anchor, ItemStack stack, TabVisibility visibility) {
        insert(anchor, stack, visibility, 0);
    }

    // A stack can be in only one of the two lists. Never invent a missing anchor in the other.
    private void insert(ItemStack anchor, ItemStack stack, TabVisibility visibility, int position) {
        var old = entry(anchor);
        var value = entry(stack);
        if (old.equals(value)) return;
        edit(visibility, entries -> {
            if (!entries.contains(old)) return;
            entries.remove(value);
            var ordered = new ArrayList<>(entries);
            int index = ordered.indexOf(old);
            if (position == 0) ordered.set(index, value);
            else ordered.add(position < 0 ? index : index + 1, value);
            entries.clear();
            entries.addAll(ordered);
        });
    }

    public void remove(ItemStack stack) { remove(stack, PARENT_AND_SEARCH_TABS); }
    public void remove(ItemStack stack, TabVisibility visibility) {
        var value = entry(stack);
        edit(visibility, entries -> entries.remove(value));
    }
    public void removeIf(Predicate<? super ItemStack> predicate, TabVisibility visibility) {
        edit(visibility, entries -> entries.removeIf(value -> predicate.test(value.toStack())));
    }
}
