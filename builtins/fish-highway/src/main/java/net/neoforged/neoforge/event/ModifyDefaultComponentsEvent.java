package net.neoforged.neoforge.event;

import java.util.*;
import net.minecraft.Item;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.api.event.ModEvents;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Collect direct rules first, then evaluate predicates against the evolving defaults. */
public final class ModifyDefaultComponentsEvent extends Event implements IModBusEvent {
    @FunctionalInterface public interface Initializer {
        void run(DataComponentMap.Builder components, HolderLookup.Provider context, Item item);
        default Initializer andThen(Initializer next) {
            return (b, c, i) -> { run(b, c, i); next.run(b, c, i); };
        }
    }
    @FunctionalInterface public interface ItemWithComponentsPredicate {
        boolean test(Item item, DataComponentMap components);
    }

    private record Rule(String owner, ItemWithComponentsPredicate predicate, Initializer patch) {}
    private static final class Rules {
        final Map<Item, List<Rule>> direct = new IdentityHashMap<>();
        final List<Rule> matching = new ArrayList<>();
        boolean closed;
    }
    private final Rules rules;
    private final String owner;
    private ModifyDefaultComponentsEvent(Rules rules, String owner) {
        this.rules = rules;
        this.owner = owner;
    }
    private Rule rule(ItemWithComponentsPredicate predicate, Initializer patch) {
        if (rules.closed) throw new IllegalStateException("Default components already bound");
        return new Rule(owner, Objects.requireNonNull(predicate), Objects.requireNonNull(patch));
    }
    public void modify(Item item, Initializer patch) {
        if (ITEM.getKey(item) == null) throw new IllegalArgumentException("Unregistered item " + item);
        var rule = rule((i, c) -> true, patch);
        rules.direct.computeIfAbsent(item, i -> new ArrayList<>()).add(rule);
    }
    public void modifyMatching(ItemWithComponentsPredicate predicate, Initializer patch) {
        rules.matching.add(rule(predicate, patch));
    }

    private static volatile Map<Item, DataComponentMap> bound;
    private static Rules modifiers;
    private static Map<Item, DataComponentMap> baseValues;
    private static Map<Item, Set<DataComponentType<?>>> declaredTypes;
    private static final Set<Item> fireResistant = Collections.newSetFromMap(new IdentityHashMap<>());
    public static void fireResistant(Item item) { fireResistant.add(item); }
    private static Runnable restore;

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
        var map = bound;
        return map == null ? original : map.getOrDefault(item, original);
    }
    public static DataComponentMap defaultsFor(Item item) {
        var map = bound;
        if (map != null && map.containsKey(item)) return map.get(item);
        return Objects.requireNonNullElse(item.getComponents(), DataComponentMap.EMPTY);
    }

    public static void bind(HolderLookup.Provider lookup) {
        if (bound != null) throw new IllegalStateException("Defaults already bound");
        var defaults = new IdentityHashMap<Item, DataComponentMap>();
        var nativeMap = new IdentityHashMap<Item, DataComponentMap>();
        var declared = new IdentityHashMap<Item, Set<DataComponentType<?>>>();
        for (Item item : ITEM) {
            var base = DataComponents.defaults(item, DataComponentMap.EMPTY);
            nativeMap.put(item, base);
            var values = item.getComponents();
            declared.put(item, Set.copyOf(values.keySet()));
            defaults.put(item, DataComponentMap.builder().addAll(base).addAll(values).build());
        }
        declarations = declared;
        nativeValues = nativeMap;
        bound = defaults;
        var rules = new Rules();
        try {
            ModEvents.broadcastWithOwner(id -> new ModifyDefaultComponentsEvent(rules, id));
        } finally {
            rules.closed = true;
        }
        modifiers = rules;
        baseValues = defaults;
        declaredTypes = declared;
        restore = prepare(lookup, null);
        restore.run();
    }

    public static void restoreDefaults() {
        if (restore != null) restore.run();
    }

    /** Re-evaluate the registered rules against this reload's registry view, starting from the original declarations. */
    public static Runnable prepare(HolderLookup.Provider lookup, net.minecraft.core.component.DataComponentInitializers pending) {
        if (modifiers == null) return () -> {};
        var rules = modifiers;
        var result = new IdentityHashMap<Item, DataComponentMap>();
        var overrides = new IdentityHashMap<Item, Set<DataComponentType<?>>>();
        for (Item item : ITEM) {
            var current = baseValues.get(item);
            var writes = new HashSet<>(declaredTypes.get(item));
            if (fireResistant.contains(item) && lookup.lookup(net.minecraft.core.registries.Registries.DAMAGE_TYPE).isPresent()) {
                var types = lookup.getOrThrow(net.minecraft.tags.DamageTypeTags.IS_FIRE);
                current = DataComponentMap.builder().addAll(current).set(DataComponents.DAMAGE_RESISTANT,
                        new net.minecraft.world.item.component.DamageResistant(types)).build();
                writes.add(DataComponents.DAMAGE_RESISTANT);
            }
            for (var group : List.of(rules.direct.getOrDefault(item, List.of()), rules.matching)) {
                for (Rule rule : group) {
                    try {
                        if (!rule.predicate.test(item, current)) continue;
                        var builder = DataComponentMap.builder().addAll(current).onWrite(writes::add);
                        rule.patch.run(builder, lookup, item);
                        current = builder.build();
                        for (var type : current.keySet())
                            if (DATA_COMPONENT_TYPE.getKey(type) == null)
                                throw new IllegalArgumentException("Unregistered component " + type);
                    } catch (RuntimeException failure) {
                        throw new IllegalStateException(rule.owner + " modifying " + ITEM.getKey(item)
                                + " via " + rule.patch, failure);
                    }
                }
            }
            try {
                DataComponents.validate(item, current);
            } catch (RuntimeException ex) {
                throw new IllegalStateException("Invalid defaults for " + ITEM.getKey(item), ex);
            }
            overrides.put(item, Set.copyOf(writes));
            result.put(item, current);
        }
        if (pending != null) ITEM.listElements().forEach(holder -> pending.add(holder.key(),
                (builder, context, key) -> builder.addAll(result.get(holder.value()))));
        return () -> {
            declarations = overrides;
            bound = result;
            if (pending == null) ITEM.listElements().forEach(holder -> holder.bindComponents(result.get(holder.value())));
        };
    }
}
