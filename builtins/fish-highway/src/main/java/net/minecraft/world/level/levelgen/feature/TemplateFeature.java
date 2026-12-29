package net.minecraft.world.level.levelgen.feature;

import java.util.List;
import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

/** Places a StructureTemplate (NBT or fish_template) as a feature with optional processors and rotation. */
public record TemplateFeature<S>(StructureTemplate<S> template,
                                 List<StructureTemplate.Processor<S>> processors,
                                 int fixedRotation) implements Feature<S> {
    public TemplateFeature {
        Objects.requireNonNull(template);
        processors = List.copyOf(processors);
        if (fixedRotation < -1 || fixedRotation > 3) throw new IllegalArgumentException("Invalid rotation " + fixedRotation);
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int rot = this.fixedRotation < 0 ? random.nextInt(4) : this.fixedRotation;
        var piece = this.template.piece(origin, rot, false);
        var clipped = piece.blocks().stream().filter(b -> b.pos().writable(region)).toList();
        var processed = StructureTemplate.processBlockInfos(region, random, clipped, this.processors);
        for (var block : processed) {
            Pos p = block.pos();
            region.set(p.x(), p.y(), p.z(), block.state());
        }
        return !processed.isEmpty();
    }
}
