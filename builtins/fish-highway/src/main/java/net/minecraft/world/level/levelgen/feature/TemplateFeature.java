package net.minecraft.world.level.levelgen.feature;

import java.util.List;
import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

/** Places a StructureTemplate (NBT or fish_template) as a feature with optional processors and rotation. */
public record TemplateFeature<S>(List<Entry<S>> entries,
                                 List<StructureTemplate.Processor<S>> processors) implements Feature<S> {
    public record Entry<S>(StructureTemplate<S> template, int weight, List<Integer> rotations) {
        public Entry {
            Objects.requireNonNull(template);
            rotations = List.copyOf(rotations);
            if (weight < 0 || rotations.isEmpty() || rotations.stream().anyMatch(r -> r < 0 || r > 3))
                throw new IllegalArgumentException("Invalid template entry");
        }
    }

    public TemplateFeature {
        entries = List.copyOf(entries);
        processors = List.copyOf(processors);
        long total = entries.stream().mapToLong(Entry::weight).sum();
        if (total < 1 || total > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid total template weight");
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        int pick = entries.size() == 1 ? 0 : random.nextInt(entries.stream().mapToInt(Entry::weight).sum());
        int index = 0;
        while ((pick -= entries.get(index).weight) >= 0) index++;
        var entry = entries.get(index);
        int rot = entry.rotations.get(entry.rotations.size() == 1 ? 0 : random.nextInt(entry.rotations.size()));
        var piece = entry.template.piece(origin, rot, false);
        var clipped = piece.blocks().stream().filter(b -> b.pos().writable(region)).toList();
        var processed = StructureTemplate.processBlockInfos(region, random, clipped, this.processors);
        for (var block : processed) {
            Pos p = block.pos();
            region.set(p.x(), p.y(), p.z(), block.state());
        }
        return !processed.isEmpty();
    }
}
