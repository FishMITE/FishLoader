package net.neoforged.neoforge.common.crafting;

import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.advancements.criterion.DataComponentMatchers;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.codec.RegistryCodecs;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public record DataComponentIngredient(HolderSet<Item> itemSet, DataComponentPatch components,
                                      boolean componentsExhaustive, DataComponentMatchers predicates) implements ICustomIngredient {
    public DataComponentIngredient(HolderSet<Item> items, DataComponentPatch components, boolean strict) {
        this(items, components, strict, DataComponentMatchers.ANY);
    }

    public DataComponentIngredient {
        if (!predicates.exact().isEmpty()) throw new IllegalArgumentException("Use the component patch for exact matches");
    }

    public static final MapCodec<DataComponentIngredient> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            RegistryCodecs.homogeneousList(ITEM.key()).fieldOf("items").forGetter(DataComponentIngredient::itemSet),
            IngredientComponents.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(DataComponentIngredient::components),
            Codec.BOOL.optionalFieldOf("strict", false).forGetter(DataComponentIngredient::componentsExhaustive),
            DataComponentMatchers.PREDICATES.optionalFieldOf("predicates", DataComponentMatchers.ANY)
                    .forGetter(DataComponentIngredient::predicates)
    ).apply(b, DataComponentIngredient::new));
    public static final IngredientType<DataComponentIngredient> TYPE = new IngredientType<>(CODEC,
            StreamCodec.composite(ByteBufCodecs.holderSet(ITEM.key()), DataComponentIngredient::itemSet,
                    IngredientComponents.STREAM_CODEC, DataComponentIngredient::components,
                    ByteBufCodecs.BOOL, DataComponentIngredient::componentsExhaustive,
                    IngredientComponents.PREDICATE_STREAM_CODEC, DataComponentIngredient::predicates,
                    DataComponentIngredient::new));
    public IngredientType<DataComponentIngredient> getType() { return TYPE; }
    public boolean isSimple() { return false; }
    public Stream<Holder<Item>> items() { return itemSet.stream(); }
    public boolean test(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && itemSet.contains(ITEM.wrapAsHolder(stack.getItem()))
                && IngredientComponents.matchesPatch(components, stack.getComponents(), componentsExhaustive, predicates)
                && (predicates.isEmpty() || predicates.test(stack, HighwayResourceReload.currentRegistries()));
    }
    public static Ingredient of(DataComponentMatchers matchers, Item... items) {
        return new DataComponentIngredient(HolderSet.direct(Stream.of(items).map(ITEM::wrapAsHolder).toList()),
                matchers.exact().asPatch(), false, new DataComponentMatchers(DataComponentExactPredicate.EMPTY, matchers.partial())).toVanilla();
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
