package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;

/** A display whitelist. Never serialize inventories, arbitrary host NBT or attachment data. */
final class WorldgenBlockEntities {
    private WorldgenBlockEntities() {}

    static void write(DataOutput out,Chunk chunk,SectionChanges changes) throws IOException {
        var entries = new TreeMap<Integer,TileEntity>();
        int min = ExtendedChunk.of(chunk).heights.minY();
        for (Object value : chunk.chunkTileEntityMap.values()) {
            var tile = (TileEntity)value;
            if (tile.isInvalid() || !(tile instanceof TileEntitySign || tile instanceof TileEntityChest || tile instanceof TileEntityPiston)) continue;
            int x=tile.xCoord, y=tile.yCoord, z=tile.zCoord;
            if (x>>4!=chunk.xPosition || z>>4!=chunk.zPosition || !ExtendedChunk.of(chunk).heights.contains(y))
                throw new IOException("Block entity outside column");
            if (changes!=null && !changes.contains(new BlockPos(x,y,z))) continue;
            int id = chunk.getBlockID(x&15,y,z&15);
            if (tile instanceof TileEntityPiston ? id != Block.pistonMoving.blockID
                    : tile instanceof TileEntitySign ? !sign(id) : !chest(id)) continue;
            entries.put((y-min)<<8 | (z&15)<<4 | (x&15),tile);
        }
        out.writeInt(entries.size());
        for (var entry : entries.entrySet()) {
            out.writeInt(entry.getKey());
            if (entry.getValue() instanceof TileEntitySign sign) {
                for (int i=0;i<4;i++) out.writeUTF(line(sign.signText[i]));
            } else if (entry.getValue() instanceof TileEntityPiston piston) {
                var tag = PistonMovement.display(piston);
                out.writeInt(tag.getInteger("State"));
                out.writeByte(tag.getInteger("Facing"));
                out.writeFloat(tag.getFloat("Progress"));
                out.writeBoolean(tag.getBoolean("Extending"));
                out.writeBoolean(tag.getBoolean("Head"));
            }
        }
    }

    static List<TileEntity> read(DataInputStream in,Chunk chunk,Map<BlockPos,BlockState> changes) throws IOException {
        var heights = ExtendedChunk.of(chunk).heights;
        int count = in.readInt(), previous = -1;
        if (count<0 || count>in.available()/4 || count>(changes==null ? heights.height()*256 : changes.size()))
            throw new IOException("Invalid display count");
        var result = new ArrayList<TileEntity>();
        for (int i=0;i<count;i++) {
            int key = in.readInt();
            if (key<=previous || key>=heights.height()*256) throw new IOException("Invalid display position");
            previous = key;
            int x=key&15, z=(key>>4)&15, y=heights.minY()+(key>>8);
            int wx=chunk.xPosition*16+x, wz=chunk.zPosition*16+z;
            int id;
            if (changes==null) id = chunk.getBlockID(x,y,z);
            else {
                var state = changes.get(new BlockPos(wx,y,wz));
                if (state==null || state.isAir()) throw new IOException("Display outside delta");
                id = state.block().blockID;
            }
            TileEntity tile;
            if (sign(id)) {
                var sign = new TileEntitySign();
                for (int j=0;j<4;j++) sign.signText[j] = line(in.readUTF());
                sign.setEditable(false);
                tile = sign;
            } else if (chest(id)) {
                tile = ((BlockChest)Block.blocksList[id]).createNewTileEntity(chunk.worldObj);
            } else if (id == Block.pistonMoving.blockID) {
                try {
                    tile = PistonMovement.display(wx, y, wz, in.readInt(), in.readUnsignedByte(),
                            in.readFloat(), in.readBoolean(), in.readBoolean());
                } catch (IllegalArgumentException e) { throw new IOException("Invalid piston display", e); }
            } else throw new IOException("Unsupported display block");
            tile.xCoord=wx;
            tile.yCoord=y;
            tile.zCoord=wz;
            result.add(tile);
        }
        return result;
    }

    private static boolean sign(int id) { return id==Block.signPost.blockID || id==Block.signWall.blockID; }
    private static boolean chest(int id) { return id==Block.chest.blockID || id==Block.chestTrapped.blockID; }
    private static String line(String value) throws IOException {
        if (value==null || value.length()>15) throw new IOException("Invalid sign line");
        return value;
    }
}
