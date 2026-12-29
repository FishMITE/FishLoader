package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

public final class SetEnchantmentsFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetEnchantmentsFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Codec.unboundedMap(Identifier.CODEC, NumberProviders.CODEC).optionalFieldOf("enchantments", Map.of()).forGetter(f -> f.enchantments),
            Codec.BOOL.optionalFieldOf("add", false).forGetter(f -> f.add)
    )).apply(i, SetEnchantmentsFunction::new));

    private final Map<Identifier, NumberProvider> enchantments;
    private final boolean add;

    private SetEnchantmentsFunction(List<LootItemCondition> conditions, Map<Identifier, NumberProvider> enchantments, boolean add) {
        super(conditions);
        this.enchantments = Map.copyOf(enchantments);
        this.add = add;
    }

    public static Builder setEnchantments() { return new Builder(false); }
    public static Builder setEnchantments(boolean add) { return new Builder(add); }

    public static final class Builder extends LootItemConditionalFunction.Builder<Builder> {
        private final Map<Identifier, NumberProvider> map = new LinkedHashMap<>();
        private final boolean add;
        Builder(boolean add) { this.add = add; }
        public Builder withEnchantment(Identifier id, NumberProvider level) { map.put(id, level); return this; }
        @Override protected Builder getThis() { return this; }
        @Override public LootItemFunction build() { return new SetEnchantmentsFunction(getConditions(), map, add); }
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, enchantments, add);
    }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, LootContext context,
                             Map<Identifier, NumberProvider> enchantments, boolean add) {
            if (stack == null || enchantments.isEmpty()) return stack;
            if (stack.getItem() == Item.book) {
                ((IItemStackExtension) (Object) stack).changeItemPreservingComponents(Item.enchantedBook);
            }
            boolean stored = stack.getItem() == Item.enchantedBook;
            for (var entry : enchantments.entrySet()) {
                var id = entry.getKey();
                int level = entry.getValue().getInt(context);
                var current = EnchantmentHelper.getDataEnchantments(stack, stored);
                int next = (int) Math.clamp((add ? (long) current.level(id) : 0L) + level, 0, Short.MAX_VALUE);
                if (next == current.level(id)) continue;
                if (next > 0 && BuiltInRegistries.ENCHANTMENT.getValue(id) != null) {
                    next = ((net.neoforged.neoforge.common.extensions.IItemExtension) stack.getItem())
                            .applyEnchantments(stack, BuiltInRegistries.ENCHANTMENT.getValue(id), next);
                    if (next <= 0) continue;
                } else if (next > current.level(id)) {
                    EnchantmentHelper.apply(context.getResolver(), stack, id, next);
                    continue;
                }
                EnchantmentHelper.setDataEnchantments(stack, stored, current.with(id, next));
            }
            return stack;
        }
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<LootContextParam<?>>();
        for (var p : enchantments.values()) set.addAll(p.getReferencedContextParams());
        return set;
    }

    @Override public LootItemFunctionType<SetEnchantmentsFunction> getType() { return LootRegistries.SET_ENCHANTMENTS; }
}
