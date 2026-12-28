package org.moddedmite.fishloader.builtin.highway.game.crafting;

import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import net.minecraft.core.HolderLookup;
import java.io.IOException;
import net.minecraft.core.Registry;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.common.crafting.*;
import com.google.gson.*;
import static net.minecraft.core.registries.BuiltInRegistries.*;
import static net.neoforged.neoforge.registries.NeoForgeRegistries.INGREDIENT_TYPES;
import java.util.*;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.IRecipe;
import net.minecraft.ShapedRecipes;
import net.minecraft.ShapelessRecipes;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;
import net.minecraft.server.ReloadableServerResources;

/** Opt-in per mod. Compile named alternatives into native recipes against the staged tags. */
public final class CraftingPacks {
    private static final Set<String> enabled = new TreeSet<>();
    public record State(List<String> manifest, Map<TagKey<Item>, List<Item>> tags,
                 Map<Identifier,Item> results, Set<Identifier> craftingIds,
                 List<Variant> variants, Map<Integer,Smelt> furnaceInputs, NativeRecipes nativeRecipes) {}

    private static final State EMPTY = new State(List.of(), Map.of(), Map.of(), Set.of(), List.of(), Map.of(), new NativeRecipes());
    private static State state() {
        var game = HighwayResourceReload.game();
        return game == null ? EMPTY : game.recipes();
    }

    public interface ResultSlot {
        void highway$refresh(net.minecraft.MITEContainerCrafting menu);
    }

    public static Object version() { return state().nativeRecipes; }

