package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import net.minecraft.Chunk;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.chunk.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout.Entry;
import org.moddedmite.fishloader.builtin.highway.game.network.ChunkSubscriptions.Kind;

/** One pending update per watched column. Read final states only at send time. */
final class WorldgenUpdates {
    private SectionChanges changes;
    private boolean light, biomes, full;

    void block(BlockPos pos,Entry entry) {
        if (changes==null) changes = new SectionChanges(pos.getX()>>4,pos.getZ()>>4,entry.layout().physical());
        changes.add(pos);
        light = true;
    }

    void light() { light = true; }
    void biomes() { biomes = true; }
    void resync() { full = true; }

    Kind kind() {
        if (full || (biomes && light)) return Kind.FULL;
        if (biomes) return Kind.BIOMES;
        return changes==null ? Kind.LIGHT : Kind.DELTA;
    }

    byte[] encode(Chunk chunk,Entry entry) throws IOException {
        if (kind()==Kind.FULL) return WorldgenChunkData.encode(chunk,entry);
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        if (biomes) {
            WorldgenChunkData.writeBiomes(out,chunk,entry);
        } else {
            var data = ExtendedChunk.of(chunk);
            if (changes!=null) {
                var states = RuntimeStates.get();
                var batch = changes.encode(pos -> {
                    var section = chunk.storageArrays[data.heights.sectionIndex(pos.getY())];
                    var access = (WideSection)(Object)section;
                    return states.encode(access.highway$state(pos.getX()&15,pos.getY()&15,pos.getZ()&15));
                });
                ByteBufCodecs.IO_VAR_INT.encode(StreamCodec.IO.writing(out),batch.length);
                out.write(batch);
                WorldgenBlockEntities.write(out,chunk,changes);
            }
            // Both height maps and the final light are committed together with block changes.
            for (int value : chunk.heightMap) out.writeShort(value);
            for (int value : chunk.precipitationHeightMap) out.writeShort(value);
            byte[] values = new byte[4096];
            for (var section : chunk.storageArrays) {
                boolean uniform = true;
                for (int i=0;i<values.length;i++) {
                    int x=i&15, z=(i>>4)&15, y=i>>8;
                    int sky = data.layout.hasSkyLight() ? section.getExtSkylightValue(x,y,z) : 0;
                    values[i] = (byte)(sky<<4 | section.getExtBlocklightValue(x,y,z));
                    uniform &= values[i]==values[0];
                }
                out.writeByte(uniform ? 0 : 1);
                out.write(values,0,uniform ? 1 : values.length);
            }
        }
        return bytes.toByteArray();
    }

    static Runnable prepare(Chunk chunk,Entry entry,Kind kind,byte[] body) throws IOException {
        var data = ExtendedChunk.of(chunk);
        if (data==null || !data.layout.equals(entry.layout())) throw new IOException("Invalid update layout");
        var in = new DataInputStream(new ByteArrayInputStream(body));
        Runnable commit;
        if (kind==Kind.BIOMES) {
            var logical = new Identifier[data.biomes.length];
            var projected = new byte[256];
            WorldgenChunkData.readBiomes(in,entry,logical,projected);
            commit = () -> {
                System.arraycopy(logical,0,data.biomes,0,logical.length);
                System.arraycopy(projected,0,chunk.getBiomeArray(),0,projected.length);
            };
        } else {
            Map<BlockPos,BlockState> states = kind==Kind.DELTA ? readStates(in,data) : Map.of();
            var displays = kind==Kind.DELTA ? WorldgenBlockEntities.read(in,chunk,states) : List.<TileEntity>of();
            int[] heights = readHeights(in,data), surface = readHeights(in,data);
            byte[][] lights = new byte[data.heights.sectionCount()][];
            for (int n=0;n<lights.length;n++) {
                int mode = in.readUnsignedByte();
                if (mode>1) throw new IOException("Unknown light mode");
                var values = lights[n] = new byte[mode==0 ? 1 : 4096];
                in.readFully(values);
                if (!data.layout.hasSkyLight()) for (byte value : values)
                    if ((value&240)!=0) throw new IOException("Unexpected sky light");
            }
            commit = () -> {
                states.forEach((pos,state) -> data.set(pos.getX()&15,pos.getY(),pos.getZ()&15,state));
                chunk.heightMap = heights;
                chunk.precipitationHeightMap = surface;
                for (int n=0;n<lights.length;n++) {
                    var section = chunk.storageArrays[n];
                    var values = lights[n];
                    for (int i=0;i<4096;i++) {
                        int value = values[values.length==1 ? 0 : i]&255;
                        int x=i&15, z=(i>>4)&15, y=i>>8;
                        section.setExtBlocklightValue(x,y,z,value&15);
                        if (data.layout.hasSkyLight()) section.getSkylightArray().set(x,y,z,value>>4);
                    }
                }
                if (!states.isEmpty()) {
                    var iterator = chunk.chunkTileEntityMap.values().iterator();
                    while (iterator.hasNext()) {
                        var tile = (TileEntity)iterator.next();
                        if (states.containsKey(new BlockPos(tile.xCoord,tile.yCoord,tile.zCoord))) {
                            iterator.remove();
                            tile.invalidate();
                        }
                    }
                    displays.forEach(chunk::addTileEntity);
                }
            };
        }
        if (in.available()!=0) throw new IOException("Trailing update data");
        return commit;
    }

    private static int[] readHeights(DataInput in,ExtendedChunk data) throws IOException {
        var result = new int[256];
        for (int i=0;i<result.length;i++) {
            int y = in.readShort();
            if (y<data.heights.minY() || y>data.heights.endY()) throw new IOException("Invalid height");
            result[i] = y;
        }
        return result;
    }

    private static Map<BlockPos,BlockState> readStates(DataInputStream in,ExtendedChunk data) throws IOException {
        int length = ByteBufCodecs.IO_VAR_INT.decode(StreamCodec.IO.reading(in));
        if (length<=0 || length>in.available()) throw new IOException("Invalid change length");
        var changes = new SectionChanges(data.chunk.xPosition,data.chunk.zPosition,data.heights);
        var states = changes.decode(in.readNBytes(length),RuntimeStates.get()::decode);
        if (states.isEmpty()) throw new IOException("Empty delta");
        return states;
    }
}
