package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.neoforged.neoforge.event.entity.player.*;

@Mixin(ItemBow.class)
public abstract class BowActions {
    // R196 normally sends the arrow before setHeldItemInUse can be vetoed.
    @Redirect(method="onItemRightClick",at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;sendPacketToAssociatedPlayers(Lnet/minecraft/Packet;Z)V"))
    private void fish$defer(EntityPlayer player,Packet signal,boolean includeSelf,
            @com.llamalad7.mixinextras.sugar.Share("arrow") com.llamalad7.mixinextras.sugar.ref.LocalRef<Packet> pending) {
        pending.set(signal);
    }

    @Inject(method="onItemRightClick",at=@At("RETURN"))
    private void fish$send(EntityPlayer player,float partial,boolean flag,CallbackInfoReturnable<Boolean> ci,
            @com.llamalad7.mixinextras.sugar.Share("arrow") com.llamalad7.mixinextras.sugar.ref.LocalRef<Packet> pending) {
        if (pending.get()!=null && player.getItemInUse()!=null)
            player.sendPacketToAssociatedPlayers(pending.get(),false);
    }

    @WrapMethod(method="onItemRightClick")
    private boolean fish$nock(EntityPlayer p,float partial,boolean flag,Operation<Boolean> original) {
        if (p.worldObj.isRemote) return original.call(p,partial,flag);
        boolean ammo = p.inventory.getReadiedArrow() != null || p.inCreativeMode();
        if (EVENT_BUS.post(new ArrowNockEvent(p,p.getHeldItemStack(),ammo)).isCanceled()) return false;
        boolean ok = original.call(p,partial,flag);
        if (ok && p.getItemInUse() == null) {
            p.nocked_arrow = null;
            return false;
        }
        return ok;
    }

    @WrapMethod(method="onPlayerStoppedUsing")
    private void fish$loose(ItemStack bow,World world,EntityPlayer p,int remaining,Operation<Void> original) {
        if (!world.isRemote) {
            int max = bow.getMaxItemUseDuration();
            var event = EVENT_BUS.post(new ArrowLooseEvent(p,bow,max-remaining));
            if (event.isCanceled()) { p.nocked_arrow = null; return; }
            remaining = max - Math.max(0,Math.min(max,event.getCharge()));
        }
        original.call(bow,world,p,remaining);
    }
}
