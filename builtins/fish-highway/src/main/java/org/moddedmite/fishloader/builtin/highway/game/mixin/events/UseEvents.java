package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.*;
import net.neoforged.neoforge.common.ToolUseResult;
import net.neoforged.neoforge.common.ToolUseContext;
import org.moddedmite.fishloader.builtin.highway.game.item.ItemUse;
import org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.*;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.minecraft.RightClickFilter.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityPlayer.class)
public abstract class UseEvents {
    @Unique private boolean fish$forceBlock;

    @ModifyExpressionValue(method="checkForBlockActivation", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;isSneaking()Z"))
    private boolean fish$sneaking(boolean sneaking) { return sneaking && !fish$forceBlock; }

    @WrapMethod(method="onPlayerRightClick")
    private RightClickFilter fish$use(RaycastCollision hit, RightClickFilter filter, float partial, boolean ctrl,
                                       Operation<RightClickFilter> original) {
        var player = (EntityPlayer)(Object)this;
        var held = player.getHeldItemStack();
        if (held != null && hit != null && hit.isBlock() && !player.capabilities.allowEdit
                && held.has(net.minecraft.core.component.DataComponents.CAN_PLACE_ON)) {
            var click = new EquipmentRules.Click(player,held,hit.block_hit_x, hit.block_hit_y, hit.block_hit_z);
            if (!held.get(net.minecraft.core.component.DataComponents.CAN_PLACE_ON).test(player.worldObj,click.x(),click.y(),click.z()))
                filter.setAllowedActions(filter.getAllowedActions() & ~ON_ITEM_RIGHT_CLICK);
            return ScopedValue.where(EquipmentRules.CLICK, click).call(() -> highway$dispatch(player,hit,filter,partial,ctrl,original));
        }
        return highway$dispatch(player,hit,filter,partial,ctrl,original);
    }

    @Unique private RightClickFilter highway$dispatch(EntityPlayer player, RaycastCollision hit, RightClickFilter filter,
                                                      float partial, boolean ctrl, Operation<RightClickFilter> original) {
        boolean force = false;
        int allowed = filter.getAllowedActions();
        if (net.minecraft.world.item.ItemCooldowns.of(player).isOnCooldown(player.getHeldItemStack()))
            allowed &= ~(INGESTION | ON_ITEM_RIGHT_CLICK);
        if (hit != null && hit.isBlock()) {
            var event = EVENT_BUS.post(new RightClickBlock(player, hit));
            if (event.isCanceled()) {
                fish$correct(player, hit);
                if (event.getCancellationResult() != InteractionResult.PASS)
                    return fish$result(filter, event.getCancellationResult(), BLOCK_ACTIVATION);
                allowed &= ~BLOCK_ACTIVATION;
            } else {
                var stack = player.getHeldItemStack();
                force = event.getUseBlock() == TriState.TRUE;
                if (stack != null && (allowed & ON_ITEM_RIGHT_CLICK) != 0 && event.getUseItem() != TriState.FALSE) {
                    var result = ItemUse.perform(player, stack, false, () -> ToolUseContext.dispatch(player, hit, partial, true));
                    if (result == ToolUseResult.SUCCESS) return filter.setExclusive(ON_ITEM_RIGHT_CLICK);
                    if (result == ToolUseResult.DENY) {
                        fish$correct(player, hit);
                        return filter.setNoActionAllowed();
                    }
                }
                if (!force && player.isSneaking() && stack != null)
                    force = ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack).doesSneakBypassUse(
                            player.worldObj, new net.minecraft.core.BlockPos(hit.block_hit_x, hit.block_hit_y, hit.block_hit_z), player);
                if (event.getUseBlock() == TriState.FALSE) allowed &= ~BLOCK_ACTIVATION;
                if (event.getUseItem() == TriState.FALSE) allowed &= ~(INGESTION | ON_ITEM_RIGHT_CLICK);
            }
        } else if (hit != null && hit.isEntity()) {
            var event = EVENT_BUS.post(new EntityInteract(player, hit.getEntityHit(), hit.position_hit));
            if (event.isCanceled()) {
                fish$correct(player, hit);
                if (event.getCancellationResult() != InteractionResult.PASS)
                    return fish$result(filter, event.getCancellationResult(), ENTITY_INTERACTION);
                allowed &= ~ENTITY_INTERACTION;
            }
        } else if (player.worldObj.isRemote && !player.hasHeldItem()) {
            EVENT_BUS.post(new RightClickEmpty(player));
        }
        filter.setAllowedActions(allowed);
        boolean previous = fish$forceBlock;
        fish$forceBlock = force;
        try {
            return original.call(hit, filter, partial, ctrl);
        } finally {
            fish$forceBlock = previous;
        }
    }

    // R196 reaches this fallback only when neither a block nor an entity consumed the click.
    @Inject(method="onPlayerRightClick", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;getHeldItemStack()Lnet/minecraft/ItemStack;"), cancellable=true)
    private void fish$item(RaycastCollision hit, RightClickFilter filter, float partial, boolean ctrl,
                           CallbackInfoReturnable<RightClickFilter> ci) {
        var player = (EntityPlayer)(Object)this;
        if (!player.hasHeldItem() || !filter.allowsOnItemRightClick() && !filter.allowsIngestion()) return;
        var event = EVENT_BUS.post(new RightClickItem(player));
        if (event.isCanceled()) {
            fish$correct(player, hit);
            ci.setReturnValue(fish$result(filter, event.getCancellationResult(),
                    filter.allowsOnItemRightClick() ? ON_ITEM_RIGHT_CLICK : INGESTION));
        }
    }

    @Unique private static RightClickFilter fish$result(RightClickFilter filter, InteractionResult result, int bit) {
        return result == InteractionResult.SUCCESS && (filter.getAllowedActions() & bit) != 0
                ? filter.setExclusive(bit) : filter.setNoActionAllowed();
    }

    @Unique private static void fish$correct(EntityPlayer player, RaycastCollision hit) {
        if (player instanceof ServerPlayer server && server.playerNetServerHandler != null) {
            if (hit != null && hit.isBlock()) {
                StateChanges.correct(server,player.worldObj,hit.block_hit_x,hit.block_hit_y,hit.block_hit_z);
                StateChanges.correct(server,player.worldObj,hit.neighbor_block_x,hit.neighbor_block_y,hit.neighbor_block_z);
            }
            server.sendContainerToPlayer(server.inventoryContainer);
        }
    }
}
