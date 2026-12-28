package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ProtoChunk.Reference;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.Box;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData.Piece;

/** The owning chunk supplies coordinates and dimension. References never embed another copy of a start. */
public record StructureStorage(List<StructureStartData> starts,List<Reference> references) {
    public static final StructureStorage EMPTY = new StructureStorage(List.of(),List.of());

    public StructureStorage {
        starts = List.copyOf(starts);
        references = List.copyOf(references);
    }

    private static void require(boolean valid) {
        if (!valid) throw new RegistrySerializationException("Invalid structure start or reference");
    }

    public StructureStorage validate(String dimension,int x,int z,HeightRange range) {
        var keys = new HashSet<String>();
        for (var start : starts) {
            var box = start.bounds();
            require(start.dimension().equals(dimension) && start.chunkX()==x && start.chunkZ()==z
                    && keys.add(start.key()) && range.contains(box.y0()) && range.contains(box.y1())
                    && (box.x0()>>4)>=x-8L && (box.x1()>>4)<=x+8L
                    && (box.z0()>>4)>=z-8L && (box.z1()>>4)<=z+8L);
            Identifier.parse(start.key());
            for (var piece : start.pieces()) {
                Identifier.parse(piece.key());
                if (piece.pool()!=null) Identifier.parse(piece.pool());
            }
        }
        require(new HashSet<>(references).size()==references.size());
        for (var ref : references) {
            Identifier.parse(ref.key());
            require(Math.abs((long)ref.chunkX()-x)<=8 && Math.abs((long)ref.chunkZ()-z)<=8);
        }
        return this;
    }

    private static NBTTagCompound entry(String id,Box b) {
        var tag = new NBTTagCompound();
        tag.setString("Key",id);
        tag.setIntArray("Bounds",new int[]{b.x0(),b.y0(),b.z0(),b.x1(),b.y1(),b.z1()});
        return tag;
    }

    public void write(NBTTagCompound root) {
        var owners = new NBTTagList();
        for (var start : starts) {
            var tag = entry(start.key(),start.bounds());
            tag.setInteger("References",start.references());
            var pieces = new NBTTagList();
            for (var piece : start.pieces()) {
                var child = entry(piece.key(),piece.bounds());
                if (piece.pool()!=null) child.setString("Pool",piece.pool());
                pieces.appendTag(child);
            }
            tag.setTag("Pieces",pieces);
            owners.appendTag(tag);
        }
        var links = new NBTTagList();
        for (var ref : references) {
            var link = new NBTTagCompound();
            link.setString("Key",ref.key());
            link.setInteger("X",ref.chunkX());
            link.setInteger("Z",ref.chunkZ());
            links.appendTag(link);
        }
        root.setTag("Starts",owners);
        root.setTag("References",links);
    }

    private static Box box(NBTTagCompound tag) {
        var b = tag.getIntArray("Bounds");
        require(b.length==6);
        return new Box(b[0],b[1],b[2],b[3],b[4],b[5]);
    }

    private static List<NBTTagCompound> list(NBTTagCompound tag,String key) {
        var items = (NBTTagList)Objects.requireNonNull(tag.getTag(key),key);
        var result = new ArrayList<NBTTagCompound>();
        for (int i=0;i<items.tagCount();i++) result.add((NBTTagCompound)items.tagAt(i));
        return result;
    }

    public static StructureStorage read(NBTTagCompound root,String dimension,int x,int z,HeightRange range) {
        var starts = new ArrayList<StructureStartData>();
        for (var tag : list(root,"Starts")) {
            var pieces = new ArrayList<Piece>();
            for (var child : list(tag,"Pieces"))
                pieces.add(new Piece(child.getString("Key"),box(child),
                        child.hasKey("Pool") ? child.getString("Pool") : null));
            require(tag.getTag("References") instanceof NBTTagInt);
            starts.add(new StructureStartData(dimension,tag.getString("Key"),x,z,box(tag),pieces,tag.getInteger("References")));
        }
        var refs = new ArrayList<Reference>();
        for (var tag : list(root,"References")) {
            require(tag.getTag("X") instanceof NBTTagInt && tag.getTag("Z") instanceof NBTTagInt);
            refs.add(new Reference(tag.getString("Key"),tag.getInteger("X"),tag.getInteger("Z")));
        }
        return new StructureStorage(starts,refs).validate(dimension,x,z,range);
    }
}
