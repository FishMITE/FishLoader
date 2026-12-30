package example;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.*;
import net.neoforged.neoforge.registries.DeferredRegister;

final class WorkshopRecipes {
    static final ResourceKey<Registry<Integer>> PRICES = ResourceKey.createRegistryKey(Identifier.parse("worldgen_example:price"));
    static final ResourceKey<Registry<Holder<Integer>>> OFFERS = ResourceKey.createRegistryKey(Identifier.parse("worldgen_example:offer"));
    static final RecipeType<Cut> CUTTING = new RecipeType<>() {};
    private static RecipeSerializer<Cut> cutter, secondCutter;
    private static final IngredientType<Batch> BATCH = new IngredientType<>(
            Codec.intRange(1,64).fieldOf("minimum").xmap(Batch::new, Batch::minimum));

    record Batch(int minimum) implements ICustomIngredient {
        public boolean isSimple() { return false; }
        public boolean test(ItemStack stack) {
            return stack.stackSize >= minimum && stack.getItem() == net.minecraft.Item.ingotCopper;
        }
        public java.util.stream.Stream<Holder<net.minecraft.Item>> items() {
            return java.util.stream.Stream.of(net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .get(Identifier.parse("mite:copper_ingot")).orElseThrow());
        }
        public IngredientType<Batch> getType() { return BATCH; }
    }

    record Cut(Holder<Holder<Integer>> offer, Ingredient ingredient, boolean alternate) implements Recipe<SingleRecipeInput> {
        public RecipeType<Cut> getType() { return CUTTING; }
        public RecipeSerializer<Cut> getSerializer() { return alternate ? secondCutter : cutter; }
        public boolean matches(SingleRecipeInput input, net.minecraft.World world) { return ingredient.test(input.item()); }
        public ItemStack assemble(SingleRecipeInput input) {
            return new ItemStack(net.minecraft.Item.copperNugget, offer.value().value());
        }
    }

    static void register(IEventBus bus) {
        var kinds = DeferredRegister.create(Registries.RECIPE_TYPE, "workshop");
        kinds.register("cutting", () -> CUTTING);
        kinds.register(bus);
        var ingredients = DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES, "workshop");
        ingredients.register("batch", () -> BATCH);
        ingredients.register(bus);
        var serializers = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "workshop");
        serializers.register("cut", () -> cutter = new RecipeSerializer<>(Codec.mapPair(
                RegistryFixedCodec.create(OFFERS).fieldOf("offer"), Ingredient.CODEC.fieldOf("ingredient"))
                .xmap(p -> new Cut(p.getFirst(), p.getSecond(), false), c -> Pair.of(c.offer(), c.ingredient()))));
        serializers.register("trim", () -> secondCutter = new RecipeSerializer<>(Codec.mapPair(
                RegistryFixedCodec.create(OFFERS).fieldOf("rate"), Ingredient.CODEC.fieldOf("input"))
                .xmap(p -> new Cut(p.getFirst(), p.getSecond(), true), c -> Pair.of(c.offer(), c.ingredient()))));
        serializers.register(bus);
    }
}
