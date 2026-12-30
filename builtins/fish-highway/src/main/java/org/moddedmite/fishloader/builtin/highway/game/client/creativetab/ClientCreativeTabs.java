package org.moddedmite.fishloader.builtin.highway.game.client.creativetab;

import org.moddedmite.fishloader.builtin.highway.game.registry.RegistrationDiagnostics;

import net.minecraft.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.moddedmite.fishloader.builtin.highway.game.mixin.CreativeTabsAccessor;

import java.util.*;
import java.util.function.Supplier;

import static net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB;

/** One client catalogue per world/resource generation. Never hand mutable cached stacks to a slot. */
public final class ClientCreativeTabs {
    private static List<Integer> order;
    private static ClientCreativeTabs cached;

    private final Map<Integer, List<ItemResource>> contents = new HashMap<>();
    private final Map<ItemResource, CreativeTabs> categories = new HashMap<>();
    private final Map<Integer, ItemStack> icons = new HashMap<>();
    private final List<ItemResource> search;
    private final int[] visible;

    private static volatile long tagGeneration;
    public static long tagGeneration() { return tagGeneration; }

    public static void install() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived.class, event -> {
                    invalidate();
                    tagGeneration++;
                });
        order = CreativeTabOrder.sort(CREATIVE_MODE_TAB);
        int start = CreativeTabs.tabInventory.getTabIndex() + 1;
        if (CreativeTabs.creativeTabArray.length != start)
            throw new IllegalStateException("Unexpected creative tab array length " + CreativeTabs.creativeTabArray.length);
        if (start == CREATIVE_MODE_TAB.size()) return;
        // R196 writes each constructor's instance into this array, so grow once before construction.
        CreativeTabsAccessor.highway$setTabs(Arrays.copyOf(CreativeTabs.creativeTabArray, CREATIVE_MODE_TAB.size()));
        var owners = RegistrationDiagnostics.owners(CREATIVE_MODE_TAB);
        for (int id = start; id < CREATIVE_MODE_TAB.size(); id++) {
            var tab = CREATIVE_MODE_TAB.byIdOrThrow(id);
            var name = CREATIVE_MODE_TAB.getKey(tab);
            new ExtraTab(id, tab, owners.getOrDefault(name.toString(), name.getNamespace()));
        }
    }

    private static final class ExtraTab extends CreativeTabs {
        final CreativeModeTab definition;
        final String owner;
        ExtraTab(int slot, CreativeModeTab tab, String modId) {
            super(slot, CREATIVE_MODE_TAB.getKey(tab).toString());
            definition = tab;
            owner = Loader.getInstance().getModContainer(modId).map(mod -> mod.getMetadata().getName()).orElse(modId);
        }
        @Override public String getTranslatedTabLabel() { return definition.getDisplayName(); }
        @Override public Item getTabIconItem() { return definition.getIconItem().getItem(); }
        @Override public int getTabIconItemIndex() { return getTabIconItem().itemID; }
    }

    public static void invalidate() { cached = null; }

    public static ClientCreativeTabs current() {
        if (cached == null) cached = new ClientCreativeTabs();
        return cached;
    }

    private ClientCreativeTabs() {
        var parameters = new CreativeModeTab.ItemDisplayParameters(HolderLookup.Provider.builtins());
        var index = new SearchIndex();
        for (int id : order) {
            var nativeTab = CreativeTabs.creativeTabArray[id];
            var tab = CREATIVE_MODE_TAB.byIdOrThrow(id);
            var key = CREATIVE_MODE_TAB.getResourceKeyOrThrow(tab);
            try {
                var stacks = new ArrayList<ItemStack>();
                nativeTab.displayAllReleventItems(stacks);
                var parent = new LinkedHashSet<ItemResource>();
                for (var stack : stacks) {
                    var entry = ItemResource.of(stack);
                    if (!entry.isEmpty()) parent.add(entry);
                }
                var entries = index.forTab(id, parent);
                Supplier<BuildCreativeModeTabContentsEvent> factory = () ->
                        new BuildCreativeModeTabContentsEvent(tab, key, parameters, parent, entries);
                tab.displayItems(parameters, factory.get());
                ModEvents.broadcast(factory);
                if (!parent.isEmpty()) {
                    contents.put(id, List.copyOf(parent));
                    icons.put(id, tab.getIconItem());
                    for (var value : parent) categories.putIfAbsent(value, nativeTab);
                }
            } catch (RuntimeException ex) {
                throw new IllegalStateException("Building creative tab " + key.identifier(), ex);
            }
        }
        search = index.merge();
        visible = order.stream().filter(contents::containsKey).mapToInt(Integer::intValue).toArray();
    }

    private static final class SearchIndex {
        private static final int BOOK = -1;
        private final Map<ItemResource, Integer> original = new LinkedHashMap<>();
        private final Map<Integer, LinkedHashSet<ItemResource>> byTab = new HashMap<>();

        SearchIndex() {
            // R196 exposes additional variants via tabAllSearch, including every enchantment level.
            var stacks = new ArrayList<ItemStack>();
            for (Item item : Item.itemsList) {
                if (item == null) continue;
                var tab = item.getCreativeTab();
                if (tab == null) continue;
                stacks.clear();
                item.getSubItems(item.itemID, CreativeTabs.tabAllSearch, stacks);
                var entries = byTab.computeIfAbsent(tab.getTabIndex(), ignored -> new LinkedHashSet<>());
                for (var stack : stacks) {
                    var value = ItemResource.of(stack);
                    if (value.isEmpty()) continue;
                    entries.add(value);
                    original.putIfAbsent(value, tab.getTabIndex());
                }
            }
            stacks.clear();
            for (var enchantment : Enchantment.enchantmentsList)
                if (enchantment != null) Item.enchantedBook.func_92113_a(enchantment, stacks);
            for (var stack : stacks) {
                var value = ItemResource.of(stack);
                if (!value.isEmpty()) original.putIfAbsent(value, BOOK);
            }
        }

        SequencedSet<ItemResource> forTab(int id, Set<ItemResource> parent) {
            var entries = byTab.computeIfAbsent(id, ignored -> new LinkedHashSet<>());
            for (var value : parent)
                if (value.is(Item.enchantedBook) && original.replace(value, BOOK, id)) entries.add(value);
            return entries;
        }

        List<ItemResource> merge() {
            // Interleave each edited list at its original anchors. Untouched items keep native ID order.
            var result = new LinkedHashSet<ItemResource>();
            original.forEach((anchor, id) -> {
                if (id == BOOK) {
                    result.add(anchor);
                    return;
                }
                var entries = byTab.get(id);
                if (!entries.contains(anchor)) return;
                ItemResource next;
                do {
                    next = entries.removeFirst();
                    result.add(next);
                } while (!next.equals(anchor));
            });
            for (int id : order) result.addAll(byTab.get(id));
            return List.copyOf(result);
        }
    }

    public CreativeTabStrip strip(double offset) { return new CreativeTabStrip(visible, offset); }

    public int restore(int index) {
        if (contents.containsKey(index) || index == CreativeTabs.tabInventory.getTabIndex()
                || index == CreativeTabs.tabAllSearch.getTabIndex()) return index;
        return visible.length == 0 ? CreativeTabs.tabAllSearch.getTabIndex() : visible[0];
    }

    public ItemStack icon(int index) { return icons.get(index); }

    public String tooltip(CreativeTabs tab) {
        String title = I18n.getString(tab.getTranslatedTabLabel());
        return tab instanceof ExtraTab extra ? title + " §7(" + extra.owner + ")" : title;
    }

    public CreativeTabs category(ItemStack stack) { return categories.get(ItemResource.of(stack)); }

    public void populate(CreativeTabs tab, List<ItemStack> destination) {
        for (var entry : contents.getOrDefault(tab.getTabIndex(), List.of())) destination.add(entry.toStack());
    }

    public void populateSearch(List<ItemStack> destination) {
        for (var entry : search) destination.add(entry.toStack());
    }
}
