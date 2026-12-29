package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class ReferenceFunction extends LootItemConditionalFunction {
    public static final MapCodec<ReferenceFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
            Identifier.CODEC.fieldOf("name").forGetter(f -> f.name)
    ).apply(i, ReferenceFunction::new));

    private final Identifier name;

    private ReferenceFunction(List<LootItemCondition> conditions, Identifier name) {
        super(conditions);
        this.name = name;
    }

    public static LootItemConditionalFunction.Builder<?> reference(Identifier name) {
        return simpleBuilder(c -> new ReferenceFunction(c, name));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        var modifier = context.lookupItemModifier(name).orElse(null);
        if (modifier == null) return stack;
        if (!context.pushVisitedElement(LootContext.LootDataType.MODIFIER, modifier)) return stack;
        try {
            return modifier.apply(stack, context);
        } finally {
            context.popVisitedElement(LootContext.LootDataType.MODIFIER, modifier);
        }
    }

    @Override public LootItemFunctionType<ReferenceFunction> getType() { return LootRegistries.REFERENCE_FUNCTION; }
}
