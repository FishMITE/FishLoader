package net.minecraft.world.item.crafting;

import net.neoforged.neoforge.common.conditions.ICondition.IContext;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RecipeMatcher;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public final class CraftingRecipe implements Recipe<CraftingInput> {
    public static final RecipeSerializer<CraftingRecipe> SHAPED = RecipeSerializer.contextual(
            CraftingDefinition.SHAPED, CraftingRecipe::definition, CraftingRecipe::new);
    public static final RecipeSerializer<CraftingRecipe> SHAPELESS = RecipeSerializer.contextual(
            CraftingDefinition.SHAPELESS, CraftingRecipe::definition, CraftingRecipe::new);
    public static final RecipeSerializer<CraftingRecipe> NATIVE = new RecipeSerializer<>(
            net.minecraft.resources.Identifier.CODEC.fieldOf("id").xmap(id -> {
                if (NativeRecipes.catalog().get(id) instanceof CraftingRecipe recipe) return recipe;
                throw new IllegalArgumentException("Unknown native crafting recipe " + id);
            }, recipe -> NativeRecipes.catalog().entrySet().stream().filter(e -> e.getValue() == recipe)
                    .findFirst().orElseThrow().getKey()));
    public static final CraftingRecipe REPAIR = new CraftingRecipe();
    private CraftingRecipe() {
        definition = null;
        output = null;
        original = null;
        width = 0;
        slots = new Ingredient[0];
    }
    private final CraftingDefinition definition;
    private final net.minecraft.IRecipe original;
    public net.minecraft.IRecipe nativeRecipe() { return original; }

    public CraftingRecipe(net.minecraft.IRecipe original, int width, ItemStack[] components) {
        this.original = Objects.requireNonNull(original);
        this.definition = null;
        output = null;
        this.width = width;
        slots = Arrays.stream(components).map(s -> s == null ? null :
                s.getItemSubtype() == 32767 || s.getItemSubtype() < 0 ? Ingredient.of(NativeRecipes.descriptorItem(s))
                : new Ingredient.Subtype(ITEM.getKeyOrNull(NativeRecipes.descriptorItem(s)),s.getItemSubtype()).toVanilla()).toArray(Ingredient[]::new);
    }
    public boolean uses(ItemStack stack) {
        return Arrays.stream(slots).anyMatch(i -> i != null && i.test(stack));
    }
    public ItemStack displayResult() { return result(); }
    @Override public ItemStack remainingItem(CraftingInput input, int slot) {
        return CraftingPlan.remainder(input.getItem(slot),assemble(input),original);
    }
    @Override public List<ItemStack> getRemainingItems(CraftingInput input) {
        var output = assemble(input);
        var values = new ArrayList<ItemStack>(input.size());
        for (int i=0;i<input.size();i++) values.add(CraftingPlan.remainder(input.getItem(i),output,original));
        return Collections.unmodifiableList(values);
    }
    public int consumption(CraftingInput input, int slot) {
        if (input.getItem(slot) == null) return 0;
        if (this == REPAIR) {
            var repair = NativeRecipes.repair(input, null);
            return repair == null ? 0 : Math.min(input.getItem(slot).stackSize, Math.max(1, repair.consumption));
        }
        if (original == null) return 1;
        var result = original.getCraftingResult(input.grid());
        return result == null ? 0 : Math.min(input.getItem(slot).stackSize,Math.max(1,result.consumption));
    }
    private final ItemStack output;
    private final int width;
    private final Ingredient[] slots;

    public CraftingRecipe(CraftingDefinition definition) {
        this(definition, IContext.EMPTY);
    }

    private CraftingRecipe(CraftingDefinition definition, IContext context) {
        this.definition = definition;
        output = Recipe.createResult(definition.output());
        this.original = null;
        var pattern = definition.pattern();
        width = pattern.isEmpty() ? 0 : pattern.getFirst().length();
        var inputs = new ArrayList<Ingredient>();
        if (width == 0) definition.ingredients().forEach(i -> inputs.add(Ingredient.bind(i, context)));
        else {
            var keys = new HashMap<String,Ingredient>();
            definition.key().forEach((key, raw) -> keys.put(key, Ingredient.bind(raw, context)));
            for (String row : pattern) for (char symbol : row.toCharArray()) inputs.add(keys.get(String.valueOf(symbol)));
        }
        slots = inputs.toArray(Ingredient[]::new);
    }

    public CraftingDefinition definition() { return definition; }
    public int width() { return width; }
    public Ingredient[] slots() { return slots.clone(); }
    public List<Optional<SlotDisplay>> displays() {
        return Arrays.stream(slots).map(i -> Optional.ofNullable(i).map(Ingredient::display)).toList();
    }
    public boolean matches(CraftingInput input, World world) {
        if (this == REPAIR) return NativeRecipes.repair(input, world) != null;
        var projected = original != null ? original : CraftingPacks.projection(this);
        if (projected != null && input.grid().getEventHandler() instanceof net.minecraft.MITEContainerCrafting menu
                && menu.isRecipeForbidden(projected)) return false;
        return matchesGrid(input, world);
    }
    public boolean matchesGrid(CraftingInput input, World world) {
        if (this == REPAIR) return NativeRecipes.repair(input, world) != null;
        if (original != null) return original.matches(input.grid(), world);
        return width == 0 ? RecipeMatcher.shapeless(input.grid(), slots) : RecipeMatcher.shaped(input.grid(), slots, width);
    }
    public ItemStack result() {
        if (this == REPAIR) return null;
        if (original != null) {
            var result = original.getRecipeOutput();
            return result == null ? null : result.copy();
        }
        return output.copy();
    }
    public ItemStack assemble(CraftingInput input) {
        if (this == REPAIR) {
            var repair = NativeRecipes.repair(input, null);
            return repair == null ? null : repair.item_stack.copy();
        }
        if (original == null) return result();
        var result = original.getCraftingResult(input.grid());
        return result == null || result.item_stack == null ? null : result.item_stack.copy();
    }
    public RecipeType<CraftingRecipe> getType() { return RecipeType.CRAFTING; }
    public RecipeSerializer<CraftingRecipe> getSerializer() { return definition == null ? NATIVE : width == 0 ? SHAPELESS : SHAPED; }
}
