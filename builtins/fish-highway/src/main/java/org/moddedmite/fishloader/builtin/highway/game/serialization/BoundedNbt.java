package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.*;

/** Check sizes before the host readers allocate arrays from untrusted length fields. */
public final class BoundedNbt {
    private BoundedNbt() {}

    private int remaining = 262144;

    public static NBTTagCompound parse(byte[] bytes) throws IOException {
        if (bytes.length>RegionStorage.MAX_BYTES) throw new IOException("Oversized NBT");
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (NBTBase.convertIdFromDisk(in.readByte())!=10) throw new IOException("Expected NBT root compound");
        in.readUTF();
        new BoundedNbt().skip(in,10,0);
        if (in.available()!=0) throw new IOException("Trailing NBT bytes");
        return CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    private void skip(DataInputStream in,int type,int depth) throws IOException {
        if (depth>64 || --remaining<0) throw new IOException("NBT complexity limit");
        switch (type) {
            case 1 -> in.readByte();
            case 2 -> in.readShort();
            case 3,5 -> in.readInt();
            case 4,6 -> in.readLong();
            case 7,11 -> {
                long size = (long)in.readInt()*(type==7 ? 1 : 4);
                if (size<0 || size>in.available()) throw new IOException("Invalid NBT array length");
                in.skipNBytes(size);
            }
            case 8 -> in.readUTF();
            case 9 -> {
                int element = NBTBase.convertIdFromDisk(in.readByte()), size = in.readInt();
                if (size<0 || size>remaining || size>in.available()) throw new IOException("Invalid NBT list length");
                for (int i=0;i<size;i++) skip(in,element,depth+1);
            }
            case 10 -> {
                var names = new HashSet<String>();
                for (int id; (id=NBTBase.convertIdFromDisk(in.readByte()))!=0;) {
                    if (!names.add(in.readUTF())) throw new IOException("Duplicate NBT field");
                    skip(in,id,depth+1);
                }
            }
            default -> throw new IOException("Invalid NBT type "+type);
        }
    }

    public static int checksum(NBTTagCompound level) throws IOException {
        var crc = new CRC32C();
        canonical(level,new DataOutputStream(new CheckedOutputStream(OutputStream.nullOutputStream(),crc)));
        return (int)crc.getValue();
    }

    private static void canonical(NBTBase tag,DataOutputStream out) throws IOException {
        out.writeByte(tag.getId());
        if (tag instanceof NBTTagCompound compound) {
            var sorted = new TreeMap<String,NBTBase>();
            for (var item : compound.getTags()) {
                var field=(NBTBase)item;
                sorted.put(field.getName(),field);
            }
            out.writeInt(sorted.size());
            for (var field : sorted.values()) {
                out.writeUTF(field.getName());
                canonical(field,out);
            }
        } else if (tag instanceof NBTTagList list) {
            out.writeInt(list.tagCount());
            for (int i=0;i<list.tagCount();i++) canonical(list.tagAt(i),out);
        } else NBTBase.writeNamedTag(tag.copy().setName(""),out);
    }
}
