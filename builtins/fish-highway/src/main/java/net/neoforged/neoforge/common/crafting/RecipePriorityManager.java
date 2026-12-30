package net.neoforged.neoforge.common.crafting;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import java.io.IOException;
import java.util.Comparator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.crafting.Recipe;

/** R196 publishes the priority map and its recipe index in one reload transaction. */
public final class RecipePriorityManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Identifier FILE = Identifier.fromNamespaceAndPath("neoforge", "recipe_priorities.json");
    private final Object2IntMap<ResourceKey<Recipe<?>>> recipePriorities;

    private RecipePriorityManager(Object2IntMap<ResourceKey<Recipe<?>>> priorities) {
        this.recipePriorities = Object2IntMaps.unmodifiable(priorities);
    }

    public static RecipePriorityManager empty() {
        return new RecipePriorityManager(Object2IntMaps.emptyMap());
    }

    public static RecipePriorityManager load(ResourceManager resources) {
        var values = new Object2IntLinkedOpenHashMap<ResourceKey<Recipe<?>>>();
        for (var resource : resources.getResourceStack(FILE)) {
            try (var reader = resource.openAsReader()) {
                var json = GSON.fromJson(reader, JsonObject.class);
                if (json.has("replace") && json.get("replace").getAsBoolean()) values.clear();
                for (var entry : json.getAsJsonObject("entries").entrySet()) {
                    var key = ResourceKey.create(Registries.RECIPE, Identifier.parse(entry.getKey()));
                    values.put(key, entry.getValue().getAsInt());
                }
            } catch (RuntimeException | IOException error) {
                System.getLogger("fish-highway").log(System.Logger.Level.ERROR,
                        "Couldn't read recipe priority list " + FILE + " in data pack " + resource.sourcePackId(), error);
            }
        }
        return new RecipePriorityManager(values);
    }

    public Object2IntMap<ResourceKey<Recipe<?>>> getRecipePriorities() {
        return recipePriorities;
    }

    public int priority(Identifier id) {
        return recipePriorities.getInt(ResourceKey.create(Registries.RECIPE, id));
    }

    public Comparator<Identifier> order() {
        return Comparator.comparingInt(this::priority).reversed().thenComparing(Comparator.naturalOrder());
    }
}
