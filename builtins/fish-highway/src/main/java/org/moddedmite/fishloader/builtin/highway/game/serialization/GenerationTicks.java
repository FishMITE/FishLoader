package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk.Tick;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;

/** R196 fluids are blocks. Its queue identifies work by absolute position and block slot. */
public record GenerationTicks(Pos pos,int slot,int delay,int priority,long order) {
    private static final Comparator<GenerationTicks> ORDER = Comparator.comparingInt(GenerationTicks::delay)
            .thenComparingInt(GenerationTicks::priority).thenComparingLong(GenerationTicks::order);

    public static List<GenerationTicks> collect(Chunk chunk,ProtoChunk<BlockState,Identifier,NBTTagCompound> proto) {
        var data = ExtendedChunk.of(chunk);
        var pending = new ArrayList<GenerationTicks>();
        for (var queue : List.of(proto.getBlockTicks(),proto.getFluidTicks())) {
            for (Tick tick : queue) {
                var p = tick.position();
                int slot = BlockSerialization.readId(tick.key());
                if (slot!=0 && data.matches(proto,p) && chunk.getBlockID(p.x()&15,p.y(),p.z()&15)==slot)
                    pending.add(new GenerationTicks(p,slot,tick.delay(),tick.priority(),tick.subTickOrder()));
            }
        }
        for (var p : proto.postProcessing()) {
            int slot = chunk.getBlockID(p.x()&15,p.y(),p.z()&15);
            if (slot!=0 && data.matches(proto,p) && Block.blocksList[slot].blockMaterial.isLiquid())
                pending.add(new GenerationTicks(p,slot,1,0,Long.MAX_VALUE));
        }
        return ordered(pending);
    }

    static List<GenerationTicks> ordered(List<GenerationTicks> pending) {
        var byPosition = new LinkedHashMap<Pos,GenerationTicks>();
        pending.stream().sorted(ORDER).forEach(tick -> byPosition.putIfAbsent(tick.pos,tick));
        return List.copyOf(byPosition.values());
    }

    void schedule(World world) {
        world.scheduleBlockUpdateFromLoad(pos.x(),pos.y(),pos.z(),slot,delay,priority);
    }

    static void append(NBTTagCompound level,Chunk chunk,List<GenerationTicks> pending) {
        var ticks = new NBTTagList();
        // getPendingBlockUpdates includes a two-block margin from the neighboring chunk.
        var old = level.getTagList("TileTicks");
        for (int i=0;i<old.tagCount();i++) {
            var tag = (NBTTagCompound)old.tagAt(i);
            if ((tag.getInteger("x")>>4)==chunk.xPosition && (tag.getInteger("z")>>4)==chunk.zPosition)
                ticks.appendTag(tag);
        }
        for (var tick : pending) {
            var tag = new NBTTagCompound();
            tag.setString("i",BlockSerialization.name(tick.slot));
            tag.setInteger("x",tick.pos.x());
            tag.setInteger("y",tick.pos.y());
            tag.setInteger("z",tick.pos.z());
            tag.setInteger("t",tick.delay);
            tag.setInteger("p",tick.priority);
            ticks.appendTag(tag);
        }
        if (ticks.tagCount()>0) level.setTag("TileTicks",ticks);
        else level.removeTag("TileTicks");
    }
}
