package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.advancements.criterion.PredicateTargets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentDefinition;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

public final class EnchantRandomlyFunction extends LootItemConditionalFunction {
    public static final MapCodec<EnchantRandomlyFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            PredicateTargets.CODEC.optionalFieldOf("options").forGetter(f -> f.options),
            Codec.BOOL.optionalFieldOf("only_compatible", true).forGetter(f -> f.onlyCompatible)
    )).apply(i, EnchantRandomlyFunction::new));

    private final Optional<PredicateTargets> options;
    private final boolean onlyCompatible;

    private EnchantRandomlyFunction(List<LootItemCondition> conditions, Optional<PredicateTargets> options, boolean onlyCompatible) {
        super(conditions);
        this.options = options;
        this.onlyCompatible = onlyCompatible;
    }

    public static LootItemConditionalFunction.Builder<?> randomApplicableEnchantment() {
        return simpleBuilder(c -> new EnchantRandomlyFunction(c, Optional.empty(), true));
    }

    public static LootItemConditionalFunction.Builder<?> randomEnchantment(PredicateTargets options, boolean onlyCompatible) {
        return simpleBuilder(c -> new EnchantRandomlyFunction(c, Optional.of(options), onlyCompatible));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, options, onlyCompatible);
    }

    private static final class Runtime {
        private record Candidate(Identifier id, net.minecraft.Enchantment legacy, EnchantmentDefinition def) {}

        static ItemStack run(ItemStack stack, LootContext context,
                             Optional<PredicateTargets> options, boolean onlyCompatible) {
            if (stack == null) return null;
            boolean book = stack.getItem() == Item.book;
            var candidates = new ArrayList<Candidate>();
            for (var ench : BuiltInRegistries.ENCHANTMENT) {
                var key = BuiltInRegistries.ENCHANTMENT.getKey(ench);
                if (options.isPresent() && !options.get().matches(BuiltInRegistries.ENCHANTMENT, key)) continue;
                if (!onlyCompatible || book || ench.canEnchantItem(stack.getItem())) {
                    candidates.add(new Candidate(key, ench, null));
                }
            }
            var lookup = context.getResolver();
            var defs = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
            if (defs != null) {
                for (var key : defs.keySet()) {
                    var def = defs.getValue(key);
                    if (def == null) continue;
                    if (options.isPresent() && !options.get().matches(defs, key)) continue;
                    if (!onlyCompatible || book || EnchantmentHelper.supports(def, stack, false)) {
                        candidates.add(new Candidate(key, null, def));
                    }
                }
            }
            if (candidates.isEmpty()) return stack;
            var chosen = candidates.get(context.getRandom().nextInt(candidates.size()));
            if (chosen.legacy != null) {
                int level = chosen.legacy.hasLevels() ? 1 + context.getRandom().nextInt(chosen.legacy.getNumLevels()) : 1;
                if (book) {
                    ((IItemStackExtension) (Object) stack).changeItemPreservingComponents(Item.enchantedBook);
                    Item.enchantedBook.addEnchantment(stack, new net.minecraft.EnchantmentData(chosen.legacy, level));
                } else {
                    stack.addEnchantment(chosen.legacy, level);
                }
            } else {
                int level = chosen.def.maxLevel() > 1 ? 1 + context.getRandom().nextInt(chosen.def.maxLevel()) : 1;
                if (book) {
                    ((IItemStackExtension) (Object) stack).changeItemPreservingComponents(Item.enchantedBook);
                }
                EnchantmentHelper.apply(lookup, stack, chosen.id, level);
            }
            return stack;
        }
    }

    @Override public LootItemFunctionType<EnchantRandomlyFunction> getType() { return LootRegistries.ENCHANT_RANDOMLY; }
}
