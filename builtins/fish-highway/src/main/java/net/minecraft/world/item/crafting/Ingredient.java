package net.minecraft.world.item.crafting;

import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.core.component.DataComponentPatch;
import com.mojang.serialization.*;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import java.io.IOException;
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

    static Ingredient bind(org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient raw) {
        if (raw.custom() != null) return IngredientComponents.readBound(raw.custom(), CODEC);
        return new Ingredient(raw.tag() ? Either.left("#" + raw.choices().getFirst()) : Either.right(raw.choices()));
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
        return new Ingredient(Either.right(Arrays.stream(items).map(i -> ITEM.getResourceKeyOrThrow(i).identifier()).toList()));
    }
    public static Ingredient of(TagKey<Item> tag) { return new Ingredient(Either.left("#" + tag.identifier())); }

    public static final StreamCodec<RegistryFriendlyByteBuf,Ingredient> STREAM_CODEC = RegistryFriendlyByteBuf.nested(StreamCodec.of((buf, value) -> {
        ByteBufCodecs.BOOL.encode(buf, value.isCustom());
        if (!value.isCustom()) {
            ByteBufCodecs.fromCodecWithRegistries(CODEC).encode(buf, value);
        } else {
            var type = value.custom.getType();
            buf.writeIdentifier(INGREDIENT_TYPES.getResourceKeyOrThrow(type).identifier());
            writeCustom(buf, type, value.custom);
        }
    }, buf -> {
        if (!ByteBufCodecs.BOOL.decode(buf)) return ByteBufCodecs.fromCodecWithRegistries(CODEC).decode(buf);
        var type = INGREDIENT_TYPES.getValueOrThrow(buf.readIdentifier());
        if (!(type.streamCodec().decode(buf) instanceof ICustomIngredient custom) || custom.getType() != type)
            throw new IOException("Mismatched ingredient type");
        return custom.toVanilla();
    }));
    public static final StreamCodec<RegistryFriendlyByteBuf,Optional<Ingredient>> OPTIONAL_STREAM_CODEC =
            ByteBufCodecs.optional(STREAM_CODEC);

    @SuppressWarnings("unchecked")
    private static <T> void writeCustom(RegistryFriendlyByteBuf buf, IngredientType<T> type, ICustomIngredient value)
            throws IOException {
        type.streamCodec().encode(buf, (T)value);
    }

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
    public SlotDisplay display() {
        if (isCustom()) return custom.display();
        return new SlotDisplay(items().map(h -> SlotDisplay.item(h.value(), DataComponentPatch.EMPTY)).toList());
    }
}
