package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.List;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder.FluidUpdate;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** Detached, decorated target column. Only the owning generator supplies the palette at replay. */
public final class PreparedTerrain {
    record Reference(String key, int x, int z, List<BoundingBox> boxes) {
        Reference { boxes = List.copyOf(boxes); }

        void write(ChunkAccess<?,?> writer) {
            var data = new int[6 * boxes.size()];
            int n = 0;
            for (var b : boxes) {
                data[n++] = b.minX(); data[n++] = b.minY(); data[n++] = b.minZ();
                data[n++] = b.maxX(); data[n++] = b.maxY(); data[n++] = b.maxZ();
            }
            writer.addStructureBounds(key,data);
            writer.addReferenceForStructure(key,x,z);
        }
    }

    private final Chunk target;
    private final HeightRange heights;
    private final int[][] sections;
    private final List<StructureStartData> starts;
    private final List<Reference> references;
    private final List<FluidUpdate> updates;

    PreparedTerrain(Chunk target, MemoryRegion<?> region, List<StructureStartData> starts,
                    List<Reference> references, List<FluidUpdate> updates) {
        this.target = target;
        heights = region.heights();
        sections = region.capture(target.x(),target.z());
        this.starts = List.copyOf(starts);
        this.references = List.copyOf(references);
        this.updates = List.copyOf(updates);
    }

    Chunk target() { return target; }

    // Retained arrays and immutable descriptors, excluding shared registry strings.
    long estimatedBytes() {
        long bytes = 256L + 8L*sections.length + 40L*updates.size();
        for (var section : sections) if (section!=null) bytes += 24L + 4L*section.length;
        for (var start : starts) bytes += 160L + 80L*start.pieces().size();
        for (var ref : references) bytes += 112L + 56L*ref.boxes().size();
        return bytes;
    }

    public <S> void write(Chunk destination, HeightRange layout, List<S> states, ChunkAccess<S,?> writer) {
        if (!target.equals(destination) || !heights.equals(layout))
            throw new IllegalArgumentException("Wrong terrain destination for "+target);
        // Preserve X/Z/Y order. Index zero is always air in the bound generator.
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) for (int i=0;i<sections.length;i++) {
            var section = sections[i];
            if (section == null) continue;
            int y0 = (heights.getMinSectionY()+i)*16;
            for (int y=y0;y<y0+16;y++) {
                int state = section[MemoryRegion.offset(x,y,z)];
                if (state != 0) writer.setBlockState(x,y,z,states.get(state));
            }
        }
        for (var start : starts) writer.setStartForStructure(start);
        for (var reference : references) reference.write(writer);
        for (var update : updates)
            writer.markPosForPostProcessing(update.x() & 15,update.y(),update.z() & 15);
    }
}
