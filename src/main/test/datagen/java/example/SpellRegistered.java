package example;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;

/** Shared codec, with no references to game classes or datagen providers. */
public record SpellRegistered(Identifier spell) implements ICondition {
    public static final Identifier ID = Identifier.parse("example:spell_registered");
    public static final MapCodec<SpellRegistered> CODEC = Identifier.CODEC.fieldOf("spell")
            .xmap(SpellRegistered::new, SpellRegistered::spell);

    @Override public MapCodec<SpellRegistered> codec() { return CODEC; }
    @Override public boolean test(IContext context) {
        return NeoForgeConditions.registered(Identifier.parse("example:magic"), spell).test(context);
    }
}
