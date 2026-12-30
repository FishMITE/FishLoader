package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.InclusiveRange;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementContext;

record SymmetricPair(int distance) implements PlacementModifier {
    static final MapCodec<SymmetricPair> CODEC = Codec.intRange(1,8).fieldOf("distance")
            .xmap(SymmetricPair::new,SymmetricPair::distance);

    static void register(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(RegisterEvent.class, SymmetricPair::registerType);
    }

    private static void registerType(RegisterEvent event) {
        event.register(Registries.PLACEMENT_MODIFIER_TYPE, Identifier.parse("example:symmetric_pair"), () -> CODEC);
    }

    @Override public MapCodec<SymmetricPair> codec() { return CODEC; }

    @Override public void modify(PlacementContext context, RandomSource random, BlockPos pos, Consumer<BlockPos> emit) {
        emit.accept(pos.offset(-distance,0,0));
        emit.accept(pos.offset(distance,0,0));
    }

    @Override public InclusiveRange<Integer> modifyXzDomain(InclusiveRange<Integer> domain) {
        return new InclusiveRange<>(domain.minInclusive() - distance, domain.maxInclusive() + distance);
    }
}
