package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.*;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;

@Mixin(EntityPlayer.class)
public abstract class PlayerActions {
    @Shadow protected int itemInUseCount;
    @Unique private EntityPlayer fish$self() { return (EntityPlayer)(Object)this; }

    @Inject(method="dropOneItem", at=@At("HEAD"), cancellable=true)
    private void fish$toss(boolean all, CallbackInfoReturnable<EntityItem> ci) {
        EntityPlayer p = fish$self();
        var held = p.getHeldItemStack();
        if (p.worldObj.isRemote || held == null) return;
        var copy = held.copy();
        if (!all) copy.stackSize = 1;
        if (EVENT_BUS.post(new ItemTossEvent(p,copy)).isCanceled()) {
            if (p instanceof ServerPlayer s && s.playerNetServerHandler != null) s.sendContainerToPlayer(p.inventoryContainer);
            ci.setReturnValue(null);
        }
    }

    @ModifyVariable(method="addExperience(IZZ)V",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private int fish$xp(int amount) {
        if (fish$self().worldObj.isRemote || amount <= 0) return amount;
        var event = EVENT_BUS.post(new PlayerXpEvent.XpChange(fish$self(),null,amount));
        return event.isCanceled() ? 0 : Math.max(0,event.getAmount());
    }

    @Inject(method="setHeldItemInUse",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;itemInUseCount:I",
            shift=At.Shift.AFTER),cancellable=true)
    private void fish$start(CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        if (p.worldObj.isRemote) return;
        var event = EVENT_BUS.post(new Start(p,p.getItemInUse(),itemInUseCount,null));
        if (event.isCanceled() || event.getDuration() < 1) {
            p.clearItemInUse();
            ci.setReturnValue(false);
        } else itemInUseCount = event.getDuration();
    }

    @Redirect(method="onUpdate",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;itemInUse:Lnet/minecraft/ItemStack;",ordinal=0))
    private ItemStack fish$tick(EntityPlayer p) {
        var stack = p.getItemInUse();
        if (stack == null || p.worldObj.isRemote || stack != p.getHeldItemStack()) return stack;
        var event = EVENT_BUS.post(new Tick(p,stack,itemInUseCount,null));
        if (event.isCanceled()) { p.clearItemInUse(); return null; }
        itemInUseCount = Math.max(1,event.getDuration());
        return stack;
    }

    @Inject(method="stopUsingItem(Z)V",at=@At("HEAD"),cancellable=true)
    private void fish$stop(boolean flag, CallbackInfo ci) {
        var p = fish$self();
        if (!p.worldObj.isRemote && p.getItemInUse() != null &&
                EVENT_BUS.post(new Stop(p,p.getItemInUse(),itemInUseCount,null)).isCanceled()) {
            p.clearItemInUse();
            ci.cancel();
        }
    }

    @Redirect(method="onItemUseFinish",at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;onItemUseFinish(Lnet/minecraft/World;Lnet/minecraft/EntityPlayer;)V"))
    private void fish$finish(ItemStack item, World world, EntityPlayer p) {
        if (world.isRemote) { item.onItemUseFinish(world,p); return; }
        var before = item.copy();
        item.onItemUseFinish(world,p);
        var result = EVENT_BUS.post(new Finish(p,before,0,p.getHeldItemStack())).getResultStack();
        if (result != p.getHeldItemStack()) p.setHeldItemStack(result);
    }
}
