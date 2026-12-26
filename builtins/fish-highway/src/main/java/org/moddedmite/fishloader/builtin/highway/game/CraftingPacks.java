package org.moddedmite.fishloader.builtin.highway.game;

import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.Block;
import net.minecraft.CraftingManager;
import net.minecraft.FurnaceRecipes;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.IRecipe;
import net.minecraft.ShapedRecipes;
import net.minecraft.ShapelessRecipes;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;

import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Opt-in per mod. Compile named alternatives into native recipes after startup tags bind. */
public final class CraftingPacks {
    private static final Set<String> enabled = new TreeSet<>();
    private static List<String> manifest = List.of();

    private static final Map<IRecipe, Identifier> identities = new IdentityHashMap<>();
    private static final Map<Identifier,Item> results = new HashMap<>();
    public static Item result(Identifier id) { return results.get(id); }
    private static Set<Identifier> craftingIds = Set.of();

    public static Identifier recipeId(IRecipe recipe) { return identities.get(recipe); }
    static boolean hasRecipe(Identifier id) { return results.containsKey(id); }
    static boolean craftable(Identifier id) { return craftingIds.contains(id); }

    private CraftingPacks() {}

    public static void enable(String modId) {
        RegistryBootstrap.checkWritable();
        enabled.add(Objects.requireNonNull(modId));
    }

    public static List<String> manifest() { return manifest; }

    private record Source(String origin, RecipeDefinition definition) {}

    private record Smelt(String origin, SmeltingDefinition definition, Item output) {}
    private static volatile Map<Integer, Smelt> furnaceInputs = Map.of();

    public static int requiredHeat(int slot, int original) {
        var smelt = furnaceInputs.get(slot);
        return smelt == null ? original : Math.max(original, smelt.definition().heatLevel());
    }

    public static boolean fits(ItemStack input, ItemStack output, int limit) {
        if (output == null || input == null) return true;
        var smelt = furnaceInputs.get(input.itemID);
        return smelt == null || smelt.definition().count() <= Math.min(limit, output.getMaxStackSize()) - output.stackSize;
    }

