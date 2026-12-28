package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ItemInWorldManager.class)
public abstract class HarvestEvents {
    @Inject(method="tryHarvestBlock", at=@At("RETURN"))
    private void fish$notify(int x, int y, int z, CallbackInfoReturnable<Boolean> ci, @Share("fishOriginal") LocalRef<BlockState> state) {
        if (ci.getReturnValueZ())
            net.minecraft.world.level.gameevent.GameEvent.BLOCK_DESTROY.emit(theWorld, new BlockPos(x,y,z), thisPlayerMP, state.get());
    }

    @Shadow public ServerPlayer thisPlayerMP;
    @Shadow public World theWorld;

    @Inject(method="tryHarvestBlock", at=@At(value="NEW", target="net/minecraft/BlockBreakInfo", ordinal=0),
            cancellable=true)
    private void fish$break(int x, int y, int z, CallbackInfoReturnable<Boolean> ci, @Share("fishOriginal") LocalRef<BlockState> state) {
        state.set(Highway.getBlockState(theWorld,x,y,z));
        var event = EVENT_BUS.post(new BreakBlockEvent(theWorld, new BlockPos(x,y,z),
                state.get(), thisPlayerMP));
        if (!event.isCanceled()) return;
        if (event.shouldNotifyClient() && thisPlayerMP.playerNetServerHandler != null)
            StateChanges.correct(thisPlayerMP,theWorld,x,y,z);
        ci.setReturnValue(false);
    }
}
