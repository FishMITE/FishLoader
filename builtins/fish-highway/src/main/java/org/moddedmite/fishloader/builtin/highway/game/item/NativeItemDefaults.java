package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.*;
import net.minecraft.Item;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** R196 field and subtype defaults, kept separate from the mod event and the pending holder values. */
public final class NativeItemDefaults {
    private NativeItemDefaults() {}

    private static final Map<Item, Set<DataComponentType<?>>> declaredTypes = new IdentityHashMap<>();

    public static void declareDelayed(Item item, Set<DataComponentType<?>> types) {
        declaredTypes.put(item, Set.copyOf(types));
    }
    private static final Set<Item> fireResistant = Collections.newSetFromMap(new IdentityHashMap<>());
    public static void fireResistant(Item item) { fireResistant.add(item); }
    private static DataComponentInitializers.PendingComponents<?> baseline;

    private static volatile Map<Item, DataComponentMap> nativeValues = Map.of();

    private static volatile Map<Item, Set<DataComponentType<?>>> declarations = Map.of();

    public static boolean inheritsVariant(Item item, DataComponentType<?> type) {
        return !declarations.getOrDefault(item, Set.of()).contains(type);
    }

    public interface Variant {
        DataComponentMap highway$nativeDefaults();
    }

    public static DataComponentMap nativeValues(net.minecraft.ItemStack stack) {
        return ((Variant)(Object)stack).highway$nativeDefaults();
    }

    public static DataComponentMap nativeValues(Item item) {
        return nativeValues.getOrDefault(item, DataComponentMap.EMPTY);
    }
    public static DataComponentMap resolve(Item item, DataComponentMap original) {
        var holder = item.builtInRegistryHolder();
        return holder != null && holder.areComponentsBound() ? holder.components() : original;
    }

    public static void initialize(HolderLookup.Provider lookup) {
        var nativeMap = new IdentityHashMap<Item, DataComponentMap>();
        for (Item item : ITEM) {
            var base = DataComponents.defaults(item, DataComponentMap.EMPTY);
            nativeMap.put(item, base);
            var types = new HashSet<>(declaredTypes.getOrDefault(item, Set.of()));
            types.addAll(item.getComponents().keySet());
            declaredTypes.put(item, Set.copyOf(types));
        }
        nativeValues = nativeMap;
        net.neoforged.neoforge.internal.DataComponentModifiers.init();
        baseline = prepare(lookup);
        baseline.apply();
    }

    public static DataComponentInitializers.PendingComponents<?> prepare(HolderLookup.Provider lookup) {
        return DATA_COMPONENT_INITIALIZERS.build(lookup).stream()
                .filter(batch -> batch.key().equals(Registries.ITEM)).findFirst().orElseThrow();
    }

    public static void restoreDefaults() {
        if (baseline != null) baseline.apply();
    }

    public static Set<DataComponentType<?>> trackWrites(Item item, HolderLookup.Provider lookup, DataComponentMap.Builder builder) {
        var writes = new HashSet<>(declaredTypes.getOrDefault(item, Set.of()));
        builder.onWrite(writes::add);
        if (fireResistant.contains(item) && lookup.lookup(Registries.DAMAGE_TYPE).isPresent()) {
            var types = lookup.getOrThrow(net.minecraft.tags.DamageTypeTags.IS_FIRE);
            builder.set(DataComponents.DAMAGE_RESISTANT, new net.minecraft.world.item.component.DamageResistant(types));
        }
        return writes;
    }

    public static void publishDeclarations(Map<Item, Set<DataComponentType<?>>> types) {
        declarations = types;
    }
}
