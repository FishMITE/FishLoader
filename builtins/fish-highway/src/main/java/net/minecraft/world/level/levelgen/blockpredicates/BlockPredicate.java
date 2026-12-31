package net.minecraft.world.level.levelgen.blockpredicates;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Directional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

public interface BlockPredicate extends BiPredicate<RegionView<BlockState>, BlockPos> {
    Codec<BlockPredicate> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.BLOCK_PREDICATE_TYPE.byNameCodec().dispatch(BlockPredicate::type, BlockPredicateType::codec));
    StatePropertiesPredicate FLUID_SOURCE_BLOCK = StatePropertiesPredicate.properties().hasProperty("source", true).build().orElseThrow();
    StatePropertiesPredicate ANY_FLUID_STATE = StatePropertiesPredicate.ANY;

    BlockPredicateType<?> type();

    static BlockPredicate allOf(List<BlockPredicate> predicates) {
        return new AllOfPredicate(predicates);
    }

    static BlockPredicate allOf(BlockPredicate... predicates) {
        return allOf(List.of(predicates));
    }

    static BlockPredicate allOf(BlockPredicate a, BlockPredicate b) {
        return allOf(List.of(a, b));
    }

    static BlockPredicate anyOf(List<BlockPredicate> predicates) {
        return new AnyOfPredicate(predicates);
    }

    static BlockPredicate anyOf(BlockPredicate... predicates) {
        return anyOf(List.of(predicates));
    }

    static BlockPredicate anyOf(BlockPredicate a, BlockPredicate b) {
        return anyOf(List.of(a, b));
    }

    static BlockPredicate matchesBlocks(Vec3i offset, List<Block> blocks) {
        return new MatchingBlocksPredicate(offset, HolderSet.direct(Block::builtInRegistryHolder, blocks));
    }

    static BlockPredicate matchesBlocks(Directional directional, Block... blocks) {
        return matchesBlocks(directional.getStep(), List.of(blocks));
    }

    static BlockPredicate matchesBlocks(Block... blocks) {
        return matchesBlocks(Vec3i.ZERO, List.of(blocks));
    }

    static BlockPredicate matchesTag(Vec3i offset, TagKey<Block> tag) {
        return new MatchingBlockTagPredicate(offset, tag);
    }

    static BlockPredicate matchesTag(Directional directional, TagKey<Block> tag) {
        return matchesTag(directional.getStep(), tag);
    }

    static BlockPredicate matchesTag(TagKey<Block> tag) {
        return matchesTag(Vec3i.ZERO, tag);
    }

    static BlockPredicate matchesFluids(Directional directional, Fluid... fluids) {
        return matchesFluids(directional.getStep(), List.of(fluids), ANY_FLUID_STATE);
    }

    static BlockPredicate matchesSourceFluids(Directional directional, Fluid... fluids) {
        return matchesFluids(directional.getStep(), List.of(fluids), FLUID_SOURCE_BLOCK);
    }

    static BlockPredicate matchesFluids(Vec3i offset, List<Fluid> fluids, StatePropertiesPredicate stateProperties) {
        return new MatchingFluidsPredicate(offset, HolderSet.direct(BuiltInRegistries.FLUID::wrapAsHolder, fluids), stateProperties);
    }

    static BlockPredicate matchesFluids(Fluid... fluids) {
        return matchesFluids(Vec3i.ZERO, List.of(fluids), ANY_FLUID_STATE);
    }

    static BlockPredicate matchesSourceFluids(Fluid... fluids) {
        return matchesFluids(Vec3i.ZERO, List.of(fluids), FLUID_SOURCE_BLOCK);
    }

    static BlockPredicate not(BlockPredicate predicate) {
        return new NotPredicate(predicate);
    }

    static BlockPredicate replaceable() {
        return new ReplaceablePredicate(Vec3i.ZERO);
    }

    static BlockPredicate solid(Directional directional) {
        return new SolidPredicate(directional.getStep());
    }

    static BlockPredicate solid() {
        return new SolidPredicate(Vec3i.ZERO);
    }

    static BlockPredicate noFluid() {
        return matchesFluids(Vec3i.ZERO, List.of(Fluids.EMPTY), ANY_FLUID_STATE);
    }

    static BlockPredicate insideWorld(Vec3i offset) {
        return new InsideWorldBoundsPredicate(offset);
    }

    static BlockPredicate alwaysTrue() {
        return TrueBlockPredicate.INSTANCE;
    }

    static BlockPredicate heightRange(VerticalAnchor minInclusive, VerticalAnchor maxInclusive) {
        return new HeightRangePredicate(minInclusive, maxInclusive);
    }

    static BlockPredicate volumeMatch(Vec3i min, Vec3i max, BlockPredicate match) {
        return new VolumeMatchPredicate(min, max, match);
    }

    static BlockPredicate belowHeightmap(Heightmap.Types heightmap) {
        return new BelowHeightmapPredicate(heightmap);
    }
}
