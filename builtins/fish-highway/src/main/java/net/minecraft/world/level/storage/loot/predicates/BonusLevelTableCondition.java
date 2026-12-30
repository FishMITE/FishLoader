package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootEnchantments;

public record BonusLevelTableCondition(Identifier enchantment, List<Float> values) implements LootItemCondition {
    public static final MapCodec<BonusLevelTableCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("enchantment").forGetter(BonusLevelTableCondition::enchantment),
            Codec.FLOAT.listOf().fieldOf("chances").forGetter(BonusLevelTableCondition::values)
    ).apply(i, BonusLevelTableCondition::new));

    public BonusLevelTableCondition { values = List.copyOf(values); }

    public static LootItemCondition.Builder bonusLevelFlatChance(Identifier enchantment, float... chances) {
        var list = new ArrayList<Float>(chances.length);
        for (float c : chances) list.add(c);
        return () -> new BonusLevelTableCondition(enchantment, list);
    }

    @Override
    public boolean test(LootContext context) {
        if (values.isEmpty()) return false;
        int level = LootEnchantments.toolLevel(context, enchantment);
        float chance = values.get(Math.min(Math.max(level, 0), values.size() - 1));
        return context.getRandom().nextFloat() < chance;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.TOOL); }
    @Override public LootItemConditionType getType() { return LootRegistries.TABLE_BONUS; }
}
