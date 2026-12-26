package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ItemInWorldManager.class)
public abstract class HarvestEvents {
    @Shadow public ServerPlayer thisPlayerMP;
    @Shadow public World theWorld;

    @Inject(method="tryHarvestBlock", at=@At(value="NEW", target="net/minecraft/BlockBreakInfo", ordinal=0),
            cancellable=true)
    private void fish$break(int x, int y, int z, CallbackInfoReturnable<Boolean> ci) {
        var event = EVENT_BUS.post(new BreakBlockEvent(theWorld, new BlockPos(x,y,z),
                Highway.getBlockState(theWorld,x,y,z), thisPlayerMP));
        if (!event.isCanceled()) return;
        if (event.shouldNotifyClient() && thisPlayerMP.playerNetServerHandler != null)
            thisPlayerMP.sendPacket(new Packet53BlockChange(x,y,z,theWorld));
        ci.setReturnValue(false);
    }
}
