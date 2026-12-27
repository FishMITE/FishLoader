package net.minecraft.world.item.crafting;

import com.mojang.serialization.*;
import com.mojang.datafixers.util.Either;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.crafting.*;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import static net.neoforged.neoforge.registries.NeoForgeRegistries.INGREDIENT_TYPES;

public final class Ingredient {
    private final ICustomIngredient custom;
    private final List<Holder<Item>> choices;
    private final Either<String,List<Identifier>> source;

    public Ingredient(ICustomIngredient custom) {
        this.custom = Objects.requireNonNull(custom);
        if (custom.items().findAny().isEmpty()) throw new IllegalArgumentException("Empty custom ingredient");
        choices = null;
        source = null;
    }

    private Ingredient(Either<String,List<Identifier>> source) {
        this.source = source;
        custom = null;
        choices = source.map(s -> {
            if (!s.startsWith("#")) return holders(List.of(Identifier.parse(s)));
            var key = TagKey.create(ITEM.key(), Identifier.parse(s.substring(1)));
            return ITEM.getTag(key).orElseThrow(() -> new IllegalArgumentException("Missing " + key))
                    .stream().<Holder<Item>>map(h -> h).toList();
        }, Ingredient::holders);
        if (choices.isEmpty()) throw new IllegalArgumentException("Empty ingredient " + source);
    }

    private static List<Holder<Item>> holders(List<Identifier> ids) {
        return ids.stream().distinct().<Holder<Item>>map(id -> ITEM.getHolder(id)
                .orElseThrow(() -> new IllegalArgumentException("Missing item " + id))).toList();
    }

    @SuppressWarnings("unchecked")
    private static MapCodec<? extends ICustomIngredient> codec(IngredientType<?> type) {
        var codec = (MapCodec<ICustomIngredient>) type.codec();
        return codec.validate(value -> value.getType() == type ? DataResult.success(value)
                : DataResult.error(() -> "Mismatched ingredient type"));
    }

    private static final Codec<ICustomIngredient> CUSTOM = INGREDIENT_TYPES.byNameCodec()
            .dispatch("neoforge:ingredient_type", ICustomIngredient::getType, Ingredient::codec);
    public static final Codec<Ingredient> CODEC = Codec.either(CUSTOM,
            Codec.either(Codec.STRING, Identifier.CODEC.listOf())).xmap(
            v -> v.map(Ingredient::new, Ingredient::new),
            i -> i.isCustom() ? Either.left(i.custom) : Either.right(i.source));

    public boolean isCustom() { return custom != null; }
    public ICustomIngredient getCustomIngredient() { return custom; }
    public boolean isSimple() { return custom == null || custom.isSimple(); }
    public Stream<Holder<Item>> items() { return custom == null ? choices.stream() : custom.items().distinct(); }
    public boolean test(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) return false;
        return custom == null ? choices.stream().anyMatch(h -> h.value() == stack.getItem()) : custom.test(stack);
    }
    @Override public boolean equals(Object o) {
        return o instanceof Ingredient i && Objects.equals(custom, i.custom) && Objects.equals(source, i.source);
    }
    @Override public int hashCode() { return Objects.hash(custom, source); }
}
