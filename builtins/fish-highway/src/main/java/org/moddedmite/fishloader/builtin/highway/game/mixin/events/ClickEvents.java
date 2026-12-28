package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ItemInWorldManager.class)
public abstract class ClickEvents {
    @Shadow public ServerPlayer thisPlayerMP;
    @Shadow public World theWorld;

    @Inject(method="onBlockClicked", at=@At("HEAD"), cancellable=true)
    private void fish$left(int x, int y, int z, EnumFace face, CallbackInfo ci) {
        if (!EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(thisPlayerMP,x,y,z,face)).isCanceled()) return;
        if (thisPlayerMP.playerNetServerHandler != null) {
            if (thisPlayerMP.playerNetServerHandler.netManager instanceof
                    org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession.Access link)
                link.highway$payloads().cancelDig();
            StateChanges.correct(thisPlayerMP,theWorld,x,y,z);
        }
        ci.cancel();
    }
}
