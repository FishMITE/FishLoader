package net.minecraft.advancements.predicates;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import java.util.Optional;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public record FluidPredicate(Optional<HolderSet<net.minecraft.world.level.material.Fluid>> fluids, Optional<StatePropertiesPredicate> properties) {
    public static final Codec<FluidPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            RegistryCodecs.holderSet(Registries.FLUID).optionalFieldOf("fluids").forGetter(FluidPredicate::fluids),
            StatePropertiesPredicate.CODEC.optionalFieldOf("state").forGetter(FluidPredicate::properties)
    ).apply(i, FluidPredicate::new));

    public boolean matches(World world, BlockPos pos) {
        return world != null && pos != null && Runtime.matches(this, world, pos);
    }

    private static final class Runtime {
        static boolean matches(FluidPredicate p, World world, BlockPos pos) {
            BlockState state = Highway.getBlockState(world, pos.getX(), pos.getY(), pos.getZ());
            var fluidState = state.getFluidState();
            if (p.fluids.isPresent()) {
                if (!fluidState.is(p.fluids.get())) return false;
            }
            return p.properties.isEmpty() || p.properties.get().matches(state);
        }
    }

    public static Builder fluid() { return new Builder(); }
    public static final class Builder {
        private Optional<HolderSet<net.minecraft.world.level.material.Fluid>> fluids = Optional.empty();
        private Optional<StatePropertiesPredicate> properties = Optional.empty();
        public Builder of(HolderSet<net.minecraft.world.level.material.Fluid> fluids) { this.fluids = Optional.of(fluids); return this; }
        public Builder setProperties(StatePropertiesPredicate properties) { this.properties = Optional.of(properties); return this; }
        public FluidPredicate build() { return new FluidPredicate(fluids, properties); }
    }
}
