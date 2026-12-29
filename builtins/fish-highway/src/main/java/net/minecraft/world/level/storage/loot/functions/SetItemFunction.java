package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

public final class SetItemFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetItemFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
            Identifier.CODEC.fieldOf("item").forGetter(f -> f.item)
    ).apply(i, SetItemFunction::new));

    private final Identifier item;

    private SetItemFunction(List<LootItemCondition> conditions, Identifier item) {
        super(conditions);
        this.item = item;
    }

    public static LootItemConditionalFunction.Builder<?> setItem(Identifier item) {
        return simpleBuilder(c -> new SetItemFunction(c, item));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, item);
    }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, Identifier item) {
            if (stack == null) return null;
            var next = BuiltInRegistries.ITEM.getValueOrThrow(item);
            ((IItemStackExtension) (Object) stack).changeItemPreservingComponents(next);
            return stack;
        }
    }

    @Override public LootItemFunctionType<SetItemFunction> getType() { return LootRegistries.SET_ITEM; }
}
