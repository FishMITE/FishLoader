package net.minecraft.world.item.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import java.util.Optional;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** One bottle and one batch catalyst. Subtype is the R196 potion value, not an effect id. */
public record BrewingRecipe(Ingredient bottle, Ingredient ingredient, int subtype, Identifier result,
                            int resultSubtype, int time, Optional<Identifier> remainder) implements Recipe<BrewingRecipe.Input> {
    public static final RecipeType<BrewingRecipe> TYPE = new RecipeType<>() {};
    public static final RecipeSerializer<BrewingRecipe> SERIALIZER = new RecipeSerializer<>(
            RecordCodecBuilder.<BrewingRecipe>mapCodec(i -> i.group(
                Ingredient.CODEC.fieldOf("bottle").forGetter(BrewingRecipe::bottle),
                Ingredient.CODEC.fieldOf("ingredient").forGetter(BrewingRecipe::ingredient),
                Codec.intRange(-1,32767).optionalFieldOf("subtype",-1).forGetter(BrewingRecipe::subtype),
                Identifier.CODEC.fieldOf("result").forGetter(BrewingRecipe::result),
                Codec.intRange(0,32767).optionalFieldOf("result_subtype",0).forGetter(BrewingRecipe::resultSubtype),
                Codec.intRange(1,32767).optionalFieldOf("time",400).forGetter(BrewingRecipe::time),
                Identifier.CODEC.optionalFieldOf("remainder").forGetter(BrewingRecipe::remainder)
            ).apply(i,BrewingRecipe::new)));

    public BrewingRecipe {
        ITEM.getValueOrThrow(result);
        remainder.ifPresent(ITEM::getValueOrThrow);
        if (time < 1 || time > 32767 || subtype < -1 || subtype > 32767 || resultSubtype < 0 || resultSubtype > 32767)
            throw new IllegalArgumentException("Invalid brewing parameters");
    }
    public static BrewingRecipe of(Ingredient bottle, Ingredient catalyst, Identifier output) {
        return new BrewingRecipe(bottle,catalyst,-1,output,0,400,Optional.empty());
    }
    public record Input(ItemStack bottle, ItemStack ingredient) implements RecipeInput {
        public int size() { return 2; }
        public ItemStack getItem(int slot) {
            return switch (slot) {
                case 0 -> bottle;
                case 1 -> ingredient;
                default -> throw new IndexOutOfBoundsException(slot);
            };
        }
    }
    public boolean uses(ItemStack stack) { return accepts(stack) || ingredient.test(stack); }
    public ItemStack displayResult() { return assemble(null); }
    public ItemStack remainingItem(Input input, int slot) {
        return slot == 1 && remainder.isPresent() ? new ItemStack(ITEM.getValueOrThrow(remainder.get())) : null;
    }
    public boolean accepts(ItemStack stack) {
        return bottle.test(stack) && (subtype == -1 || stack.getItemSubtype() == subtype);
    }
    public boolean matches(Input input, World world) {
        return accepts(input.bottle) && input.bottle.stackSize == 1 && ingredient.test(input.ingredient);
    }
    public ItemStack assemble(Input input) { return new ItemStack(ITEM.getValueOrThrow(result),1,resultSubtype); }
    public RecipeType<BrewingRecipe> getType() { return TYPE; }
    public RecipeSerializer<BrewingRecipe> getSerializer() { return SERIALIZER; }
}
