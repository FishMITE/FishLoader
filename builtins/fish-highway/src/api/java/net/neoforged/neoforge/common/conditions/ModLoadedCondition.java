package net.neoforged.neoforge.common.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

public record ModLoadedCondition(String modid) implements ICondition {
    public static final MapCodec<ModLoadedCondition> CODEC = Codec.STRING.validate(id -> id.isBlank()
            ? DataResult.error(() -> "Missing modid") : DataResult.success(id))
            .fieldOf("modid").xmap(ModLoadedCondition::new, ModLoadedCondition::modid);

    public ModLoadedCondition {
        if (modid.isBlank()) throw new IllegalArgumentException("Missing modid");
    }

    @Override public boolean test(IContext context) { return context.isModLoaded(modid); }
    @Override public MapCodec<ModLoadedCondition> codec() { return CODEC; }
}
