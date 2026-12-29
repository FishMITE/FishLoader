package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.*;

public final class SetItemDamageFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetItemDamageFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            NumberProviders.CODEC.fieldOf("damage").forGetter(f -> f.damage),
            Codec.BOOL.optionalFieldOf("add", false).forGetter(f -> f.add)
    )).apply(i, SetItemDamageFunction::new));

    private final NumberProvider damage;
    private final boolean add;

    private SetItemDamageFunction(List<LootItemCondition> conditions, NumberProvider damage, boolean add) {
        super(conditions);
        this.damage = damage;
        this.add = add;
    }

    public static LootItemConditionalFunction.Builder<?> setDamage(NumberProvider value) {
        return setDamage(value, false);
    }
    public static LootItemConditionalFunction.Builder<?> setDamage(NumberProvider value, boolean add) {
        return simpleBuilder(c -> new SetItemDamageFunction(c, value, add));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null || !stack.isItemStackDamageable()) return stack;
        int max = stack.getMaxDamage();
        if (max <= 0) return stack;
        float ratio = add ? (1.0F - (float) stack.getItemDamage() / max) + damage.getFloat(context) : damage.getFloat(context);
        ratio = Math.max(0.0F, Math.min(1.0F, ratio));
        int newDamage = Math.round((1.0F - ratio) * max);
        stack.setItemDamage(Math.max(0, Math.min(max, newDamage)));
        return stack;
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return damage.getReferencedContextParams(); }
    @Override public LootItemFunctionType<SetItemDamageFunction> getType() { return LootRegistries.SET_DAMAGE; }
}
