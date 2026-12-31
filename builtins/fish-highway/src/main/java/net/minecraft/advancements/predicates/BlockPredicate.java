package net.minecraft.advancements.predicates;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import java.util.Optional;
import net.minecraft.TileEntity;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

/** Full 26.4 BlockPredicate: blocks, state properties, nbt, and components. */
public record BlockPredicate(Optional<HolderSet<net.minecraft.Block>> blocks, Optional<StatePropertiesPredicate> properties,
                             Optional<NbtPredicate> nbt, DataComponentMatchers components) {
    public static final Codec<BlockPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("blocks").forGetter(BlockPredicate::blocks),
            StatePropertiesPredicate.CODEC.optionalFieldOf("state").forGetter(BlockPredicate::properties),
            NbtPredicate.CODEC.optionalFieldOf("nbt").forGetter(BlockPredicate::nbt),
            DataComponentMatchers.CODEC.forGetter(BlockPredicate::components)
    ).apply(i, BlockPredicate::new));

    public boolean matches(World world, BlockPos pos, HolderLookup.Provider registries) {
        return world != null && pos != null && Runtime.matchesPos(this, world, pos, registries);
    }

    public boolean matches(BlockState state, TileEntity tile, HolderLookup.Provider registries) {
        return Runtime.matchesState(this, state, tile, registries);
    }

    private static final class Runtime {
        static boolean matchesPos(BlockPredicate p, World world, BlockPos pos, HolderLookup.Provider registries) {
            BlockState state = Highway.getBlockState(world, pos.getX(), pos.getY(), pos.getZ());
            TileEntity tile = world.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ());
            return matchesState(p, state, tile, registries);
        }

        static boolean matchesState(BlockPredicate p, BlockState state, TileEntity tile, HolderLookup.Provider registries) {
            if (p.blocks.isPresent()) {
                if (state == null || state.isAir() || !state.is(p.blocks.get())) return false;
            }
            if (p.properties.isPresent() && !p.properties.get().matches(state)) return false;
            if (p.nbt.isPresent() && !p.nbt.get().matches(tile)) return false;
            if (!p.components.isEmpty()) {
                if (tile == null) return false;
                var holder = (net.minecraft.core.component.DataComponentHolder) tile;
                return p.components.test(holder, registries);
            }
            return true;
        }
    }

    public static Builder block() { return new Builder(); }
    public static class Builder {
        public static Builder block() { return new Builder(); }
        private Optional<HolderSet<net.minecraft.Block>> blocks = Optional.empty();
        private Optional<StatePropertiesPredicate> properties = Optional.empty();
        private Optional<NbtPredicate> nbt = Optional.empty();
        private DataComponentMatchers components = DataComponentMatchers.ANY;

        public Builder of(net.minecraft.core.HolderGetter<net.minecraft.Block> lookup, net.minecraft.Block... values) {
            return of(lookup, java.util.Arrays.asList(values));
        }
        public Builder of(net.minecraft.core.HolderGetter<net.minecraft.Block> lookup, java.util.Collection<net.minecraft.Block> values) {
            return of(HolderSet.direct(net.minecraft.Block::builtInRegistryHolder, values));
        }
        public Builder of(net.minecraft.core.HolderGetter<net.minecraft.Block> lookup, net.minecraft.tags.TagKey<net.minecraft.Block> tag) {
            return of(lookup.getOrThrow(tag));
        }
        public Builder of(HolderSet<net.minecraft.Block> blocks) { this.blocks = Optional.of(blocks); return this; }
        public Builder setProperties(StatePropertiesPredicate.Builder properties) { this.properties = properties.build(); return this; }
        public Builder hasNbt(NbtPredicate nbt) { this.nbt = Optional.of(nbt); return this; }
        public Builder withComponents(DataComponentMatchers components) { this.components = components; return this; }
        public BlockPredicate build() { return new BlockPredicate(blocks, properties, nbt, components); }
    }
}
