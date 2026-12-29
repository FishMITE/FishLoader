package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action;
import org.moddedmite.fishloader.builtin.highway.game.events.DigEvents;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ItemInWorldManager.class)
public abstract class ClickEvents implements DigEvents {
    @Shadow public ServerPlayer thisPlayerMP;
    @Shadow public World theWorld;
    @Unique private BlockPos fish$dig;
    @Unique private EnumFace fish$face;

    @Inject(method="setWorld", at=@At("HEAD"))
    private void fish$reset(CallbackInfo ci) { fish$dig = null; }

    @Inject(method="onBlockClicked", at=@At("HEAD"), cancellable=true)
    private void fish$left(int x, int y, int z, EnumFace face, CallbackInfo ci,
                           @Share("click") LocalRef<LeftClickBlock> click) {
        fish$dig = null;
        var event = EVENT_BUS.post(new LeftClickBlock(thisPlayerMP, new BlockPos(x,y,z), face, Action.START));
        click.set(event);
        if (!event.isCanceled()) return;
        fish$reject(x,y,z);
        ci.cancel();
    }

    @WrapWithCondition(method="onBlockClicked", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;onBlockClicked(Lnet/minecraft/World;IIILnet/minecraft/EntityPlayer;)V"))
    private boolean fish$block(Block block, World level, int x, int y, int z, EntityPlayer player,
                               @Share("click") LocalRef<LeftClickBlock> click) {
        return click.get().getUseBlock() != TriState.FALSE;
    }

    @ModifyExpressionValue(method="onBlockClicked", at=@At(value="INVOKE",
            target="Lnet/minecraft/ServerPlayer;getDamageVsBlock(IIIZ)F"))
    private float fish$start(float speed, int x, int y, int z, EnumFace face,
                             @Share("click") LocalRef<LeftClickBlock> click) {
        if (click.get().getUseItem() == TriState.FALSE || speed <= 0) {
            fish$reject(x,y,z);
            return 0;
        }
        if (speed < 1) {
            fish$dig = click.get().getPos();
            fish$face = face;
        }
        return speed;
    }

    @Unique private void fish$reject(int x, int y, int z) {
        if (thisPlayerMP.playerNetServerHandler == null) return;
        if (thisPlayerMP.playerNetServerHandler.netManager instanceof PayloadSession.Access link)
            link.highway$payloads().cancelDig();
        StateChanges.correct(thisPlayerMP,theWorld,x,y,z);
    }

    @Override public boolean highway$finish(BlockPos pos) {
        if (!pos.equals(fish$dig)) return false;
        fish$dig = null;
        var event = EVENT_BUS.post(new LeftClickBlock(thisPlayerMP, pos, fish$face, Action.STOP));
        return !event.isCanceled() && event.getUseItem() != TriState.FALSE;
    }

    @Override public void highway$abort(BlockPos pos) {
        if (!pos.equals(fish$dig)) return;
        fish$dig = null;
        EVENT_BUS.post(new LeftClickBlock(thisPlayerMP, pos, fish$face, Action.ABORT));
    }
}
