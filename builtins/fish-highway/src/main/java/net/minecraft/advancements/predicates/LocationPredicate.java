package net.minecraft.advancements.predicates;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import java.util.Optional;
import net.minecraft.Block;
import net.minecraft.World;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;

/** Full 26.4 LocationPredicate. */
public record LocationPredicate(
        Optional<PositionPredicate> position,
        Optional<HolderSet<net.minecraft.world.level.biome.Biome>> biomes,
        Optional<HolderSet<net.minecraft.world.level.levelgen.structure.Structure>> structures,
        Optional<Identifier> dimension,
        Optional<Boolean> smokey,
        Optional<LightPredicate> light,
        Optional<BlockPredicate> block,
        Optional<FluidPredicate> fluid,
        Optional<Boolean> canSeeSky
) {
    public record PositionPredicate(MinMaxBounds.Doubles x, MinMaxBounds.Doubles y, MinMaxBounds.Doubles z) {
        public static final Codec<PositionPredicate> CODEC = PredicateCodecs.record(i -> i.group(
                MinMaxBounds.Doubles.CODEC.optionalFieldOf("x", MinMaxBounds.Doubles.ANY).forGetter(PositionPredicate::x),
                MinMaxBounds.Doubles.CODEC.optionalFieldOf("y", MinMaxBounds.Doubles.ANY).forGetter(PositionPredicate::y),
                MinMaxBounds.Doubles.CODEC.optionalFieldOf("z", MinMaxBounds.Doubles.ANY).forGetter(PositionPredicate::z)
        ).apply(i, PositionPredicate::new));

        public boolean matches(double px, double py, double pz) {
            return x.matches(px) && y.matches(py) && z.matches(pz);
        }
    }

    public static final Codec<LocationPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            PositionPredicate.CODEC.optionalFieldOf("position").forGetter(LocationPredicate::position),
            RegistryCodecs.holderSet(Registries.BIOME).optionalFieldOf("biomes").forGetter(LocationPredicate::biomes),
            RegistryCodecs.holderSet(Registries.STRUCTURE).optionalFieldOf("structures").forGetter(LocationPredicate::structures),
            Identifier.CODEC.optionalFieldOf("dimension").forGetter(LocationPredicate::dimension),
            Codec.BOOL.optionalFieldOf("smokey").forGetter(LocationPredicate::smokey),
            LightPredicate.CODEC.optionalFieldOf("light").forGetter(LocationPredicate::light),
            BlockPredicate.CODEC.optionalFieldOf("block").forGetter(LocationPredicate::block),
            FluidPredicate.CODEC.optionalFieldOf("fluid").forGetter(LocationPredicate::fluid),
            Codec.BOOL.optionalFieldOf("can_see_sky").forGetter(LocationPredicate::canSeeSky)
    ).apply(i, LocationPredicate::new));

    public boolean matches(World world, double x, double y, double z, HolderLookup.Provider registries) {
        if (position.isPresent() && !position.get().matches(x, y, z)) return false;
        if (world == null) {
            return dimension.isEmpty() && biomes.isEmpty() && structures.isEmpty()
                    && smokey.isEmpty() && light.isEmpty() && block.isEmpty()
                    && fluid.isEmpty() && canSeeSky.isEmpty();
        }
        return Runtime.matches(this, world, x, y, z, registries);
    }

    private static final class Runtime {
        static boolean matches(LocationPredicate p, World world, double x, double y, double z, HolderLookup.Provider registries) {
            if (p.dimension.isPresent()) {
                var currentDim = DimensionArgument.fromNumericDimensionId(world.provider.dimensionId);
                if (currentDim == null || !p.dimension.get().equals(currentDim)) return false;
            }
            var pos = new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            if (p.biomes.isPresent()) {
                var biomeId = org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.getBiome(
                        world, pos.getX(), pos.getY(), pos.getZ()).orElseGet(() ->
                        org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules.idOf(
                                world.getBiomeGenForCoords(pos.getX(), pos.getZ())));
                if (biomeId == null || registries.lookupOrThrow(Registries.BIOME)
                        .get(net.minecraft.resources.ResourceKey.create(Registries.BIOME, biomeId))
                        .filter(p.biomes.get()::contains).isEmpty()) return false;
            }
            if (p.light.isPresent() && !p.light.get().matches(world, pos)) return false;
            if (p.block.isPresent() && !p.block.get().matches(world, pos, registries)) return false;
            if (p.fluid.isPresent() && !p.fluid.get().matches(world, pos)) return false;
            if (p.smokey.isPresent()) {
                boolean nearFire = false;
                for (int dy = 1; dy <= 5; dy++) {
                    int bid = world.getBlockId(pos.getX(), pos.getY() - dy, pos.getZ());
                    if (bid == Block.fire.blockID || bid == Block.spark.blockID) { nearFire = true; break; }
                }
                if (p.smokey.get() != nearFire) return false;
            }
            if (p.canSeeSky.isPresent() && p.canSeeSky.get() != world.canBlockSeeTheSky(pos.getX(), pos.getY(), pos.getZ())) {
                return false;
            }
            if (p.structures.isEmpty()) return true;
            var chunk = world.getChunkFromBlockCoords(pos.getX(), pos.getZ());
            var index = ((org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.Holder)(Object) chunk).highway$structures();
            if (index == null) return false;
            var structures = registries.lookupOrThrow(Registries.STRUCTURE);
            return index.entries().stream().anyMatch(ref -> ref.contains(pos.getX(), pos.getY(), pos.getZ(), false)
                    && structures.get(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, ref.id()))
                            .filter(p.structures.get()::contains).isPresent());
        }
    }

    public static Builder location() { return new Builder(); }
    public static class Builder {
        public static Builder location() { return new Builder(); }
        private MinMaxBounds.Doubles x = MinMaxBounds.Doubles.ANY;
        private MinMaxBounds.Doubles y = MinMaxBounds.Doubles.ANY;
        private MinMaxBounds.Doubles z = MinMaxBounds.Doubles.ANY;
        private Optional<HolderSet<net.minecraft.world.level.biome.Biome>> biomes = Optional.empty();
        private Optional<HolderSet<net.minecraft.world.level.levelgen.structure.Structure>> structures = Optional.empty();
        private Optional<Identifier> dimension = Optional.empty();
        private Optional<Boolean> smokey = Optional.empty();
        private Optional<LightPredicate> light = Optional.empty();
        private Optional<BlockPredicate> block = Optional.empty();
        private Optional<FluidPredicate> fluid = Optional.empty();
        private Optional<Boolean> canSeeSky = Optional.empty();

        public Builder setX(MinMaxBounds.Doubles x) { this.x = x; return this; }
        public Builder setY(MinMaxBounds.Doubles y) { this.y = y; return this; }
        public Builder setZ(MinMaxBounds.Doubles z) { this.z = z; return this; }
        public Builder setBiomes(HolderSet<net.minecraft.world.level.biome.Biome> biomes) { this.biomes = Optional.of(biomes); return this; }
        public Builder setStructures(HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures) { this.structures = Optional.of(structures); return this; }
        public Builder setDimension(Identifier dimension) { this.dimension = Optional.of(dimension); return this; }
        public Builder setSmokey(boolean smokey) { this.smokey = Optional.of(smokey); return this; }
        public Builder setLight(LightPredicate light) { this.light = Optional.of(light); return this; }
        public Builder setBlock(BlockPredicate.Builder block) { return setBlock(block.build()); }
        public Builder setBlock(BlockPredicate block) { this.block = Optional.of(block); return this; }
        public Builder setFluid(FluidPredicate fluid) { this.fluid = Optional.of(fluid); return this; }
        public Builder setCanSeeSky(boolean canSeeSky) { this.canSeeSky = Optional.of(canSeeSky); return this; }

        public LocationPredicate build() {
            var pos = x.isAny() && y.isAny() && z.isAny() ? Optional.<PositionPredicate>empty()
                    : Optional.of(new PositionPredicate(x, y, z));
            return new LocationPredicate(pos, biomes, structures, dimension, smokey, light, block, fluid, canSeeSky);
        }
    }
}
