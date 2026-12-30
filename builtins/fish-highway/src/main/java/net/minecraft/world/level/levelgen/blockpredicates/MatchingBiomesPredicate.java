package net.minecraft.world.level.levelgen.blockpredicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.world.level.biome.Biome;

public class MatchingBiomesPredicate implements BlockPredicate {
    public static final MapCodec<MatchingBiomesPredicate> CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(RegistryCodecs.holderSet(Registries.BIOME).fieldOf("biomes").forGetter(c -> c.biomes)).apply(i, MatchingBiomesPredicate::new)
    );
    private final HolderSet<Biome> biomes;

    public MatchingBiomesPredicate(HolderSet<Biome> biomes) {
        this.biomes = biomes;
    }

    public boolean test(RegionView<BlockState> worldGenLevel, BlockPos blockPos) {
        Object biome = PlacementContext.of(worldGenLevel).biomeAt(blockPos.getX(), blockPos.getY(), blockPos.getZ());
        if (biome instanceof net.minecraft.resources.Identifier id) {
            return this.biomes.stream().anyMatch(holder -> holder.is(id));
        }
        return this.biomes.stream().anyMatch(holder -> holder == biome || holder.value() == biome);
    }

    @Override
    public BlockPredicateType<?> type() {
        return BlockPredicateType.MATCHING_BIOMES;
    }
}
