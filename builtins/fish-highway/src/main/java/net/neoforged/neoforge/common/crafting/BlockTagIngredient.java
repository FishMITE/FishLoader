package net.neoforged.neoforge.common.crafting;

import com.mojang.serialization.MapCodec;
import java.util.stream.Stream;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import static net.minecraft.core.registries.BuiltInRegistries.*;

public record BlockTagIngredient(TagKey<Block> getTag) implements ICustomIngredient {
    public static final MapCodec<BlockTagIngredient> CODEC = Identifier.CODEC.fieldOf("tag").xmap(
            id -> new BlockTagIngredient(TagKey.create(BLOCK.key(), id)), i -> i.getTag.identifier());
    public static final IngredientType<BlockTagIngredient> TYPE = new IngredientType<>(CODEC);
    public IngredientType<BlockTagIngredient> getType() { return TYPE; }
    public boolean isSimple() { return true; }
    public Stream<Holder<Item>> items() {
        return BLOCK.getTag(getTag).stream().flatMap(set -> set.stream())
                .map(h -> Item.itemsList[h.value().blockID]).filter(java.util.Objects::nonNull).map(ITEM::wrapAsHolder);
    }
    public boolean test(ItemStack stack) { return stack != null && items().anyMatch(h -> h.value() == stack.getItem()); }
}
