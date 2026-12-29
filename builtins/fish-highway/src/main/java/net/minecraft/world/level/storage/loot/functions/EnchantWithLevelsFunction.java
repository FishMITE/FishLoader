package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.advancements.criterion.PredicateTargets;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentDefinition;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.*;
import net.neoforged.neoforge.common.extensions.IEnchantmentExtension;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

public final class EnchantWithLevelsFunction extends LootItemConditionalFunction {
    public static final MapCodec<EnchantWithLevelsFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            NumberProviders.CODEC.fieldOf("levels").forGetter(f -> f.levels),
            PredicateTargets.CODEC.optionalFieldOf("options").forGetter(f -> f.options)
    )).apply(i, EnchantWithLevelsFunction::new));

    private final NumberProvider levels;
    private final Optional<PredicateTargets> options;

    private EnchantWithLevelsFunction(List<LootItemCondition> conditions, NumberProvider levels,
                                      Optional<PredicateTargets> options) {
        super(conditions);
        this.levels = levels;
        this.options = options;
    }

    public static LootItemConditionalFunction.Builder<?> enchantWithLevels(NumberProvider levels) {
        return simpleBuilder(c -> new EnchantWithLevelsFunction(c, levels, Optional.empty()));
    }

    public static LootItemConditionalFunction.Builder<?> enchantWithLevels(NumberProvider levels, PredicateTargets options) {
        return simpleBuilder(c -> new EnchantWithLevelsFunction(c, levels, Optional.of(options)));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, levels, options);
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return levels.getReferencedContextParams(); }
    @Override public LootItemFunctionType<EnchantWithLevelsFunction> getType() { return LootRegistries.ENCHANT_WITH_LEVELS; }

    private static final class Runtime {
        private record Choice(Identifier id, int level, int weight,
                              net.minecraft.Enchantment legacy, EnchantmentDefinition def) {
            boolean ranked() { return legacy == null ? def.maxLevel() > 1 : legacy.hasLevels(); }
            int cost() {
                if (legacy == null) return def.minimumCost(level);
                return ranked() ? legacy.getMinEnchantmentLevelsCost(level) : legacy.getMinEnchantmentLevelsCost();
            }
        }

        static ItemStack run(ItemStack stack, LootContext context,
                             NumberProvider levels, Optional<PredicateTargets> options) {
            if (stack == null) return null;
            int power = Math.max(1, levels.getInt(context));
            var rand = new Random(context.getRandom().nextLong());
            var lookup = context.getResolver();
            if (options.isEmpty()) {
                var rolled = EnchantmentHelper.rollTable(lookup, stack, power, rand);
                if (rolled != null) return rolled;
            }
            return rollFiltered(lookup, stack, power, rand, options);
        }

        private static ItemStack rollFiltered(HolderLookup.Provider lookup, ItemStack input, int power,
                                              Random random, Optional<PredicateTargets> options) {
            if (input.stackSize != 1 || power <= 0) return input;
            boolean book = input.getItem() == Item.book;
            var defs = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
            int remaining = Math.max(1, (int) (power * (1.0F + (random.nextFloat() - 0.5F) * 0.5F)));
            var picks = new ArrayList<Choice>();
            do {
                var pool = new ArrayList<Choice>();
                if (defs != null) {
                    for (var id : defs.keySet()) {
                        var def = defs.getValue(id);
                        if (def == null) continue;
                        if (options.isPresent() && !options.get().matches(defs, id)) continue;
                        if (!book && !EnchantmentHelper.supports(def, input, true)) continue;
                        if (def.minimumCost(1) > power * 1.25F) continue;
                        int rank = def.levelForCost(remaining);
                        if (rank > 0) pool.add(new Choice(id, rank, Math.max(1, def.effectiveWeight()), null, def));
                    }
                }
                for (var legacy : BuiltInRegistries.ENCHANTMENT) {
                    var id = BuiltInRegistries.ENCHANTMENT.getKey(legacy);
                    if (id == null || legacy.getWeight() <= 0) continue;
                    if (options.isPresent() && !options.get().matches(BuiltInRegistries.ENCHANTMENT, id)) continue;
                    if (!book && !((IEnchantmentExtension) legacy).canApplyAtEnchantingTable(input)) continue;
                    int rank = legacy.hasLevels() ? legacy.getNumLevels() : 1;
                    while (rank > 0 && (legacy.hasLevels() ? legacy.getMinEnchantmentLevelsCost(rank)
                            : legacy.getMinEnchantmentLevelsCost()) > remaining) rank--;
                    if (rank > 0) pool.add(new Choice(id, rank, legacy.getWeight(), legacy, null));
                }
                pool.removeIf(candidate -> picks.stream().anyMatch(old -> !EnchantmentHelper.compatible(lookup, candidate.id, old.id)));
                if (pool.isEmpty()) break;
                long totalWeight = pool.stream().mapToLong(Choice::weight).sum();
                long roll = random.nextLong(totalWeight);
                for (var choice : pool) {
                    roll -= choice.weight;
                    if (roll >= 0) continue;
                    if (picks.size() < 2 && pool.size() > 1 && choice.ranked() && random.nextInt(2) == 0) {
                        choice = new Choice(choice.id, random.nextInt(choice.level) + 1, choice.weight,
                                choice.legacy, choice.def);
                    }
                    picks.add(choice);
                    remaining -= choice.cost() + 5;
                    break;
                }
            } while (remaining >= 5 && picks.size() < 3);
            if (picks.isEmpty()) return input;
            var result = input.copy();
            if (book) ((IItemStackExtension) (Object) result).changeItemPreservingComponents(Item.enchantedBook);
            Collections.shuffle(picks, random);
            for (var pick : picks) {
                if (pick.legacy == null) {
                    EnchantmentHelper.apply(lookup, result, pick.id, pick.level);
                } else if (book) {
                    Item.enchantedBook.addEnchantment(result, new net.minecraft.EnchantmentData(pick.legacy, pick.level));
                } else {
                    EnchantmentHelper.addNative(result, pick.legacy, pick.level);
                }
                if (book) break;
            }
            return result;
        }
    }
}