    static void install() {
        if (enabled.isEmpty()) return;
        var roots = FishLoader.dataRoots();
        var recipes = new TreeMap<Identifier, Source>();
        for (String mod : enabled) {
            if (!roots.containsKey(mod)) throw new IllegalArgumentException("Missing data root for " + mod);
            for (Path root : roots.get(mod)) {
                try { read(mod, root, recipes); }
                catch (IOException e) { throw new UncheckedIOException("Reading recipes for " + mod, e); }
            }
        }
        var manager = CraftingManager.getInstance();
        var smelting = new LinkedHashMap<Integer, Smelt>();
        var pending = new ArrayList<Variant>();
        var remaining = new IdentityHashMap<Item,Integer>();
        var names = new ArrayList<String>();
        recipes.forEach((id, source) -> {
            try {
                var definition = source.definition();
                var output = ITEM.getValueOrThrow(definition.result());
                if (definition.count() > new ItemStack(output).getMaxStackSize())
                    throw new IllegalArgumentException("Result exceeds stack limit");
                switch (definition) {
                    case CraftingDefinition craft -> {
                        int available = remaining.computeIfAbsent(output, item -> item.recipes.length - item.num_recipes);
                        int before = pending.size();
                        expand(id, craft, output, pending, available);
                        remaining.put(output, available - (pending.size() - before));
                    }
                    case SmeltingDefinition smelt -> {
                        for (Item input : resolve(smelt.ingredient())) {
                            int slot = input.itemID;
                            if (slot == Block.sand.blockID || FurnaceRecipes.smelting().getSmeltingList().containsKey(slot))
                                throw new IllegalArgumentException("Existing furnace input " + ITEM.getKey(input));
                            var old = smelting.putIfAbsent(slot, new Smelt(source.origin(), smelt, output));
                            if (old != null) throw new IllegalArgumentException("Duplicate furnace input " +
                                    ITEM.getKey(input) + " also in " + old.origin());
                        }
                    }
                }
                names.add(id.toString());
                names.add(RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, definition).getOrThrow().toString());
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Invalid recipe " + id + " in " + source.origin(), error);
            }
        });
        // Native constructors mutate Item.recipes and compute MITE difficulty. Validate the whole batch first.
        for (var variant : pending) variant.append(manager);
        smelting.forEach((slot, smelt) -> FurnaceRecipes.smelting().addSmelting(slot,
                new ItemStack(smelt.output(), smelt.definition().count())));
        furnaceInputs = Map.copyOf(smelting);
        recipes.forEach((id, source) -> results.put(id, ITEM.getValueOrThrow(source.definition().result())));
        craftingIds = Set.copyOf(identities.values());
        manifest = List.copyOf(names);
    }

    private static void read(String mod, Path root, Map<Identifier, Source> recipes) throws IOException {
        DataFiles.read(mod, root, "recipe", (id, origin, json) -> {
            for (String field : List.of("experience", "cookingtime", "cooking_time")) {
                if (json.has(field)) throw new IllegalArgumentException("R196 does not support " + field);
            }
            var definition = RecipeDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            var canonical = RecipeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, definition).getOrThrow();
            if (!canonical.equals(json)) throw new IllegalArgumentException("Unsupported fields or noncanonical recipe");
            var old = recipes.putIfAbsent(id, new Source(origin, definition));
            if (old != null) throw new IllegalArgumentException("Duplicate " + id + " also in " + old.origin());
        });
    }

    private static List<Item> resolve(CraftingDefinition.Ingredient ingredient) {
        if (ingredient == null) return Collections.singletonList(null);
        if (!ingredient.tag()) return ingredient.choices().stream().distinct().map(ITEM::getValueOrThrow).toList();
        var tag = TagKey.create(ITEM.key(), ingredient.choices().getFirst());
        var members = ITEM.getTag(tag).filter(set -> set.size() > 0)
                .orElseThrow(() -> new IllegalArgumentException("Missing or empty " + tag));
        return members.stream().map(holder -> holder.value()).toList();
    }

    private static void expand(Identifier id, CraftingDefinition recipe, Item output, List<Variant> pending, int available) {
        var slots = new ArrayList<List<Item>>();
        int width = 0;
        if (recipe.pattern().isEmpty()) {
            recipe.ingredients().forEach(input -> slots.add(resolve(input)));
        } else {
            width = recipe.pattern().getFirst().length();
            for (String row : recipe.pattern()) for (char symbol : row.toCharArray())
                slots.add(resolve(recipe.key().get(String.valueOf(symbol))));
        }
        int count = 1;
        for (var slot : slots) {
            if (count > available / slot.size())
                throw new IllegalArgumentException("Not enough native recipe slots for " + recipe.result() + ", remaining " + available);
            count *= slot.size();
        }
        for (int i = 0; i < count; i++) {
            int index = i;
            ItemStack[] inputs = new ItemStack[slots.size()];
            for (int j = 0; j < slots.size(); j++) {
                var slot = slots.get(j);
                var item = slot.get(index % slot.size());
                if (item != null) inputs[j] = new ItemStack(item);
                index /= slot.size();
            }
            pending.add(new Variant(id, width, inputs, new ItemStack(output, recipe.count())));
        }
    }

    private record Variant(Identifier id, int width, ItemStack[] inputs, ItemStack output) {
        @SuppressWarnings("unchecked")
        void append(CraftingManager manager) {
            IRecipe recipe = width == 0 ? new ShapelessRecipes(output, new ArrayList<>(Arrays.asList(inputs)), false)
                    : new ShapedRecipes(width, inputs.length / width, inputs, output, false);
            identities.put(recipe, id);
            manager.getRecipeList().add(recipe);
        }
    }
}
