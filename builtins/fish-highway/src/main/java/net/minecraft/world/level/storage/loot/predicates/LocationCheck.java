package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.LocationPredicate;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public record LocationCheck(Optional<LocationPredicate> predicate, int offsetX, int offsetY, int offsetZ)
        implements LootItemCondition {
    public static final MapCodec<LocationCheck> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LocationPredicate.CODEC.optionalFieldOf("predicate").forGetter(LocationCheck::predicate),
            Codec.INT.optionalFieldOf("offsetX", 0).forGetter(LocationCheck::offsetX),
            Codec.INT.optionalFieldOf("offsetY", 0).forGetter(LocationCheck::offsetY),
            Codec.INT.optionalFieldOf("offsetZ", 0).forGetter(LocationCheck::offsetZ)
    ).apply(i, LocationCheck::new));

    public static LootItemCondition.Builder checkLocation(LocationPredicate.Builder builder) {
        return () -> new LocationCheck(Optional.of(builder.build()), 0, 0, 0);
    }

    public static LootItemCondition.Builder checkLocation(LocationPredicate.Builder builder, int ox, int oy, int oz) {
        return () -> new LocationCheck(Optional.of(builder.build()), ox, oy, oz);
    }

    @Override
    public boolean test(LootContext context) {
        var origin = context.getOptionalParameter(LootContextParams.ORIGIN);
        if (origin == null) return false;
        return predicate.isEmpty() || predicate.get().matches(context.getLevel(),
                origin.xCoord + offsetX, origin.yCoord + offsetY, origin.zCoord + offsetZ, context.getResolver());
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.ORIGIN); }
    @Override public LootItemConditionType getType() { return LootRegistries.LOCATION_CHECK; }
}
