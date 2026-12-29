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
        if (best==null || e instanceof EntityLivingBase) return;
        var fluid = best.state.getType();
        var settings=fluid.settings;
        double push = extension.isPushedByFluid(fluid) ? extension.getFluidMotionScale(fluid) : 0;
        var v=best.state.getFlow(e.worldObj,best.pos);
        e.motionX=e.motionX*settings.drag()+v.x()*push;
        e.motionZ=e.motionZ*settings.drag()+v.z()*push;
        e.motionY=e.motionY*settings.drag()+settings.buoyancy()*Math.min(1,best.depth);
        e.fallDistance*=settings.fallMultiplier();
    }

    /** Called at the physical movement branch, after R196 has adjusted movement input. */
    public static boolean travel(EntityLivingBase e, float strafe, float forward, float acceleration) {
        if (e.worldObj == null || e.boundingBox == null || e.ridingEntity != null
                || e instanceof EntityPlayer player && player.capabilities.isFlying) return false;
        if (!enabled && !e.isInWater() && !e.handleLavaMovement()) return false;
        Contact best = null;
        for (var hit : contacts(e,false).values()) {
            if (best == null || hit.depth > best.depth || hit.depth == best.depth && earlier(hit,best)) best = hit;
        }
        if (best == null) return false;
        var fluid = best.state.getType();
        var flow = best.state.getFlow(e.worldObj,best.pos);
        var input = new ILivingEntityExtension.FluidMovement(fluid,best.state,best.pos,best.depth,
                flow,strafe,forward,.08);
        if (!((ILivingEntityExtension)e).moveInFluid(input)) {
            if (!(fluid instanceof FlowingFluid)) return false;
            var ext = (IEntityExtension)e;
            var settings = fluid.settings;
            double push = ext.isPushedByFluid(fluid) ? ext.getFluidMotionScale(fluid) : 0;
            double y = e.posY;
            e.motionX += flow.x()*push;
            e.motionZ += flow.z()*push;
            e.fallDistance *= settings.fallMultiplier();
            e.moveFlying(strafe,forward,acceleration);
            e.moveEntity(e.motionX,e.motionY,e.motionZ);
            e.motionX *= settings.drag();
            e.motionZ *= settings.drag();
            e.motionY = e.motionY*settings.drag() + settings.buoyancy()*Math.min(1,best.depth) - input.gravity()*.25;
            if (e.isCollidedHorizontally && e.isOffsetPositionInLiquid(e.motionX,e.motionY+.6-e.posY+y,e.motionZ))
                e.motionY = .3;
        }
        // Match the common R196 tail skipped by cancelling the native physical branch.
        if (!(e instanceof EntitySquid)) {
            e.prevLimbSwingAmount = e.limbSwingAmount;
            double dx = e.posX-e.prevPosX, dz = e.posZ-e.prevPosZ;
            float amount = Math.min(1,MathHelper.sqrt_double(dx*dx+dz*dz)*4);
            e.limbSwingAmount += (amount-e.limbSwingAmount)*.4f;
            e.limbSwing += e.limbSwingAmount;
        }
        return true;
    }

    public static List<net.minecraft.core.Holder<Fluid>> immersed(Entity entity) {
        return contacts(entity, false).keySet().stream()
                .<net.minecraft.core.Holder<Fluid>>map(net.minecraft.core.registries.BuiltInRegistries.FLUID::wrapAsHolder)
                .toList();
    }
}
