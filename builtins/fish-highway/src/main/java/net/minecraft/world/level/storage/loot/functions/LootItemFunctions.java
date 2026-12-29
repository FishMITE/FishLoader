package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;

public final class LootItemFunctions {
    private LootItemFunctions() {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final BiFunction RAW_IDENTITY = (stack, ctx) -> stack;
    @SuppressWarnings("unchecked")
    public static final BiFunction<ItemStack, LootContext, ItemStack> IDENTITY = RAW_IDENTITY;

    public static final Codec<LootItemFunction> TYPED_CODEC = Codec.lazyInitialized(() ->
            LootRegistries.FUNCTION_TYPE.byNameCodec().dispatch("function", LootItemFunction::getType, LootItemFunctionType::codec));

    public static final Codec<LootItemFunction> ROOT_CODEC = TYPED_CODEC;

    public static BiFunction<ItemStack, LootContext, ItemStack> compose(List<? extends BiFunction<ItemStack, LootContext, ItemStack>> functions) {
        return switch (functions.size()) {
            case 0 -> IDENTITY;
            case 1 -> functions.getFirst();
            case 2 -> {
                var a = functions.get(0);
                var b = functions.get(1);
                yield (stack, ctx) -> b.apply(a.apply(stack, ctx), ctx);
            }
            default -> (stack, ctx) -> {
                for (var fn : functions) stack = fn.apply(stack, ctx);
                return stack;
            };
        };
    }
}