    public static void refresh(Object owner) {
        if (!(owner instanceof net.minecraft.server.MinecraftServer server) || server.getConfigurationManager() == null) return;
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            var player = (net.minecraft.ServerPlayer)entry;
            try {
                refresh(player.inventoryContainer);
                if (player.openContainer != player.inventoryContainer) refresh(player.openContainer);
            } catch (RuntimeException failure) {
                System.getLogger("fish-highway").log(System.Logger.Level.ERROR, "Cannot refresh crafting result", failure);
            }
        }
    }

    private static void refresh(net.minecraft.Container container) {
        if (container instanceof net.minecraft.MITEContainerCrafting menu && menu.getSlot(0) instanceof ResultSlot slot) {
            menu.player.clearCrafting();
            menu.onCraftMatrixChanged(menu.craft_matrix);
            // R196 skips the slot update if only the recipe identity or difficulty changed.
            slot.highway$refresh(menu);
            menu.detectAndSendChanges();
        }
    }

    public static Item result(Identifier id) { return state().results.get(id); }
    public static Identifier recipeId(IRecipe recipe) { return state().nativeRecipes.identities.get(recipe); }

    private CraftingPacks() {}

    public static void enable(String modId) {
        RegistryBootstrap.checkWritable();
        enabled.add(Objects.requireNonNull(modId));
    }

    public static List<String> manifest() { return state().manifest; }

    private record Source(String origin, RecipeDefinition definition) {}

    record Smelt(String origin, SmeltingDefinition definition, Item output) {}

    public static int requiredHeat(int slot, int original) {
        var smelt = state().furnaceInputs.get(slot);
        if (smelt != null) return Math.max(original, smelt.definition().heatLevel());
        var rule = MiteDataMaps.recycling(slot);
        return rule == null ? original : Math.max(original, rule.heatLevel());
    }

    public static boolean fits(ItemStack input, ItemStack output, int limit) {
        if (output == null || input == null) return true;
        var smelt = state().furnaceInputs.get(input.itemID);
        int remaining = Math.min(limit, output.getMaxStackSize()) - output.stackSize;
        if (smelt != null) return smelt.definition().count() <= remaining;
        var rule = MiteDataMaps.recycling(input.itemID);
        return rule == null || rule.count() <= remaining;
    }

    private static final Set<String> NATIVE = Set.of("minecraft:crafting_shaped",
            "minecraft:crafting_shapeless", "minecraft:smelting");

    public static void bootstrap() {
        net.minecraft.world.level.block.WorkbenchTier.bootstrap();
        Registry.register(RECIPE_TYPE, "fish:brewing", net.minecraft.world.item.crafting.BrewingRecipe.TYPE);
        Registry.register(RECIPE_SERIALIZER, "fish:brewing", net.minecraft.world.item.crafting.BrewingRecipe.SERIALIZER);
        Registry.register(RECIPE_TYPE, "minecraft:crafting", RecipeType.CRAFTING);
        Registry.register(RECIPE_TYPE, "minecraft:smelting", RecipeType.SMELTING);
        Registry.register(RECIPE_SERIALIZER, "minecraft:crafting_shaped", new RecipeSerializer<>(CraftingDefinition.SHAPED));
        Registry.register(RECIPE_SERIALIZER, "minecraft:crafting_shapeless", new RecipeSerializer<>(CraftingDefinition.SHAPELESS));
        Registry.register(RECIPE_SERIALIZER, "minecraft:smelting", new RecipeSerializer<>(SmeltingDefinition.MAP_CODEC));
        Registry.register(INGREDIENT_TYPES, "fish:compound", CompoundIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "fish:difference", DifferenceIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "fish:intersection", IntersectionIngredient.TYPE);
    }

    public static boolean deferred(JsonObject json) {
        return json.has("type") && json.get("type").isJsonPrimitive()
                && !NATIVE.contains(json.get("type").getAsString());
    }

    private static void limit(JsonElement node, int depth, int[] budget) {
        if (depth > 32 || ++budget[0] > 4096) throw new IllegalArgumentException("Recipe too complex");
        if (node.isJsonArray()) node.getAsJsonArray().forEach(v -> limit(v, depth + 1, budget));
        if (node.isJsonObject()) node.getAsJsonObject().entrySet().forEach(e -> limit(e.getValue(), depth + 1, budget));
    }

    private static JsonElement expandObject(JsonElement input, String field,
            com.mojang.serialization.DynamicOps<JsonElement> ops, boolean remote) {
        if (!input.isJsonObject()) return input;
        try {
            if (remote) throw new IllegalArgumentException("Expected projected ingredient");
            var ingredient = Ingredient.CODEC.parse(ops, input).getOrThrow();
            if (!ingredient.isSimple()) throw new IllegalArgumentException("Complex ingredient requires a machine");
            var ids = ingredient.items().map(h -> Objects.requireNonNull(ITEM.getKey(h.value())))
                    .distinct().sorted().toList();
            if (ids.isEmpty()) throw new IllegalArgumentException("Empty ingredient");
            if (ids.size() == 1) return new JsonPrimitive(ids.getFirst().toString());
            var array = new JsonArray();
            ids.forEach(id -> array.add(id.toString()));
            return array;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(field + ": " + e.getMessage(), e);
        }
    }

    public static State receive(HighwayResourceManager resources, HolderLookup.Provider lookup) throws IOException {
        return compile(resources, null, lookup, null, true);
    }

    public static State prepare(HighwayResourceManager resources, ConditionDiagnostics report, HolderLookup.Provider lookup,
                         ReloadableServerResources session) throws IOException {
        return compile(resources, report, lookup, session, false);
    }

    private static State compile(HighwayResourceManager resources, ConditionDiagnostics report, HolderLookup.Provider lookup,
                                 ReloadableServerResources session, boolean remote) throws IOException {
        var machines = new TreeMap<Identifier,Recipe<?>>();
        var details = new TreeMap<String,String>();
        var ops = DataFiles.conditions(lookup, true);
        var previous = state();
        var compiler = new CraftingPacks();
        var recipes = new TreeMap<Identifier, Source>();
        resources.definitions("recipe", enabled, report, ops, session == null && !remote, (id, origin, json) -> {
            if (!remote) limit(json, 0, new int[1]);
            if (!json.has("type")) throw new IllegalArgumentException("Missing recipe type for " + id);
            String type = json.get("type").getAsString();
            var serializer = RECIPE_SERIALIZER.getValueOrThrow(Identifier.parse(type));
            if (details.containsKey(id.toString())) throw new IllegalArgumentException("Duplicate " + id + " also in " + details.get(id.toString()));
            if (!NATIVE.contains(type)) {
                if (session == null) throw new IllegalArgumentException("Unexpected machine recipe " + type);
                var value = serializer.codec().codec().parse(ops, json).getOrThrow();
                if (!(value instanceof Recipe<?> machine) || machine.getSerializer() != serializer
                        || machine.getType() == RecipeType.CRAFTING || machine.getType() == RecipeType.SMELTING
                        || RECIPE_TYPE.getKey(machine.getType()) == null)
                    throw new IllegalArgumentException("Invalid machine type or serializer for " + id);
                machines.put(id, machine);
                details.put(id.toString(), origin + " server " + type + " " + RECIPE_TYPE.getKey(machine.getType()));
                return;
            }
            details.put(id.toString(), origin + " native " + type +
                    (type.equals("minecraft:smelting") ? " minecraft:smelting" : " minecraft:crafting"));
            if (json.has("key")) json.getAsJsonObject("key").entrySet().forEach(e ->
                    e.setValue(expandObject(e.getValue(), "key." + e.getKey(), ops, remote)));
            if (json.has("ingredients")) {
                var a = json.getAsJsonArray("ingredients");
                for (int i = 0; i < a.size(); i++) a.set(i, expandObject(a.get(i), "ingredients[" + i + "]", ops, remote));
            }
            if (json.has("ingredient")) json.add("ingredient", expandObject(json.get("ingredient"), "ingredient", ops, remote));
            for (String field : List.of("experience", "cookingtime", "cooking_time")) {
                if (json.has(field)) throw new IllegalArgumentException("R196 does not support " + field);
            }
            var definition = (RecipeDefinition)serializer.codec().codec().parse(ops, json).getOrThrow();
            var canonical = RecipeDefinition.CODEC.encodeStart(ops, definition).getOrThrow();
            if (!canonical.equals(json)) throw new IllegalArgumentException("Unsupported fields or noncanonical recipe");
            recipes.put(id, new Source(origin, definition));
        });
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
                int start = pending.size() + smelting.size();
                switch (definition) {
                    case CraftingDefinition craft -> {
                        int available = remaining.computeIfAbsent(output, previous.nativeRecipes::available);
                        int before = pending.size();
                        compiler.expand(id, craft, output, pending, available);
                        remaining.put(output, available - (pending.size() - before));
                    }
                    case SmeltingDefinition smelt -> {
                        for (Item input : compiler.resolve(smelt.ingredient())) {
                            int slot = input.itemID;
                            if (slot == Block.sand.blockID || previous.nativeRecipes.occupied(slot))
                                throw new IllegalArgumentException("Existing furnace input " + ITEM.getKey(input));
                            var old = smelting.putIfAbsent(slot, new Smelt(source.origin(), smelt, output));
                            if (old != null) throw new IllegalArgumentException("Duplicate furnace input " +
                                    ITEM.getKey(input) + " also in " + old.origin());
                        }
                    }
                }
                details.merge(id.toString(), " variants=" + (pending.size() + smelting.size() - start), String::concat);
                names.add(id.toString());
                names.add(RecipeDefinition.CODEC.encodeStart(ops, definition).getOrThrow().toString());
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Invalid recipe " + id + " in " + source.origin(), error);
            }
        });
        if (session != null) session.installRecipes(new RecipeManager(machines), details);
        if (previous.manifest.equals(names) && previous.tags.equals(compiler.compiledTags)) return previous;
        var results = new HashMap<Identifier,Item>();
        recipes.forEach((id, source) -> results.put(id, ITEM.getValueOrThrow(source.definition().result())));
        var craftingIds = new HashSet<Identifier>();
        for (var variant : pending) craftingIds.add(variant.id);
        return new State(List.copyOf(names), Map.copyOf(compiler.compiledTags), Map.copyOf(results),
                Set.copyOf(craftingIds), List.copyOf(pending), Map.copyOf(smelting), new NativeRecipes());
    }

    private final Map<TagKey<Item>, List<Item>> compiledTags = new LinkedHashMap<>();

    private List<Item> resolve(CraftingDefinition.Ingredient ingredient) {
        if (ingredient == null) return Collections.singletonList(null);
        if (!ingredient.tag()) return ingredient.choices().stream().distinct().map(ITEM::getValueOrThrow).toList();
        var tag = TagKey.create(ITEM.key(), ingredient.choices().getFirst());
        var members = ITEM.getTag(tag).filter(set -> set.size() > 0)
                .orElseThrow(() -> new IllegalArgumentException("Missing or empty " + tag));
        var values = members.stream().map(holder -> holder.value()).toList();
        compiledTags.put(tag, values);
        return values;
    }

    private void expand(Identifier id, CraftingDefinition recipe, Item output, List<Variant> pending, int available) {
        var tier = recipe.workbenchTier().map(WORKBENCH_TIER::getValueOrThrow).orElse(null);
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
            pending.add(new Variant(id, width, inputs, new ItemStack(output, recipe.count()), tier));
        }
    }

    record Variant(Identifier id, int width, ItemStack[] inputs, ItemStack output,
                   net.minecraft.world.level.block.WorkbenchTier tier) {
        IRecipe construct() {
            IRecipe recipe = width == 0 ? new ShapelessRecipes(output, new ArrayList<>(Arrays.asList(inputs)), false)
                    : new ShapedRecipes(width, inputs.length / width, inputs, output, false);
            if (tier != null) recipe.setMaterialToCheckToolBenchHardnessAgainst(tier.material());
            return recipe;
        }
    }
}
