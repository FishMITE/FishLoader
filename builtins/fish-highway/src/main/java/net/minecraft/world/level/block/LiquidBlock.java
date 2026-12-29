package net.minecraft.world.level.block;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.fluids.FluidInteractionRegistry;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

public class LiquidBlock extends BlockFluid {
    public String still="water_still", flowing="water_flow";
    public int tint=0xffffff;
    public LiquidBlock textures(String still, String flowing, int tint) {
        this.still=still;
        this.flowing=flowing;
        this.tint=tint;
        return this;
    }
    public static final IntegerProperty LEVEL = IntegerProperty.create("level",0,15);
    private static final class Shared {
        static final Material MATERIAL = net.minecraft.core.registries.BuiltInRegistries.MATERIAL
                .getValueOrThrow(net.minecraft.resources.Identifier.parse("fish:liquid"));
    }
    public final FlowingFluid fluid;
    public LiquidBlock(FlowingFluid fluid) {
        super(ConstructionContext.takeBlockId(),Shared.MATERIAL);
        this.fluid = fluid;
        setUnlocalizedName(ConstructionContext.defaultName());
        setTextureName(ConstructionContext.defaultTexture(null));
        setTickRandomly(false);
        BlockBehaviour.Properties.of().material(Shared.MATERIAL).strength(100).lightLevel(fluid.settings.light())
                .stateProperties(LEVEL).apply(this);
    }
    /** Wake both sides of newly joined borders. Skip empty sections and never request a missing chunk. */
    public static void wakeEdges(Chunk chunk) {
        World w=chunk.worldObj;
        if (w==null || w.isRemote) return;
        int x=chunk.xPosition<<4, z=chunk.zPosition<<4;
        for (int side=0;side<4;side++) {
            int dx=side==0 ? -1 : side==1 ? 1 : 0;
            int dz=side==2 ? -1 : side==3 ? 1 : 0;
            Chunk other=w.getChunkFromBlockCoordsIfItExists(x+16*dx,z+16*dz);
            if (other==null || !other.isChunkLoaded) continue;
            for (int i=0;i<16;i++) {
                int bx=x+(dx==0 ? i : dx>0 ? 15 : 0);
                int bz=z+(dz==0 ? i : dz>0 ? 15 : 0);
                wakeColumn(chunk,bx,bz);
                wakeColumn(other,bx+dx,bz+dz);
            }
        }
    }
    private static void wakeColumn(Chunk chunk,int x,int z) {
        var sections=chunk.getBlockStorageArray();
        var range=ExtendedChunk.heights(chunk.worldObj);
        for (int i=0;i<sections.length;i++) if (sections[i]!=null) {
            int base=(range.minY() & ~15)+i*16;
            for (int y=Math.max(base,range.minY());y<Math.min(base+16,range.endY());y++) {
                if (Block.blocksList[chunk.getBlockID(x&15,y,z&15)] instanceof LiquidBlock block)
                    block.schedule(chunk.worldObj,x,y,z);
            }
        }
    }
    private void schedule(World w, int x,int y,int z) {
        if (!w.isRemote) w.scheduleBlockUpdate(x,y,z,blockID,fluid.settings.delay());
    }
    @Override public void onBlockAdded(World w,int x,int y,int z) { schedule(w,x,y,z); }
    @Override public boolean onNeighborBlockChange(World w,int x,int y,int z,int id) {
        schedule(w,x,y,z);
        return false;
    }
    private static List<BlockPos> sides(BlockPos p) {
        return List.of(p.offset(1,0,0),p.offset(-1,0,0),p.offset(0,0,1),p.offset(0,0,-1));
    }
    private static boolean loaded(World w,BlockPos p) {
        return w.blockExists(p.getX(),p.getY(),p.getZ());
    }
    private boolean enter(World w,BlockPos p,int level) {
        if (!loaded(w,p)) return false;
        if (w.isAirBlock(p.getX(),p.getY(),p.getZ())) return true;
        var target=w.getBlock(p.getX(),p.getY(),p.getZ());
        if (target instanceof LiquidBlockContainer) return false;
        if (target!=null && !target.isLiquid() && !target.hasTileEntity()
                && target.blockMaterial.isReplaceable()
                && !w.doesBlockBlockFluids(p.getX(),p.getY(),p.getZ())) return true;
        var other = FluidState.read(w,p);
        return other.is(fluid) && !other.isSource() && !other.isFalling() && (level==8 || other.metadata()>level);
    }
    private boolean write(World w, BlockPos p,int level) {
        int x=p.getX(), y=p.getY(), z=p.getZ();
        if (level<0) return w.setBlockToAir(x,y,z);
        var previous=w.getBlock(x,y,z);
        if (previous!=null && previous!=this) {
            if (!enter(w,p,level) || !w.destroyBlock(new BlockBreakInfo(w,x,y,z).setFlooded(this),true)
                    || !w.isAirBlock(x,y,z)) return false;
        }
        if (!w.setBlock(x,y,z,blockID,level,3)) return false;
        schedule(w,x,y,z);
        return true;
    }
    private int slope(World w,BlockPos start,BlockPos origin) {
        var seen = new HashSet<BlockPos>();
        seen.add(origin);
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        for (int d=0;d<=fluid.settings.distance();d++) {
            for (int n=queue.size();n>0;n--) {
                var p=queue.remove();
                if (!seen.add(p)) continue;
                if (enter(w,p.below(),8)) return d;
                if (d<fluid.settings.distance())
                    for (var q:sides(p)) if (enter(w,q,1)) queue.add(q);
            }
        }
        return Integer.MAX_VALUE;
    }
    @Override public boolean updateTick(World w,int x,int y,int z,Random random) {
        if (w.isRemote || w.getBlockId(x,y,z)!=blockID) return false;
        var p=new BlockPos(x,y,z);
        var state=FluidState.read(w,p);
        if (FluidInteractionRegistry.react(w,p,state)) return true;
        int drop=fluid.settings.drop(), level=state.metadata();
        boolean changed=false;
        if (state.equals(fluid.getPour())) {
            if (!write(w,p,8)) return false;
            level = 8;
            changed = true;
        } else if (!state.isSource()) {
            int strongest=0, sources=0;
            for (var q:sides(p)) {
                if (!loaded(w,q)) return false;
                if (w.getBlock(q.getX(),q.getY(),q.getZ()) instanceof LiquidBlockContainer) continue;
                var s=FluidState.read(w,q);
                if (!s.is(fluid)) continue;
                if (s.isSource()) sources++;
                strongest=Math.max(strongest,s.getAmount());
            }
            int next=8-strongest+drop;
            if (next>=8) next=-1;
            if (loaded(w,p.above()) && w.getBlock(x,y+1,z)==this) next=8;
            else if (sources>=2 && loaded(w,p.below()) && w.getBlockMaterial(x,y-1,z).isSolid()) {
                var event=new CreateFluidSourceEvent(w,p,state.createLegacyBlock(),fluid.settings.sources());
                if (NeoForge.EVENT_BUS.post(event).canConvert()) next=0;
                if (!state.equals(FluidState.read(w,p))) return false;
            }
            if (next!=level) {
                changed=write(w,p,next);
                if (!changed || next<0) return changed;
                level=next;
            }
        }
        if (enter(w,p.below(),8)) return write(w,p.below(),8) || changed;
        var below=FluidState.read(w,p.below());
        if (below.is(fluid) && below.isFalling()) return changed;
        int spread=(level>=8 ? 0 : level)+drop;
        if (spread>=8) return changed;
        int best=Integer.MAX_VALUE;
        var candidates=new ArrayList<BlockPos>();
        for (var q:sides(p)) {
            if (!enter(w,q,spread)) continue;
            int cost=slope(w,q,p);
            if (cost<best) { candidates.clear(); best=cost; }
            if (cost==best) candidates.add(q);
        }
        for (var q:candidates) if (enter(w,q,spread)) changed |= write(w,q,spread);
        return changed;
    }
}
