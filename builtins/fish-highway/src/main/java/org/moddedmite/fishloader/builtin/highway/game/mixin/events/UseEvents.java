package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityPlayer.class)
public abstract class UseEvents {
    @Inject(method="onPlayerRightClick", at=@At("HEAD"), cancellable=true)
    private void fish$use(RaycastCollision hit, RightClickFilter filter, float partial, boolean ctrl,
                          CallbackInfoReturnable<RightClickFilter> ci) {
        var player = (EntityPlayer)(Object)this;
        PlayerInteractEvent event;
        if (hit != null && hit.isBlock()) event = new PlayerInteractEvent.RightClickBlock(player,hit);
        else if (hit != null && hit.isEntity()) event = new PlayerInteractEvent.EntityInteract(player,hit.getEntityHit());
        else event = new PlayerInteractEvent.RightClickItem(player);
        if (!EVENT_BUS.post(event).isCanceled()) return;
        if (player instanceof ServerPlayer server && server.playerNetServerHandler != null) {
            if (hit != null && hit.isBlock()) {
                StateChanges.correct(server,player.worldObj,hit.block_hit_x,hit.block_hit_y,hit.block_hit_z);
                StateChanges.correct(server,player.worldObj,hit.neighbor_block_x,hit.neighbor_block_y,hit.neighbor_block_z);
            }
            server.sendContainerToPlayer(server.inventoryContainer);
        }
        ci.setReturnValue(filter.setNoActionAllowed());
    }
}
