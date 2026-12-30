package net.minecraft.advancements.criterion;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public record FluidPredicate(Optional<PredicateTargets> fluids, Optional<StatePropertiesPredicate> properties) {
    public static final Codec<FluidPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            PredicateTargets.CODEC.optionalFieldOf("fluids").forGetter(FluidPredicate::fluids),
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
                var key = BuiltInRegistries.FLUID.getKey(fluidState.getType());
                if (!p.fluids.get().matches(BuiltInRegistries.FLUID, key)) return false;
            }
            return p.properties.isEmpty() || p.properties.get().matches(state);
        }
    }

    public static Builder fluid() { return new Builder(); }
    public static final class Builder {
        private Optional<PredicateTargets> fluids = Optional.empty();
        private Optional<StatePropertiesPredicate> properties = Optional.empty();
        public Builder of(PredicateTargets fluids) { this.fluids = Optional.of(fluids); return this; }
        public Builder setProperties(StatePropertiesPredicate properties) { this.properties = Optional.of(properties); return this; }
        public FluidPredicate build() { return new FluidPredicate(fluids, properties); }
    }
}
