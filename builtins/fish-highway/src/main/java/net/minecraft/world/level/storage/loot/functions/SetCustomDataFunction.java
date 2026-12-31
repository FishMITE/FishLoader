package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.advancements.predicates.NbtPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SetCustomDataFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetCustomDataFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
            Codec.STRING.fieldOf("tag").forGetter(f -> f.tag)
    ).apply(i, SetCustomDataFunction::new));

    private final String tag;

    private SetCustomDataFunction(List<LootItemCondition> conditions, String tag) {
        super(conditions);
        this.tag = tag;
    }

    public static LootItemConditionalFunction.Builder<?> setCustomData(String snbt) {
        return simpleBuilder(c -> new SetCustomDataFunction(c, snbt));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, tag);
    }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, String tag) {
            if (stack == null) return null;
            var parsed = NbtPredicate.parseCompound(tag);
            if (parsed == null) return stack;
            var holder = (MutableDataComponentHolder) stack;
            var existing = holder.get(DataComponents.CUSTOM_DATA);
            var merged = existing != null ? existing.copyTag() : new net.minecraft.NBTTagCompound();
            for (Object obj : parsed.getTags()) {
                var child = (net.minecraft.NBTBase) obj;
                merged.setTag(child.getName(), child);
            }
            holder.set(DataComponents.CUSTOM_DATA, CustomData.of(merged));
            return stack;
        }
    }

    @Override public LootItemFunctionType<SetCustomDataFunction> getType() { return LootRegistries.SET_CUSTOM_DATA; }
}
