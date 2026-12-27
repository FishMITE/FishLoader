package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.common.extensions.*;
import static net.neoforged.neoforge.common.ItemAbilities.FISHING_ROD_CAST;

@Mixin(EntityFishHook.class)
public abstract class FishingHook extends Entity {
    protected FishingHook(World world) { super(world); }
    @Shadow public EntityPlayer angler;
    @Shadow private boolean inGround;
    @Unique private ItemFishedEvent fish$catch;

    @Inject(method="getHookMaterialFromPlayer",at=@At("HEAD"),cancellable=true)
    private void fish$material(EntityPlayer player,CallbackInfoReturnable<Material> ci) {
        if (player != null && (Object)player.getHeldItemStack() instanceof IItemStackExtension stack
                && stack.canPerformAction(FISHING_ROD_CAST))
            ci.setReturnValue(((IItemExtension)player.getHeldItem()).getFishingHookMaterial(player.getHeldItemStack()));
    }

    @Redirect(method="onUpdate",at=@At(value="CONSTANT",args="classValue=net.minecraft.ItemFishingRod"))
    private boolean fish$rod(Object item,Class<?> type) {
        return (Object)angler.getHeldItemStack() instanceof IItemStackExtension stack && stack.canPerformAction(FISHING_ROD_CAST);
    }

    @Unique private boolean fish$habitat(World world,int x,int y,int z,boolean nativeResult) {
        if (world.isRemote || angler == null) return nativeResult;
        var pos = new BlockPos(x,y,z);
        var fluid = FluidState.read(world,pos);
        if (fluid.isEmpty()) return nativeResult;
        return EVENT_BUS.post(new FishingBiteEvent(angler,(EntityFishHook)(Object)this,pos,fluid,nativeResult)).getAllowed();
    }

    @Redirect(method="checkForBite",at=@At(value="INVOKE",target="Lnet/minecraft/BlockFluid;isFullWaterBlock(Lnet/minecraft/World;IIIZ)Z"))
    private boolean fish$water(World world,int x,int y,int z,boolean flag) {
        return fish$habitat(world,x,y,z,BlockFluid.isFullWaterBlock(world,x,y,z,flag));
    }

    @Inject(method="isFishInhabitedWaterBlock",at=@At("RETURN"),cancellable=true)
    private void fish$inhabited(int x,int y,int z,CallbackInfoReturnable<Boolean> ci) {
        ci.setReturnValue(fish$habitat(((EntityFishHook)(Object)this).worldObj,x,y,z,ci.getReturnValueZ()));
    }

    @Redirect(method="onUpdate",at=@At(value="INVOKE",target="Lnet/minecraft/World;isAABBInMaterial(Lnet/minecraft/AxisAlignedBB;Lnet/minecraft/Material;)Z",ordinal=0))
    private boolean fish$float(World world,AxisAlignedBB box,Material material) {
        if (world.isAABBInMaterial(box,material)) return true;
        int x = (int)Math.floor((box.minX+box.maxX)/2), y = (int)Math.floor(box.minY), z = (int)Math.floor((box.minZ+box.maxZ)/2);
        return FluidState.read(world,new BlockPos(x,y,z)).getType() instanceof FlowingFluid && fish$habitat(world,x,y,z,false);
    }

    @Shadow private int ticksCatchable;
    @Unique private boolean fish$scored, fish$spawned;

    @Inject(method="onUpdate",at=@At(value="FIELD",target="Lnet/minecraft/EntityFishHook;ticksCatchable:I",
            opcode=org.objectweb.asm.Opcodes.PUTFIELD,ordinal=2,shift=At.Shift.AFTER))
    private void fish$bite(CallbackInfo ci) {
        if (!worldObj.isRemote && angler != null)
            EVENT_BUS.post(new FishingHookBiteEvent(angler,(EntityFishHook)(Object)this,ticksCatchable));
    }

    @Redirect(method="catchFish",at=@At(value="INVOKE",target="Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z",ordinal=0))
    private boolean fish$loot(World world,Entity entity) {
        var caught = (EntityItem)entity;
        var hook = (EntityFishHook)(Object)this;
        var original = caught.getEntityItem().copy();
        var drops = new java.util.ArrayList<ItemStack>();
        drops.add(original.copy());
        fish$scored = fish$spawned = false;
        fish$catch = EVENT_BUS.post(new ItemFishedEvent(angler,hook,ItemStack.copyItemStack(angler.getHeldItemStack()),
                drops,inGround ? 2 : 1,1+rand.nextInt(6)));
        if (fish$catch.isCanceled()) return false;
        if (drops.size() == 1 && ItemStack.areItemStacksEqual(original,drops.get(0))) {
            // R196 ignores the return value for its unchanged catch.
            fish$spawned = fish$scored = true;
            return world.spawnEntityInWorld(caught);
        }
        for (var stack : new java.util.ArrayList<>(drops)) {
            if (stack == null || stack.stackSize <= 0) continue;
            var single = stack.copy();
            single.stackSize = original.stackSize;
            boolean nativeFish = !fish$scored && ItemStack.areItemStacksEqual(single,original);
            EntityItem item;
            if (nativeFish) {
                item = caught;
                item.setEntityItemStack(stack.copy());
            } else {
                item = new EntityItem(world,hook.posX,hook.posY,hook.posZ,stack.copy());
                item.motionX = caught.motionX;
                item.motionY = caught.motionY;
                item.motionZ = caught.motionZ;
            }
            if (world.spawnEntityInWorld(item)) {
                fish$spawned = true;
                fish$scored |= nativeFish;
            }
        }
        return fish$spawned;
    }

    @Inject(method="catchFish",at=@At(value="INVOKE",target="Lnet/minecraft/EntityPlayer;addStat(Lnet/minecraft/StatBase;I)V"),cancellable=true)
    private void fish$replacement(CallbackInfoReturnable<Integer> ci) {
        if (fish$spawned) return;
        ((EntityFishHook)(Object)this).setDead();
        GameEvent.REEL.emit(angler);
        ci.setReturnValue(Math.max(0,fish$catch.getRodDamage()));
    }

    // Replacements still follow R196's bait, XP, durability and hook cleanup path.
    @Redirect(method="catchFish",at=@At(value="INVOKE",target="Lnet/minecraft/EntityPlayer;addStat(Lnet/minecraft/StatBase;I)V"))
    private void fish$stat(EntityPlayer player,StatBase stat,int amount) {
        if (fish$scored) player.addStat(stat,amount);
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="catchFish",at=@At(value="FIELD",
            target="Lnet/minecraft/DedicatedServer;tournament_type:Lnet/minecraft/EnumTournamentType;"))
    private EnumTournamentType fish$tournament(EnumTournamentType original) {
        return fish$scored ? original : null;
    }

    @Redirect(method="catchFish",at=@At(value="INVOKE",target="Ljava/util/Random;nextInt(I)I"))
    private int fish$reward(java.util.Random random,int bound) {
        return Math.max(1,fish$catch.getExperience())-1;
    }

    @Redirect(method="catchFish",at=@At(value="INVOKE",target="Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z",ordinal=1))
    private boolean fish$xp(World world,Entity orb) {
        return fish$catch.getExperience() > 0 && world.spawnEntityInWorld(orb);
    }

    @Inject(method="catchFish",at=@At("TAIL"),cancellable=true)
    private void fish$reel(CallbackInfoReturnable<Integer> ci) {
        GameEvent.REEL.emit(angler);
        if (fish$catch != null) ci.setReturnValue(Math.max(0,fish$catch.getRodDamage()));
    }
}
