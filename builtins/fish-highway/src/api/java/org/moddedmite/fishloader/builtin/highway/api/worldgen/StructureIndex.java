package org.moddedmite.fishloader.builtin.highway.api.worldgen;

import java.util.*;
import net.minecraft.resources.Identifier;

/** Inclusive world coordinates, owned by a single chunk. No references to a world or generator. */
public final class StructureIndex {
    public interface Holder {
        StructureIndex highway$structures();
        void highway$structures(StructureIndex index);
        List<?> highway$structureSpawns(int x, int y, int z, String category, List<?> fallback);
    }

    public static final StructureIndex EMPTY = new StructureIndex(List.of());
    private final List<Reference> entries;

    public StructureIndex(List<Reference> entries) {
        this.entries = entries.stream().sorted(Comparator.comparing(r -> r.id().toString())).toList();
    }
    public List<Reference> entries() { return entries; }

    public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        public Box {
            if (x1 < x0 || y1 < y0 || z1 < z0) throw new IllegalArgumentException("Inverted structure bounds");
        }
        public boolean contains(int x, int y, int z) {
            return x0 <= x && x <= x1 && y0 <= y && y <= y1 && z0 <= z && z <= z1;
        }
        private static Box read(int[] a, int i) {
            return new Box(a[i],a[i+1],a[i+2],a[i+3],a[i+4],a[i+5]);
        }
        private void write(int[] a, int i) {
            a[i] = x0; a[i+1] = y0; a[i+2] = z0;
            a[i+3] = x1; a[i+4] = y1; a[i+5] = z1;
        }
    }

    public record Reference(Identifier id, Box bounds, List<Box> pieces) {
        public Reference {
            Objects.requireNonNull(id);
            Objects.requireNonNull(bounds);
            pieces = List.copyOf(pieces);
            for (var b : pieces)
                if (!bounds.contains(b.x0,b.y0,b.z0) || !bounds.contains(b.x1,b.y1,b.z1))
                    throw new IllegalArgumentException("Piece outside structure " + id);
        }
        public boolean contains(int x, int y, int z, boolean whole) {
            if (!bounds.contains(x,y,z)) return false;
            if (whole) return true;
            for (var piece : pieces) if (piece.contains(x,y,z)) return true;
            return false;
        }
        public static Reference decode(Identifier id, int[] data) {
            if (data.length < 6 || data.length % 6 != 0) throw new IllegalArgumentException("Malformed structure " + id);
            var pieces = new ArrayList<Box>();
            for (int i = 6; i < data.length; i += 6) pieces.add(Box.read(data,i));
            return new Reference(id, Box.read(data,0), pieces);
        }
        public int[] encode() {
            int[] data = new int[(pieces.size()+1)*6];
            bounds.write(data,0);
            for (int i = 0; i < pieces.size(); i++) pieces.get(i).write(data,(i+1)*6);
            return data;
        }
    }
}
