package net.minecraft.advancements.predicates;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import net.minecraft.World;
import net.minecraft.core.BlockPos;

public record LightPredicate(MinMaxBounds.Ints composite) {
    public static final Codec<LightPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            MinMaxBounds.Ints.CODEC.optionalFieldOf("light", MinMaxBounds.Ints.ANY).forGetter(LightPredicate::composite)
    ).apply(i, LightPredicate::new));

    public boolean matches(World world, BlockPos pos) {
        return world != null && pos != null && Runtime.matches(this, world, pos);
    }

    private static final class Runtime {
        static boolean matches(LightPredicate p, World world, BlockPos pos) {
            return p.composite.matches(world.getBlockLightValue(pos.getX(), pos.getY(), pos.getZ()));
        }
    }

    public static Builder light() { return new Builder(); }
    public static final class Builder {
        private MinMaxBounds.Ints composite = MinMaxBounds.Ints.ANY;
        public Builder setComposite(MinMaxBounds.Ints composite) { this.composite = composite; return this; }
        public LightPredicate build() { return new LightPredicate(composite); }
    }
}
