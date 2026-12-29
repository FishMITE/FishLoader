package net.neoforged.neoforge.fluids;

import java.util.*;
import net.neoforged.neoforge.common.extensions.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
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
        var w=e.worldObj;
        var range=ExtendedChunk.heights(w);
        int end=Math.min(range.endY(),(int)Math.ceil(box.maxY));
        for (int y=Math.max(range.minY(),(int)Math.floor(box.minY));y<end;y++)
            for (int x=(int)Math.floor(box.minX);x<box.maxX;x++)
                for (int z=(int)Math.floor(box.minZ);z<box.maxZ;z++) {
                    var p=new BlockPos(x,y,z);
                    var s=FluidState.read(w,p);
                    if (s.isEmpty() || custom && !(s.getType() instanceof FlowingFluid)) continue;
                    double depth=y+s.getHeight(w,p)-box.minY;
                    if (depth<=0) continue;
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
    public static <E extends Entity> Fluid highest(E entity, InFluidPredicate<E> predicate, boolean any) {
        Contact best = null;
        for (var hit : contacts(entity, false).values()) {
            var fluid = hit.state.getType();
            if (!predicate.test(entity, net.minecraft.core.registries.BuiltInRegistries.FLUID.wrapAsHolder(fluid), hit.depth)) continue;
            if (any) return fluid;
            if (best == null || hit.depth > best.depth || hit.depth == best.depth && earlier(hit, best)) best = hit;
        }
        return best == null ? Fluids.EMPTY : best.state.getType();
    }

    public static void apply(Entity e) {
        if (!enabled || e.worldObj==null || e.boundingBox==null) return;
        var extension = (IEntityExtension)e;
        Contact best=null;
        for (var hit:contacts(e,true).values()) {
            if (best==null || hit.depth>best.depth || hit.depth==best.depth && earlier(hit,best)) best=hit;
            var fluid=(FlowingFluid)hit.state.getType();
            if (!e.worldObj.isRemote) {
                if (extension.canFluidExtinguish(fluid)) e.extinguish();
                fluid.entityInside(e,hit.depth);
            }
        }
        if (best==null) return;
        var fluid = best.state.getType();
        if (e instanceof EntityLivingBase living && ((ILivingEntityExtension)living).moveInFluid(fluid, best.state, best.depth)) return;
        var settings=fluid.settings;
        double push = extension.isPushedByFluid(fluid) ? extension.getFluidMotionScale(fluid) : 0;
        var v=best.state.getFlow(e.worldObj,best.pos);
        e.motionX=e.motionX*settings.drag()+v.x()*push;
        e.motionZ=e.motionZ*settings.drag()+v.z()*push;
        e.motionY=e.motionY*settings.drag()+settings.buoyancy()*Math.min(1,best.depth);
        e.fallDistance*=settings.fallMultiplier();
    }

    public static List<net.minecraft.core.Holder<Fluid>> immersed(Entity entity) {
        return contacts(entity, false).keySet().stream()
                .<net.minecraft.core.Holder<Fluid>>map(net.minecraft.core.registries.BuiltInRegistries.FLUID::wrapAsHolder)
                .toList();
    }
}
