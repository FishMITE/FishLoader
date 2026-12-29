package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.world.level.storage.loot.*;

public record WeatherCheck(Optional<Boolean> isRaining, Optional<Boolean> isThundering) implements LootItemCondition {
    public static final MapCodec<WeatherCheck> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.BOOL.optionalFieldOf("raining").forGetter(WeatherCheck::isRaining),
            Codec.BOOL.optionalFieldOf("thundering").forGetter(WeatherCheck::isThundering)
    ).apply(i, WeatherCheck::new));

    @Override
    public boolean test(LootContext context) {
        var level = context.getLevel();
        if (level == null) return false;
        if (isRaining.isPresent() && (level.getRainStrength(1.0F) > 0.2F) != isRaining.get()) return false;
        return isThundering.isEmpty() || level.isThundering(false) == isThundering.get();
    }

    @Override public LootItemConditionType getType() { return LootRegistries.WEATHER_CHECK; }
}
