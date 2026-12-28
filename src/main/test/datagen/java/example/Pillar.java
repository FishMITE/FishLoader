package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.moddedmite.fishloader.builtin.worldgen.game.FeatureTypes;

record Pillar(Identifier state, int height) implements FeatureTypes.Definition<String> {
    static final MapCodec<Pillar> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("state").forGetter(Pillar::state),
            Codec.intRange(1,16).fieldOf("height").forGetter(Pillar::height)).apply(i,Pillar::new));

    static FeatureTypes<String> types() {
        return new FeatureTypes<String>().register(Identifier.parse("example:pillar"),CODEC);
    }

    @Override public MapCodec<Pillar> codec() { return CODEC; }

    @Override public Feature<String> compile(Function<Identifier,String> states) {
        String block = states.apply(state);
        return (region,random,pos) -> {
            if (!pos.writable(region) || !pos.offset(0,height-1,0).writable(region)) return false;
            for (int y = 0; y < height; y++) region.set(pos.x(),pos.y()+y,pos.z(),block);
            return true;
        };
    }
}
