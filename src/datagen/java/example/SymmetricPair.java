package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.moddedmite.fishloader.builtin.worldgen.game.PlacementModifierTypes;

record SymmetricPair(int distance) implements PlacementModifierTypes.Definition<String> {
    static final MapCodec<SymmetricPair> CODEC = Codec.intRange(1,8).fieldOf("distance")
            .xmap(SymmetricPair::new,SymmetricPair::distance);

    static PlacementModifierTypes<String> types() {
        return new PlacementModifierTypes<String>().register(Identifier.parse("example:symmetric_pair"),CODEC);
    }

    @Override public MapCodec<SymmetricPair> codec() { return CODEC; }

    @Override public PlacementModifier<String> compile(Function<Identifier,String> states) {
        return (region,random,pos,emit) -> {
            emit.accept(pos.offset(-distance,0,0));
            emit.accept(pos.offset(distance,0,0));
        };
    }
}
