package net.minecraft.advancements.criterion;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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
        Optional<PredicateTargets> biomes,
        Optional<PredicateTargets> structures,
        Optional<Identifier> dimension,
        Optional<Boolean> smokey,
        Optional<LightPredicate> light,
        Optional<BlockPredicate> block,
        Optional<FluidPredicate> fluid,
        Optional<Boolean> canSeeSky
) {
    public record PositionPredicate(MinMaxBounds.Doubles x, MinMaxBounds.Doubles y, MinMaxBounds.Doubles z) {
        public static final Codec<PositionPredicate> CODEC = RecordCodecBuilder.create(i -> i.group(
                MinMaxBounds.Doubles.CODEC.optionalFieldOf("x", MinMaxBounds.Doubles.ANY).forGetter(PositionPredicate::x),
                MinMaxBounds.Doubles.CODEC.optionalFieldOf("y", MinMaxBounds.Doubles.ANY).forGetter(PositionPredicate::y),
                MinMaxBounds.Doubles.CODEC.optionalFieldOf("z", MinMaxBounds.Doubles.ANY).forGetter(PositionPredicate::z)
        ).apply(i, PositionPredicate::new));

        public boolean matches(double px, double py, double pz) {
            return x.matches(px) && y.matches(py) && z.matches(pz);
        }
    }

    public static final Codec<LocationPredicate> CODEC = RecordCodecBuilder.create(i -> i.group(
            PositionPredicate.CODEC.optionalFieldOf("position").forGetter(LocationPredicate::position),
            PredicateTargets.CODEC.optionalFieldOf("biomes").forGetter(LocationPredicate::biomes),
            PredicateTargets.CODEC.optionalFieldOf("structures").forGetter(LocationPredicate::structures),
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
                var biome = world.getBiomeGenForCoords(pos.getX(), pos.getZ());
                if (biome == null) return false;
                var biomeId = org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules.idOf(biome);
                if (biomeId == null) return false;
                var target = p.biomes.get();
                boolean ok = target.tag().isPresent()
                        ? org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules.matchesTag(target.tag().get(), biomeId)
                        : target.matchesId(biomeId);
                if (!ok) return false;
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
            return p.structures.isEmpty();
        }
    }

    public static Builder location() { return new Builder(); }
    public static final class Builder {
        private MinMaxBounds.Doubles x = MinMaxBounds.Doubles.ANY;
        private MinMaxBounds.Doubles y = MinMaxBounds.Doubles.ANY;
        private MinMaxBounds.Doubles z = MinMaxBounds.Doubles.ANY;
        private Optional<PredicateTargets> biomes = Optional.empty();
        private Optional<PredicateTargets> structures = Optional.empty();
        private Optional<Identifier> dimension = Optional.empty();
        private Optional<Boolean> smokey = Optional.empty();
        private Optional<LightPredicate> light = Optional.empty();
        private Optional<BlockPredicate> block = Optional.empty();
        private Optional<FluidPredicate> fluid = Optional.empty();
        private Optional<Boolean> canSeeSky = Optional.empty();

        public Builder setX(MinMaxBounds.Doubles x) { this.x = x; return this; }
        public Builder setY(MinMaxBounds.Doubles y) { this.y = y; return this; }
        public Builder setZ(MinMaxBounds.Doubles z) { this.z = z; return this; }
        public Builder setBiomes(PredicateTargets biomes) { this.biomes = Optional.of(biomes); return this; }
        public Builder setStructures(PredicateTargets structures) { this.structures = Optional.of(structures); return this; }
        public Builder setDimension(Identifier dimension) { this.dimension = Optional.of(dimension); return this; }
        public Builder setSmokey(boolean smokey) { this.smokey = Optional.of(smokey); return this; }
        public Builder setLight(LightPredicate light) { this.light = Optional.of(light); return this; }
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
