import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Run with java docs/registry/NamespaceBridgeDemo.java.
 * The registry owns the keys. Only fish-legacy owns the bridge.
 */
public final class NamespaceBridgeDemo {
    // The demo only needs the two accessors of a validated ResourceId.
    record ResourceId(String namespace, String path) {}

    static final class LegacyNamespaces<T> {
        private final Function<T, ResourceId> keyOf;
        // Explicit legacy writes only. Registry entries are singletons.
        private final Map<T, String> overrides = new IdentityHashMap<>();

        LegacyNamespaces(Function<T, ResourceId> keyOf) {
            this.keyOf = keyOf;
        }

        synchronized String get(T entry) {
            if (overrides.containsKey(entry)) return overrides.get(entry);
            ResourceId key = keyOf.apply(entry);
            return key == null || "minecraft".equals(key.namespace()) ? "Minecraft" : key.namespace();
        }

        synchronized boolean hasNamespaceSet(T entry) {
            if (overrides.containsKey(entry)) return true;
            ResourceId key = keyOf.apply(entry);
            // Vanilla has always allowed one write. New mod entries already have an owner.
            return key != null && !"minecraft".equals(key.namespace());
        }

        synchronized void set(T entry, String namespace) {
            if (hasNamespaceSet(entry)) throw new IllegalStateException("Tried to set a locked field");
            overrides.put(entry, namespace);
        }
    }

    // Stand-in for ItemBlock.getBlock() in the existing ItemStackMixin.
    record BlockItem(Object block) {}

    static String stackNamespace(int slot, Object[] items, LegacyNamespaces<Object> blocks,
                                 LegacyNamespaces<Object> itemNames) {
        if (slot < 0 || slot >= items.length || items[slot] == null) return "Minecraft";
        Object item = items[slot];
        return item instanceof BlockItem bi ? blocks.get(bi.block()) : itemNames.get(item);
    }

    static void check(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(expected + " != " + actual);
    }

    static void expectLocked(Runnable write) {
        try {
            write.run();
        } catch (IllegalStateException expected) {
            return;
        }
        throw new AssertionError("Accepted a write to a locked namespace");
    }

    public static void main(String[] args) {
        var keys = new IdentityHashMap<Object, ResourceId>();
        var bridge = new LegacyNamespaces<Object>(keys::get);
        Object stone = new Object();
        keys.put(stone, new ResourceId("minecraft", "stone"));
        check("Minecraft", bridge.get(stone));
        check(false, bridge.hasNamespaceSet(stone));
        bridge.set(stone, "probe");
        check("probe", bridge.get(stone));
        check(true, bridge.hasNamespaceSet(stone));
        check(new ResourceId("minecraft", "stone"), keys.get(stone));
        expectLocked(() -> bridge.set(stone, "probe"));

        Object modern = new Object();
        keys.put(modern, new ResourceId("demo", "ore"));
        check("demo", bridge.get(modern));
        check(true, bridge.hasNamespaceSet(modern));
        expectLocked(() -> bridge.set(modern, "other"));

        // Distinct singletons can compare equal. A write to one must not leak to the other.
        record Entry(int value) {}
        var legacy = new Entry(1);
        var other = new Entry(1);
        check("Minecraft", bridge.get(legacy));
        bridge.set(legacy, "OldMod");
        check("OldMod", bridge.get(legacy));
        check("Minecraft", bridge.get(other));
        check(null, keys.get(legacy));
        // A verified migration binding can arrive after the old event.
        keys.put(legacy, new ResourceId("oldmod", "ore"));
        check("OldMod", bridge.get(legacy));
        check("oldmod", keys.get(legacy).namespace());
        expectLocked(() -> bridge.set(legacy, "Other"));
        var itemKeys = new IdentityHashMap<Object, ResourceId>();
        var itemNames = new LegacyNamespaces<Object>(itemKeys::get);
        var stoneItem = new BlockItem(stone);
        itemKeys.put(stoneItem, keys.get(stone));
        itemNames.set(stoneItem, "itemOverride");
        Object stick = new Object();
        itemNames.set(stick, "stickOwner");
        Object[] items = {null, stoneItem, stick};
        check("itemOverride", itemNames.get(stoneItem));
        check("probe", stackNamespace(1, items, bridge, itemNames));
        check("stickOwner", stackNamespace(2, items, bridge, itemNames));
        for (int slot : new int[]{-1, 0, items.length}) {
            check("Minecraft", stackNamespace(slot, items, bridge, itemNames));
        }
        System.out.println("Namespace bridge checks passed");
    }
}
