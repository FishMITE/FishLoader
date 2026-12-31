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
import net.neoforged.neoforge.fluids.crafting.*;
import static net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_INGREDIENT_TYPES;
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
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import net.minecraft.server.ReloadableServerResources;

/** Opt-in per mod. Bind predicates against the staged registries before publishing native recipes. */
public final class CraftingPacks {
    private static final Map<Identifier,java.util.function.Supplier<? extends Recipe<?>>> registered = new TreeMap<>();

    public static void register(Identifier id, java.util.function.Supplier<? extends Recipe<?>> factory) {
        RegistryBootstrap.checkWritable();
        if (registered.putIfAbsent(id, Objects.requireNonNull(factory)) != null)
            throw new IllegalArgumentException("Duplicate recipe " + id);
    }

    private static final Set<String> enabled = new TreeSet<>();
    public record State(List<String> manifest, RecipeManager manager,
                 Map<Identifier,Item> results, Set<Identifier> craftingIds,
                 List<Variant> variants, Map<Integer,List<RecipeHolder<SmeltingRecipe>>> furnaceInputs, NativeRecipes nativeRecipes) {
        public RecipePriorityManager priorities() { return manager.getRecipePriorityManager(); }
        public Map<ResourceKey<RecipePropertySet>, RecipePropertySet> properties() { return manager.propertySets(); }
    }

    private static final State EMPTY = new State(List.of(), new RecipeManager(Map.of(), RecipePriorityManager.empty(), Map.of()),
            Map.of(), Set.of(), List.of(), Map.of(), new NativeRecipes());

    public static RecipeManager manager() { return state().manager; }

    private static State state() {
        var game = HighwayResourceReload.game();
        return game == null ? EMPTY : game.recipes();
    }

    public interface ResultSlot {
        void highway$refresh(net.minecraft.MITEContainerCrafting menu);
    }

    public static IRecipe projection(CraftingRecipe recipe) {
        return state().nativeRecipes.projection(recipe);
    }

    public static net.minecraft.CraftingResult craft(CraftingInput input, net.minecraft.World world) {
        var current = state();
        if (input.player() != null && input.player().openContainer != null)
            input.player().openContainer.repair_fail_condition = 0;
        var menu = input.grid().getEventHandler() instanceof net.minecraft.MITEContainerCrafting m ? m : null;
        var ordered = net.minecraft.CraftingManager.getInstance().getRecipeList();
        for (int index = 0; index <= ordered.size(); index++) {
            if (index == current.nativeRecipes.repairPosition) {
                var repair = NativeRecipes.repair(input, world);
                if (repair != null) return repair;
            }
            if (index == ordered.size()) break;
            var recipe = (IRecipe)ordered.get(index);
            if (!recipe.matches(input.grid(), world) || menu != null && menu.isRecipeForbidden(recipe)) continue;
            var result = recipe.getCraftingResult(input.grid());
            return result != null && menu != null && menu.isCraftingResultForbidden(result) ? null : result;
        }
        return null;
    }

