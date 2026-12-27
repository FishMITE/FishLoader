package net.neoforged.neoforge.common.loot;

import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;

@FunctionalInterface
public interface IGlobalLootModifier {
    int DEFAULT_PRIORITY = 1000;
    default int priority() { return DEFAULT_PRIORITY; }

    List<Drop> apply(List<Drop> drops, Identifier table, Context context, RandomGenerator random);
}
