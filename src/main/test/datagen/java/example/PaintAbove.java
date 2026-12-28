package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes;

record PaintAbove(Identifier from, Identifier to, int minY) implements StructureProcessorTypes.Definition<String> {
    static final MapCodec<PaintAbove> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("from").forGetter(PaintAbove::from),
            Identifier.CODEC.fieldOf("to").forGetter(PaintAbove::to),
            Codec.INT.fieldOf("min_y").forGetter(PaintAbove::minY)).apply(i,PaintAbove::new));

    static StructureProcessorTypes<String> types() {
        return new StructureProcessorTypes<String>().register(Identifier.parse("example:paint_above"),CODEC);
    }

    @Override public MapCodec<PaintAbove> codec() { return CODEC; }

    @Override public StructureTemplate.Processor<String> compile(Function<Identifier,String> states) {
        String source = states.apply(from), target = states.apply(to);
        return (pos,state) -> pos.y() >= minY && source.equals(state) ? target : state;
    }
}