    public static Identifier recipeId(net.minecraft.CraftingResult result) {
        if (result.recipe == null) return result.isRepair() ? Identifier.parse("minecraft:native/repair") : null;
        return recipeId(result.recipe);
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

    public static RecipeHolder<SmeltingRecipe> smeltingHolder(ItemStack stack) {
        var current = state();
        for (var holder : current.furnaceInputs.getOrDefault(stack.itemID,List.of()))
            if (holder.value().uses(stack)) return holder;
        return null;
    }

    public static SmeltingRecipe smelt(ItemStack stack) {
        if (stack == null) return null;
        var holder = smeltingHolder(stack);
        return holder == null || holder.value().isNative() ? null : holder.value();
    }

    public static boolean suppressed(int slot) {
        return state() != EMPTY && NativeRecipes.suppressed(slot, manager());
    }

    public static int requiredHeat(int slot, int original) {
        var candidates = state().furnaceInputs.get(slot);
        if (candidates != null && candidates.getFirst().value().input().isSimple())
            return Math.max(original, candidates.getFirst().value().heatLevel());
        var rule = MiteDataMaps.recycling(slot);
        return rule == null || candidates != null ? original : Math.max(original, rule.heatLevel());
    }

    public static boolean fits(ItemStack input, ItemStack output, int limit) {
        if (output == null || input == null) return true;
        var smelt = smelt(input);
        int remaining = Math.min(limit, output.getMaxStackSize()) - output.stackSize;
        if (smelt != null) return smelt.resultCount() <= remaining
                && net.neoforged.neoforge.transfer.item.ItemResource.of(smelt.result()).matches(output);
        var rule = MiteDataMaps.recycling(input.itemID);
        return rule == null || rule.count() <= remaining;
    }

    private static final Set<String> NATIVE = Set.of("minecraft:crafting_shaped",
            "minecraft:crafting_shapeless", "minecraft:smelting");

    public static void bootstrap() {
        net.minecraft.world.level.block.WorkbenchTier.bootstrap();
        Registry.register(RECIPE_TYPE, "minecraft:brewing", net.minecraft.world.item.crafting.RecipeType.BREWING);
        Registry.register(RECIPE_SERIALIZER, "minecraft:brewing", net.minecraft.world.item.crafting.BrewingRecipe.SERIALIZER);
        Registry.register(RECIPE_TYPE, "minecraft:crafting", RecipeType.CRAFTING);
        Registry.register(RECIPE_TYPE, "minecraft:smelting", RecipeType.SMELTING);
        Registry.register(RECIPE_SERIALIZER, "fish:native_crafting", CraftingRecipe.NATIVE);
        Registry.register(RECIPE_SERIALIZER, "minecraft:crafting_shaped", ShapedRecipe.SERIALIZER);
        Registry.register(RECIPE_SERIALIZER, "minecraft:crafting_shapeless", ShapelessRecipe.SERIALIZER);
        Registry.register(RECIPE_SERIALIZER, "minecraft:smelting", SmeltingRecipe.SERIALIZER);
        Registry.register(INGREDIENT_TYPES, "neoforge:compound", CompoundIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "neoforge:custom_display", CustomDisplayIngredient.TYPE);
        Registry.register(FLUID_INGREDIENT_TYPES, "neoforge:custom_display", CustomDisplayFluidIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "fish:subtype", net.minecraft.world.item.crafting.Ingredient.Subtype.TYPE);
        Registry.register(INGREDIENT_TYPES, "neoforge:components", DataComponentIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "neoforge:block_tag", BlockTagIngredient.TYPE);
        Registry.register(FLUID_INGREDIENT_TYPES, "neoforge:simple", SimpleFluidIngredient.TYPE);
        Registry.register(FLUID_INGREDIENT_TYPES, "neoforge:compound", CompoundFluidIngredient.TYPE);
        Registry.register(FLUID_INGREDIENT_TYPES, "neoforge:difference", DifferenceFluidIngredient.TYPE);
        Registry.register(FLUID_INGREDIENT_TYPES, "neoforge:intersection", IntersectionFluidIngredient.TYPE);
        Registry.register(FLUID_INGREDIENT_TYPES, "neoforge:components", DataComponentFluidIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "neoforge:difference", DifferenceIngredient.TYPE);
        Registry.register(INGREDIENT_TYPES, "neoforge:intersection", IntersectionIngredient.TYPE);
    }

    private static JsonObject stripRecipeMetadata(String type, JsonObject json) {
        var copy = new JsonObject();
        json.entrySet().forEach(entry -> copy.add(entry.getKey(), entry.getValue()));
        if ("minecraft:smelting".equals(type)) {
            if (copy.has("experience")) {
                var value = copy.remove("experience");
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
                    throw new IllegalArgumentException("Expected numeric experience");
            }
            if (copy.has("cookingtime")) {
                var value = copy.remove("cookingtime");
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                        || value.getAsBigDecimal().intValueExact() <= 0)
                    throw new IllegalArgumentException("Expected positive integer cookingtime");
            }
            stripStringField(copy, "group");
            stripStringField(copy, "category");
        } else if ("minecraft:crafting_shaped".equals(type) || "minecraft:crafting_shapeless".equals(type)) {
            stripStringField(copy, "group");
            stripStringField(copy, "category");
            if (copy.has("show_notification")) {
                var value = copy.remove("show_notification");
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
                    throw new IllegalArgumentException("Expected boolean show_notification");
            }
        }
        return copy;
    }

