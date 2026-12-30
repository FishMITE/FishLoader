package net.neoforged.neoforge.common.crafting;

import java.io.IOException;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Priorities belong to the same immutable generation as the recipes they order. */
public record RecipePriorityManager(Map<Identifier,Integer> getRecipePriorities) {
    public static final Identifier FILE = Identifier.parse("neoforge:recipe_priorities.json");

    public RecipePriorityManager {
        getRecipePriorities = Collections.unmodifiableMap(new TreeMap<>(getRecipePriorities));
    }

    public static RecipePriorityManager load(ResourceManager resources) throws IOException {
        var values = new TreeMap<Identifier,Integer>();
        for (var resource : resources.getResourceStack(FILE)) {
            try {
                var json = net.minecraft.util.StrictJsonParser.parse(resource.readAllAsString()).getAsJsonObject();
                if (json.has("replace") && json.get("replace").getAsBoolean()) values.clear();
                for (var entry : json.getAsJsonObject("entries").entrySet()) {
                    var number = entry.getValue().getAsJsonPrimitive();
                    if (!number.isNumber()) throw new IllegalArgumentException("Expected integer priority");
                    values.put(Identifier.parse(entry.getKey()), number.getAsBigDecimal().intValueExact());
                }
            } catch (RuntimeException error) {
                throw new IOException("Invalid " + FILE + " in " + resource.sourcePackId(), error);
            }
        }
        return new RecipePriorityManager(values);
    }

    public int priority(Identifier id) { return getRecipePriorities.getOrDefault(id, 0); }
    public Comparator<Identifier> order() {
        return Comparator.comparingInt(this::priority).reversed().thenComparing(Comparator.naturalOrder());
    }
}
