package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.codec.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Deduplicate positions before reading authoritative final states, including cancelled edits. */
public final class SectionChanges {
    private final int x,z;
    private final HeightRange heights;
    private final SortedMap<Integer,BitSet> sections = new TreeMap<>();

    public SectionChanges(int x,int z,HeightRange heights) {
        if (x!=(x<<4>>4) || z!=(z<<4>>4)) throw new IllegalArgumentException("Invalid chunk coordinate");
        this.x=x;
        this.z=z;
        this.heights=heights;
    }

    public void add(BlockPos pos) {
        var section = SectionPos.of(pos);
        if (section.x()!=x || section.z()!=z || !heights.contains(pos.getY()))
            throw new IllegalArgumentException("Change outside column "+pos);
        sections.computeIfAbsent(section.y(),ignored -> new BitSet()).set(SectionPos.sectionRelativePos(pos));
    }

    boolean contains(BlockPos pos) {
        var section = SectionPos.of(pos);
        var bits = sections.get(section.y());
        return section.x()==x && section.z()==z && bits!=null && bits.get(SectionPos.sectionRelativePos(pos));
    }

    public byte[] encode(ToIntFunction<BlockPos> state) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        var io = StreamCodec.IO.writing(out);
        ByteBufCodecs.IO_VAR_INT.encode(io,sections.size());
        for (var entry : sections.entrySet()) {
            var section = SectionPos.of(x,entry.getKey(),z);
            out.writeInt(section.y());
            var bits = entry.getValue();
            ByteBufCodecs.IO_VAR_INT.encode(io,bits.cardinality());
            for (int i=bits.nextSetBit(0);i>=0;i=bits.nextSetBit(i+1)) {
                out.writeShort(i);
                int id = state.applyAsInt(section.relativeToBlockPos((short)i));
                if (id<0) throw new IOException("Invalid runtime state");
                out.writeInt(id);
            }
        }
        return bytes.toByteArray();
    }

    public <S> Map<BlockPos,S> decode(byte[] bytes,java.util.function.IntFunction<S> resolve) throws IOException {
        if (bytes.length>PayloadParts.LIMIT) throw new IOException("Oversized change batch");
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        var io = StreamCodec.IO.reading(in);
        int count = ByteBufCodecs.IO_VAR_INT.decode(io);
        if (count<0 || count>heights.sectionCount()) throw new IOException("Invalid section count");
        int previous = heights.getMinSectionY()-1;
        var changes = new LinkedHashMap<BlockPos,S>();
        for (int i=0;i<count;i++) {
            var section = SectionPos.of(x,in.readInt(),z);
            int size = ByteBufCodecs.IO_VAR_INT.decode(io);
            if (section.y()<=previous || section.y()>heights.getMaxSectionY() || size<1 || size>4096)
                throw new IOException("Invalid change section");
            previous = section.y();
            for (int j=0;j<size;j++) {
                int local = in.readUnsignedShort(), id = in.readInt();
                if (local>=4096 || id<0) throw new IOException("Invalid block change");
                var pos = section.relativeToBlockPos((short)local);
                if (!heights.contains(pos.getY()) || changes.containsKey(pos)) throw new IOException("Invalid position");
                var state = resolve.apply(id);
                if (state==null) throw new IOException("Unmapped state "+id);
                changes.put(pos,state);
            }
        }
        if (in.available()!=0) throw new IOException("Trailing changes");
        return Collections.unmodifiableMap(changes);
    }
}