    private static void stripStringField(JsonObject json, String field) {
        if (!json.has(field)) return;
        var value = json.remove(field);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected string " + field);
    }

    private static boolean deferred(JsonObject json) {
        return json.has("type") && !"fish:remove".equals(json.get("type").getAsString()) && json.get("type").isJsonPrimitive()
                && !NATIVE.contains(json.get("type").getAsString());
    }

    private static void limit(JsonElement node, int depth, int[] budget) {
        if (depth > 32 || ++budget[0] > 4096) throw new IllegalArgumentException("Recipe too complex");
        if (node.isJsonArray()) node.getAsJsonArray().forEach(v -> limit(v, depth + 1, budget));
        if (node.isJsonObject()) node.getAsJsonObject().entrySet().forEach(e -> limit(e.getValue(), depth + 1, budget));
    }

    public static State receive(HighwayResourceManager resources, HolderLookup.Provider lookup, JsonObject properties, net.neoforged.neoforge.common.conditions.ICondition.IContext conditions) throws IOException {
        var sets = new HashMap<ResourceKey<RecipePropertySet>,RecipePropertySet>();
        properties.entrySet().forEach(entry -> {
            var ids = new HashSet<Identifier>();
            for (var item : entry.getValue().getAsJsonArray()) {
                var id = Identifier.parse(item.getAsString());
                ITEM.getValueOrThrow(id);
                ids.add(id);
            }
            sets.put(ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE_PROPERTY_SET,
                    Identifier.parse(entry.getKey())), new RecipePropertySet(ids));
        });
        return compile(resources, null, lookup, null, Map.copyOf(sets), conditions);
    }

    public static State prepare(HighwayResourceManager resources, ConditionDiagnostics report, HolderLookup.Provider lookup,
                         ReloadableServerResources session) throws IOException {
        return compile(resources, report, lookup, session, null, session == null ? null : session.getConditionContext());
    }

    private static java.util.stream.Stream<net.minecraft.core.Holder<Item>> inputs(
            net.minecraft.world.item.crafting.Ingredient ingredient,
            net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        if (context == null) return ingredient.items();
        if (ingredient.getCustomIngredient() instanceof net.neoforged.neoforge.common.crafting.BlockTagIngredient blocks)
            return context.getTag(blocks.getTag()).stream()
                    .map(h -> Item.itemsList[org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext.formId(h.value())])
                    .filter(item -> item != null && item.itemID != 0)
                    .map(item -> net.minecraft.core.registries.BuiltInRegistries.ITEM.wrapAsHolder(item));
        var set = ingredient.getCustomIngredient() instanceof net.neoforged.neoforge.common.crafting.DataComponentIngredient data
                ? data.itemSet() : ingredient.isCustom() ? null : ingredient.getValues();
        if (set != null && set.unwrapKey().isPresent())
            return context.getTag(set.unwrapKey().orElseThrow()).stream();
        return ingredient.items();
    }

    private static State compile(HighwayResourceManager resources, ConditionDiagnostics report, HolderLookup.Provider lookup,
                                 ReloadableServerResources session, Map<ResourceKey<RecipePropertySet>,RecipePropertySet> synced, net.neoforged.neoforge.common.conditions.ICondition.IContext conditions) throws IOException {
        boolean remote = synced != null;
        var entries = new TreeMap<Identifier,Recipe<?>>();
        var details = new TreeMap<String,String>();
        var ops = conditions == null ? DataFiles.conditions(lookup, true)
                : new net.neoforged.neoforge.common.conditions.ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE, conditions.registries() instanceof HolderLookup.Provider p ? p : lookup, conditions);
        var disabled = new TreeSet<Identifier>();
        var priorities = RecipePriorityManager.load(resources);
        var recipes = new TreeMap<Identifier, String>(priorities.order());
        resources.data().definitions("recipe", enabled, report, ops, input -> session == null && !remote && deferred(input), (id, origin, json) -> {
            limit(json, 0, new int[1]);
            if (!json.has("type")) throw new IllegalArgumentException("Missing recipe type for " + id);
            String type = json.get("type").getAsString();
            if (type.equals("fish:remove")) {
                disabled.add(id);
                return;
            }
            var serializerId = Identifier.parse(type);
            if (details.containsKey(id.toString())) throw new IllegalArgumentException("Duplicate " + id + " also in " + details.get(id.toString()));
            if (!NATIVE.contains(type)) {
                if (session == null) throw new IllegalArgumentException("Unexpected machine recipe " + type);
                var machine = Recipe.DIRECT_CODEC.parse(ops, json).getOrThrow();
                if (!serializerId.equals(RECIPE_SERIALIZER.getKey(machine.getSerializer()))
                        || machine.getType() == RecipeType.CRAFTING || machine.getType() == RecipeType.SMELTING
                        || RECIPE_TYPE.getKey(machine.getType()) == null)
                    throw new IllegalArgumentException("Invalid machine type or serializer for " + id);
                entries.put(id, machine);
                details.put(id.toString(), origin + " server " + type + " " + RECIPE_TYPE.getKey(machine.getType()));
                return;
            }
            details.put(id.toString(), origin + " native " + type +
                    (type.equals("minecraft:smelting") ? " minecraft:smelting" : " minecraft:crafting"));
            var stripped = stripRecipeMetadata(type, json);
            var value = Recipe.DIRECT_CODEC.parse(ops, stripped).getOrThrow();
            entries.put(id, value);
            var canonical = Recipe.DIRECT_CODEC.encodeStart(ops, value).getOrThrow();
            if (!canonical.equals(stripped)) throw new IllegalArgumentException("Unsupported fields or noncanonical recipe");
            recipes.put(id, origin);
        });
        // Factories resolve tags against this generation. Explicit pack entries take precedence.
        if (!remote) registered.forEach((id, factory) -> {
            if (entries.containsKey(id) || disabled.contains(id)) return;
            var recipe = Objects.requireNonNull(factory.get());
            if (RECIPE_TYPE.getKey(recipe.getType()) == null || RECIPE_SERIALIZER.getKey(recipe.getSerializer()) == null)
                throw new IllegalArgumentException("Unregistered recipe type or serializer for " + id);
            if (recipe instanceof NormalCraftingRecipe || recipe instanceof SmeltingRecipe furnace && !furnace.isNative())
                recipes.put(id, "code");
            else if (recipe.getType() == RecipeType.CRAFTING || recipe.getType() == RecipeType.SMELTING)
                throw new IllegalArgumentException("Expected a portable crafting or smelting recipe for " + id);
            else if (session == null) return;
            entries.put(id, recipe);
            details.put(id.toString(), "code " + RECIPE_TYPE.getKey(recipe.getType()));
        });
        var smelting = new LinkedHashMap<Integer, List<RecipeHolder<SmeltingRecipe>>>();
        var pending = new ArrayList<Variant>();
        var names = new ArrayList<String>();
        var results = new HashMap<Identifier,Item>();
        recipes.forEach((id, origin) -> {
            try {
                var recipe = entries.get(id);
                var output = recipe.displayResult();
                if (output.isEmpty() || output.stackSize > output.getMaxStackSize())
                    throw new IllegalArgumentException("Invalid result for " + id);
                results.put(id, output.getItem());
                if (recipe instanceof NormalCraftingRecipe craft) {
                    var tier = craft.workbenchTier().map(WORKBENCH_TIER::getValueOrThrow).orElse(null);
                    var choices = Arrays.stream(craft.slots()).map(i -> i == null ? List.<Item>of()
                            : inputs(i, conditions).map(h -> h.value()).toList()).toList();
                    pending.add(new Variant(id, craft, choices, output, tier));
                }
                details.merge(id.toString(), " priority=" + priorities.priority(id), String::concat);
                names.add(id.toString());
                names.add(Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow().toString());
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Invalid recipe " + id + " in " + origin, error);
            }
        });
        for (var id : disabled) {
            names.add(id.toString());
            names.add("{\"type\":\"fish:remove\"}");
        }
        var all = new LinkedHashMap<Identifier,Recipe<?>>();
        var nativeRecipes = new NativeRecipes();
        state().nativeRecipes.inputs().forEach((id, recipe) -> {
            if (!entries.containsKey(id) && !disabled.contains(id)) {
                all.put(id, recipe);
                details.put(id.toString(), "R196 priority=" + priorities.priority(id));
            } else if (recipe instanceof CraftingRecipe c && c.nativeRecipe() != null) {
                nativeRecipes.exclude(c.nativeRecipe());
            }
        });
        all.putAll(entries);
        all.keySet().stream().sorted(Comparator.comparingInt(priorities::priority).reversed()).forEach(id -> {
            if (all.get(id) instanceof SmeltingRecipe recipe)
                inputs(recipe.input(), conditions).forEach(h -> smelting.computeIfAbsent(h.value().itemID, k -> new ArrayList<>()).add(new RecipeHolder<>(id,recipe)));
        });
        var properties = remote ? synced : RecipePropertySetManager.collect(all.values(), smelting.keySet(), i -> inputs(i, conditions));
        var manager = new RecipeManager(all, priorities, properties);
        if (session != null) session.installRecipes(manager, details);
        smelting.replaceAll((key, list) -> List.copyOf(list));
        var craftingIds = new HashSet<Identifier>();
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            craftingIds.add(holder.id());
            var result = holder.value().result();
            if (result != null) results.put(holder.id(), result.getItem());
        }
        // Machine-only changes must not reinstall an identical native crafting and furnace catalog.
        var previous = state();
        boolean unchanged = previous != EMPTY && names.isEmpty() && previous.manifest().isEmpty()
                && manager.getAllRecipesFor(RecipeType.CRAFTING).equals(previous.manager().getAllRecipesFor(RecipeType.CRAFTING))
                && manager.getAllRecipesFor(RecipeType.SMELTING).equals(previous.manager().getAllRecipesFor(RecipeType.SMELTING))
                && smelting.equals(previous.furnaceInputs());
        return new State(List.copyOf(names), manager, Map.copyOf(results),
                Set.copyOf(craftingIds), List.copyOf(pending), Map.copyOf(smelting), unchanged ? previous.nativeRecipes() : nativeRecipes);
    }

    record Variant(Identifier id, CraftingRecipe value, List<List<Item>> choices, ItemStack output,
                   net.minecraft.world.level.block.WorkbenchTier tier) {
        // RecipeHelper sees one representative per slot. Compute the result cost from the actual grid.
        private net.minecraft.CraftingResult result(net.minecraft.InventoryCrafting grid, IRecipe recipe) {
            float difficulty = 0;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                var stack = grid.getStackInSlot(i);
                if (stack == null) continue;
                float cost = stack.getCraftingDifficultyAsComponent();
                if (cost < 0) cost = stack.getItem().getLowestCraftingDifficultyToProduce();
                if (cost >= 0 && cost < Float.MAX_VALUE) difficulty += cost;
            }
            return new net.minecraft.CraftingResult(output.copy(), difficulty, recipe.getSkillsets(), recipe);
        }

        IRecipe construct() {
            int width = value.width();
            var samples = choices.stream().map(items -> items.isEmpty() ? null : new ItemStack(items.getFirst()))
                    .toArray(ItemStack[]::new);
            IRecipe recipe = width == 0 ? new ShapelessRecipes(output, new ArrayList<>(Arrays.asList(samples)), false) {
                @Override public net.minecraft.CraftingResult getCraftingResult(net.minecraft.InventoryCrafting grid) {
                    return result(grid, this);
                }
                @Override public boolean matches(net.minecraft.InventoryCrafting grid, net.minecraft.World world) {
                    return value.matchesGrid(new CraftingInput(grid), world);
                }
            } : new ShapedRecipes(width, samples.length / width, samples, output, false) {
                @Override public net.minecraft.CraftingResult getCraftingResult(net.minecraft.InventoryCrafting grid) {
                    return result(grid, this);
                }
                @Override public boolean matches(net.minecraft.InventoryCrafting grid, net.minecraft.World world) {
                    return value.matchesGrid(new CraftingInput(grid), world);
                }
            };
            for (var items : choices) items.stream().skip(1).forEach(item -> item.setAsComponentOfCraftingProduct(output));
            if (tier != null) recipe.setMaterialToCheckToolBenchHardnessAgainst(tier.material());
            return recipe;
        }
    }
}
