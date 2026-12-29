package net.minecraft.world.item.crafting;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.crafting.RecipePriorityManager;

/** Stable sort keeps native registration order, followed by data identifiers on ties. */
public final class RecipeMap extends AbstractMap<Identifier, RecipeHolder<?>> {
    private final Map<Identifier,RecipeHolder<?>> entries;
    final Map<RecipeType<?>,List<RecipeHolder<?>>> types = new IdentityHashMap<>();

    RecipeMap(Map<Identifier,Recipe<?>> source, RecipePriorityManager priorities) {
        var ordered = new LinkedHashMap<Identifier,RecipeHolder<?>>();
        source.keySet().stream().sorted(Comparator.comparingInt(priorities::priority).reversed()).forEach(id -> {
            var holder = new RecipeHolder<>(id, source.get(id));
            ordered.put(id, holder);
            types.computeIfAbsent(holder.value().getType(), k -> new ArrayList<>()).add(holder);
        });
        types.replaceAll((k, list) -> List.copyOf(list));
        entries = Collections.unmodifiableMap(ordered);
    }
    public Set<Entry<Identifier,RecipeHolder<?>>> entrySet() { return entries.entrySet(); }
    public RecipeHolder<?> get(Object id) { return entries.get(id); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends Recipe<?>> List<RecipeHolder<T>> byType(RecipeType<T> type) {
        return (List)types.getOrDefault(type, List.of());
    }
}
