package net.minecraft.world.level.levelgen.material.condition;

import com.mojang.serialization.MapCodec;
import java.util.function.Predicate;
import net.minecraft.world.level.levelgen.material.MaterialRules;

/** Immutable inline condition. Compile once per resource, then evaluate per block. */
public interface MaterialCondition {
    MapCodec<? extends MaterialCondition> codec();
    Predicate<MaterialRules.Context> compile();
}
