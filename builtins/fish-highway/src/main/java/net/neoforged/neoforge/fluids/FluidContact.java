package net.neoforged.neoforge.fluids;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.*;

public final class FluidContact {
    private static boolean enabled;
    public static void enable() { enabled=true; }
    public static boolean enabled() { return enabled; }
    private record Contact(double depth, BlockPos pos, FluidState state) {}
    private static Map<Fluid,Contact> contacts(Entity e, boolean custom) {
        var box=e.boundingBox;
        Map<Fluid,Contact> result=null;
        for (int y=Math.max(0,(int)Math.floor(box.minY));y<box.maxY && y<256;y++)
            for (int x=(int)Math.floor(box.minX);x<box.maxX;x++)
                for (int z=(int)Math.floor(box.minZ);z<box.maxZ;z++) {
                    var w=e.worldObj;
                    if (!w.blockExists(x,y,z) || !(w.getBlock(x,y,z) instanceof BlockFluid block)
                            || custom && !(block instanceof net.minecraft.world.level.block.LiquidBlock)) continue;
                    var p=new BlockPos(x,y,z);
                    var s=FluidState.of(block,w.getBlockMetadata(x,y,z));
                    double depth=y+s.getHeight(w,p)-box.minY;
                    if (s.isEmpty() || depth<=0) continue;
                    if (result==null) result=new LinkedHashMap<>();
                    var old=result.get(s.getType());
                    if (old==null || depth>old.depth) result.put(s.getType(),new Contact(depth,p,s));
                }
        return result==null ? Map.of() : result;
    }
    public static boolean matches(Entity e,net.minecraft.tags.TagKey<Fluid> tag) {
        return contacts(e,false).keySet().stream().anyMatch(f -> f.is(tag));
    }
    public static double depth(Entity e,Fluid f) {
        var hit=contacts(e,false).get(f);
        return hit==null ? 0 : hit.depth;
    }
    public static Fluid eye(Entity e) {
        double y=e.posY+e.getEyeHeight();
        var p=new BlockPos((int)Math.floor(e.posX),(int)Math.floor(y),(int)Math.floor(e.posZ));
        var s=FluidState.read(e.worldObj,p);
        return y-p.getY()<s.getHeight(e.worldObj,p) ? s.getType() : Fluids.EMPTY;
    }
    private static boolean earlier(Contact a,Contact b) {
        var fluids=net.minecraft.core.registries.BuiltInRegistries.FLUID;
        return fluids.getKey(a.state.getType()).compareTo(fluids.getKey(b.state.getType()))<0;
    }
    public static void apply(Entity e) {
        if (!enabled || e.worldObj==null || e.boundingBox==null) return;
        Contact best=null;
        for (var hit:contacts(e,true).values()) {
            if (best==null || hit.depth>best.depth || hit.depth==best.depth && earlier(hit,best)) best=hit;
            var fluid=(FlowingFluid)hit.state.getType();
            if (!e.worldObj.isRemote) {
                if (fluid.settings.extinguishes()) e.extinguish();
                fluid.entityInside(e,hit.depth);
            }
        }
        if (best==null) return;
        var settings=best.state.getType().settings;
        var v=best.state.getFlow(e.worldObj,best.pos);
        e.motionX=e.motionX*settings.drag()+v.x()*settings.push();
        e.motionZ=e.motionZ*settings.drag()+v.z()*settings.push();
        e.motionY=e.motionY*settings.drag()+settings.buoyancy()*Math.min(1,best.depth);
        e.fallDistance*=settings.fallMultiplier();
    }
}
