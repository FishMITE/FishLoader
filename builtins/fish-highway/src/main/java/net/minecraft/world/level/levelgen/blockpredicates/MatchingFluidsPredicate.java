package net.minecraft.world.level.levelgen.blockpredicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public class MatchingFluidsPredicate extends StateTestingPredicate {
    public static final MapCodec<MatchingFluidsPredicate> CODEC = RecordCodecBuilder.mapCodec(
        i -> stateTestingCodec(i)
            .and(
                i.group(
                    RegistryCodecs.holderSet(Registries.FLUID).fieldOf("fluids").forGetter(c -> c.fluids),
                    StatePropertiesPredicate.CODEC.optionalFieldOf("state", StatePropertiesPredicate.ANY).forGetter(c -> c.statePredicate)
                )
            )
            .apply(i, MatchingFluidsPredicate::new)
    );
    private final HolderSet<Fluid> fluids;
    private final StatePropertiesPredicate statePredicate;

    public MatchingFluidsPredicate(Vec3i offset, HolderSet<Fluid> fluids, StatePropertiesPredicate statePredicate) {
        super(offset);
        this.fluids = fluids;
        this.statePredicate = statePredicate;
    }

    @Override
    protected boolean test(BlockState state) {
        FluidState fluidState = state.getFluidState();
        if (!this.fluids.contains(fluidState.typeHolder())) return false;
        if (this.statePredicate.matchers().isEmpty()) return true;
        return !fluidState.isEmpty() && this.statePredicate.matches(java.util.Map.of(
                "source", Boolean.toString(fluidState.isSource()), "level", Integer.toString(fluidState.getAmount())));
    }

    @Override
    public BlockPredicateType<?> type() {
        return BlockPredicateType.MATCHING_FLUIDS;
    }
}
