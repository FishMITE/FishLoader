package net.minecraft.world.item.crafting;

import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.core.component.DataComponentPatch;
import com.mojang.serialization.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.util.ExtraCodecs;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ICondition.IContext;
import net.neoforged.neoforge.common.crafting.*;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public final class Ingredient implements java.util.function.Predicate<ItemStack> {
    public static final StreamCodec<RegistryFriendlyByteBuf, Ingredient> CONTENTS_STREAM_CODEC = RegistryFriendlyByteBuf.nested(IngredientCodecs.streamCodec(ByteBufCodecs.holderSet(Registries.ITEM)
        .map(Ingredient::new, i -> i.getValuesForSync())));
    public static final StreamCodec<RegistryFriendlyByteBuf, Optional<Ingredient>> OPTIONAL_CONTENTS_STREAM_CODEC = net.neoforged.neoforge.common.crafting.IngredientCodecs.optionalStreamCodec(ByteBufCodecs.holderSet(Registries.ITEM)
        .map(
            ingredient -> ingredient.size() == 0 ? Optional.empty() : Optional.of(new Ingredient((HolderSet<Item>)ingredient)),
            ingredient -> ingredient.map(Ingredient::getValuesForSync).orElse(HolderSet.empty())
        ));
    public static final Codec<HolderSet<Item>> NON_AIR_HOLDER_SET_CODEC = RegistryCodecs.holderSet(Registries.ITEM);
    public static final Codec<Ingredient> CODEC = net.neoforged.neoforge.common.crafting.IngredientCodecs.codec(ExtraCodecs.nonEmptyHolderSet(NON_AIR_HOLDER_SET_CODEC).xmap(Ingredient::new, i -> i.values));
    private final HolderSet<Item> values;
    private net.neoforged.neoforge.common.crafting.ICustomIngredient customIngredient = null;
    private java.util.List<Holder<Item>> customIngredientValues;

    private Ingredient(HolderSet<Item> values) {
        //Neo: Skip validating holderset contents for holdersets if they are not immediately resolvable
        if (values.isImmediatelyResolvable())
        values.unwrap().ifRight(directValues -> {
            if (directValues.isEmpty()) {
                throw new UnsupportedOperationException("Ingredients can't be empty");
            }

            if (directValues.stream().anyMatch(item -> item.is(Identifier.withDefaultNamespace("air")))) {
                throw new UnsupportedOperationException("Ingredient can't contain air");
            }
        });
        this.values = values;
    }

    public Ingredient(net.neoforged.neoforge.common.crafting.ICustomIngredient customIngredient) {
        this.values = HolderSet.empty();
        this.customIngredient = customIngredient;
    }

    public static boolean testOptionalIngredient(Optional<Ingredient> ingredient, ItemStack stack) {
        return ingredient.<Boolean>map(value -> value.test(stack)).orElseGet(() -> stack == null || stack.stackSize <= 0);
    }

    @Deprecated
    public Stream<Holder<Item>> items() {
        // Neo: defer to custom ingredient if present
        if (this.customIngredient != null) {
            return this.updateCustomIngredientValues().stream();
        }
        return this.values.stream();
    }

    public boolean isEmpty() {
        // Neo: defer to custom ingredient if present
        if (this.customIngredient != null) {
            return this.updateCustomIngredientValues().isEmpty();
        }
        return this.values.size() == 0;
    }

    public boolean test(ItemStack input) {
        // Neo: defer to custom ingredient if present
        if (this.customIngredient != null) {
            return this.customIngredient.test(input);
        }
        return input != null && input.stackSize > 0 && this.values.contains(ITEM.wrapAsHolder(input.getItem()));
    }

    public boolean acceptsItem(Holder<Item> item) {
        // Neo: defer to custom ingredient if present
        if (this.customIngredient != null) {
            return this.updateCustomIngredientValues().contains(item);
        }
        return this.values.contains(item);
    }

    @Override
    public boolean equals(Object o) {
        // Neo: check custom ingredient
        return o instanceof Ingredient other ? Objects.equals(this.customIngredient, other.customIngredient) && Objects.equals(this.values, other.values) : false;
    }

    @Override
    public int hashCode() {
        // Neo: defer to custom ingredient if present
        if (this.customIngredient != null) {
            return this.customIngredient.hashCode();
        }
        return this.values.hashCode();
    }

    /// Neo: Retrieves the underlying values of this ingredient.
    /// If this is a [custom ingredient][#isCustom], an exception is thrown.
    public HolderSet<Item> getValues() {
        if (this.isCustom()) {
            throw new IllegalStateException("Cannot retrieve values from custom ingredient!");
        }
        return this.values;
    }

    /// Neo: Retrieves the holder set to use for syncing [simple][#isSimple()] ingredients
    private HolderSet<Item> getValuesForSync() {
        if (this.isCustom()) {
            return HolderSet.direct(this.items().toList());
        }
        return this.values;
    }

    /// Neo: {@return whether this is a simple ingredient}
    public boolean isSimple() {
        return this.customIngredient == null || this.customIngredient.isSimple();
    }

    /// Neo: {@return the backing custom ingredient}
    public net.neoforged.neoforge.common.crafting.ICustomIngredient getCustomIngredient() {
        return this.customIngredient;
    }

    /// Neo: {@return whether this ingredient is backed by a custom ingredient}
    public boolean isCustom() {
        return this.customIngredient != null;
    }

    /// Neo: update the custom ingredient values
    private java.util.List<Holder<Item>> updateCustomIngredientValues() {
        if (this.customIngredientValues == null) {
            this.customIngredientValues = this.customIngredient.items().toList();
        }
        return this.customIngredientValues;
    }

    static Ingredient bind(org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient raw, IContext context) {
        if (raw.custom() != null) return IngredientComponents.readBound(raw.custom(), CODEC);
        if (raw.tag()) {
            var key = TagKey.create(ITEM.key(), raw.choices().getFirst());
            return of(context == IContext.EMPTY ? ITEM.getOrThrow(key) : context.registries().getOrThrow(key));
        }
        return of(HolderSet.direct(raw.choices().stream().map(id -> ITEM.get(id).orElseThrow()).toList()));
    }

    public record Subtype(Identifier id, int subtype) implements ICustomIngredient {
        public static final IngredientType<Subtype> TYPE = new IngredientType<>(com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(b ->
                b.group(Identifier.CODEC.fieldOf("item").forGetter(Subtype::id),
                    Codec.intRange(0,32766).fieldOf("subtype").forGetter(Subtype::subtype)).apply(b,Subtype::new)));
        public boolean test(ItemStack stack) { return stack.getItem() == ITEM.getValueOrThrow(id) && stack.getItemSubtype()==subtype; }
        public Stream<Holder<Item>> items() { return Stream.of(ITEM.wrapAsHolder(ITEM.getValueOrThrow(id))); }
        public boolean isSimple() { return false; }
        public IngredientType<Subtype> getType() { return TYPE; }
        public SlotDisplay display() { return new SlotDisplay(List.of(new SlotDisplay.Entry(false,id,DataComponentPatch.EMPTY,1,subtype))); }
    }

    public static Ingredient of(Item... items) {
        return of(HolderSet.direct(ITEM::wrapAsHolder, items));
    }

    public static Ingredient of(Holder<Item> item) { return of(HolderSet.direct(item)); }

    @SafeVarargs
    public static Ingredient of(Holder<Item>... items) { return of(HolderSet.direct(items)); }

    public static Ingredient of(HolderSet<Item> values) { return new Ingredient(values); }

    public Optional<Holder<Item>> getSingleItem() {
        return values.size() == 1 ? Optional.of(values.get(0)) : Optional.empty();
    }

    public SlotDisplay display() {
        if (isCustom()) return customIngredient.display();
        return new SlotDisplay(items().map(h -> SlotDisplay.item(h.value(), DataComponentPatch.EMPTY)).toList());
    }
}
