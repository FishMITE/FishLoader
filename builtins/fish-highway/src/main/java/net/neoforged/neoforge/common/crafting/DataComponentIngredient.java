package net.neoforged.neoforge.common.crafting;

import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.codec.RegistryCodecs;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public record DataComponentIngredient(HolderSet<Item> itemSet, DataComponentPatch components,
                                      boolean componentsExhaustive) implements ICustomIngredient {
    public static final MapCodec<DataComponentIngredient> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            RegistryCodecs.homogeneousList(ITEM.key()).fieldOf("items").forGetter(DataComponentIngredient::itemSet),
            IngredientComponents.CODEC.fieldOf("components").forGetter(DataComponentIngredient::components),
            Codec.BOOL.optionalFieldOf("strict", false).forGetter(DataComponentIngredient::componentsExhaustive)
    ).apply(b, DataComponentIngredient::new));
    public static final IngredientType<DataComponentIngredient> TYPE = new IngredientType<>(CODEC);
    public IngredientType<DataComponentIngredient> getType() { return TYPE; }
    public boolean isSimple() { return false; }
    public Stream<Holder<Item>> items() { return itemSet.stream(); }
    public boolean test(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && itemSet.contains(ITEM.wrapAsHolder(stack.getItem()))
                && IngredientComponents.matches(components, stack.getComponents(), componentsExhaustive);
    }
    public static Ingredient of(boolean strict, ItemStack stack) {
        return of(strict, stack.getComponents(), stack.getItem());
    }
    public static <T> Ingredient of(boolean strict, DataComponentType<? super T> type, T value, Item... values) {
        return of(strict, DataComponentPatch.builder().set(type, value).build(), values);
    }
    public static Ingredient of(boolean strict, DataComponentMap map, Item... values) {
        return of(strict, IngredientComponents.copy(map), values);
    }
    public static Ingredient of(boolean strict, DataComponentPatch patch, Item... values) {
        return of(strict, patch, HolderSet.direct(Stream.of(values).map(ITEM::wrapAsHolder).toList()));
    }
    public static Ingredient of(boolean strict, DataComponentPatch patch, HolderSet<Item> values) {
        return new DataComponentIngredient(values, patch, strict).toVanilla();
    }
    public SlotDisplay display() {
        return new SlotDisplay(items().map(h -> SlotDisplay.item(h.value(), components)).toList());
    }
}
