package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.level.storage.loot.LootContext;

public final class LootItemConditions {
    private LootItemConditions() {}

    public static final Codec<LootItemCondition> DIRECT_CODEC = LootItemCondition.DIRECT_CODEC;

    public static Predicate<LootContext> andConditions(List<? extends Predicate<LootContext>> conditions) {
        return switch (conditions.size()) {
            case 0 -> ctx -> true;
            case 1 -> ctx -> conditions.getFirst().test(ctx);
            case 2 -> {
                var a = conditions.get(0);
                var b = conditions.get(1);
                yield ctx -> a.test(ctx) && b.test(ctx);
            }
            default -> ctx -> {
                for (var c : conditions) if (!c.test(ctx)) return false;
                return true;
            };
        };
    }

    public static Predicate<LootContext> orConditions(List<? extends Predicate<LootContext>> conditions) {
        return switch (conditions.size()) {
            case 0 -> ctx -> false;
            case 1 -> ctx -> conditions.getFirst().test(ctx);
            case 2 -> {
                var a = conditions.get(0);
                var b = conditions.get(1);
                yield ctx -> a.test(ctx) || b.test(ctx);
            }
            default -> ctx -> {
                for (var c : conditions) if (c.test(ctx)) return true;
                return false;
            };
        };
    }
}
