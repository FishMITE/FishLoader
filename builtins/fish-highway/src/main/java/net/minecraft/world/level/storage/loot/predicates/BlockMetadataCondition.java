package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

/** MITE extension condition for legacy metadata-only blocks without StateDefinition properties. */
public record BlockMetadataCondition(int metadata) implements LootItemCondition {
    public static final MapCodec<BlockMetadataCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(0, 15).fieldOf("value").forGetter(BlockMetadataCondition::metadata)
    ).apply(i, BlockMetadataCondition::new));

    public static LootItemCondition.Builder hasMetadata(int metadata) {
        return () -> new BlockMetadataCondition(metadata);
    }

    @Override
    public boolean test(LootContext context) {
        var state = context.getOptionalParameter(LootContextParams.BLOCK_STATE);
        if (state != null) return state.getMetadata() == metadata;
        var info = context.getOptionalParameter(LootContextParams.BLOCK_BREAK_INFO);
        return info != null && info.getMetadata() == metadata;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.BLOCK_STATE); }
    @Override public LootItemConditionType getType() { return LootRegistries.FISH_BLOCK_METADATA; }
}
