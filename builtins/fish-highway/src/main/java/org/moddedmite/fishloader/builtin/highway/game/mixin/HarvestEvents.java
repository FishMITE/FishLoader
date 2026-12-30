package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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
    @Redirect(method="tryHarvestBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/ServerPlayer;getCurrentPlayerStrVsBlock(IIIZ)F"))
    private float fish$harvest(ServerPlayer player, int x, int y, int z, boolean harvest) {
        var state = Highway.getBlockState(theWorld, x, y, z);
        var pos = new BlockPos(x, y, z);
        return EVENT_BUS.post(new PlayerEvent.HarvestCheck(player, state, theWorld, pos,
                state.canHarvestBlock(theWorld, pos, player))).canHarvest() ? 1 : 0;
    }

    @Unique private boolean highway$willHarvest;

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="tryHarvestBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemInWorldManager;removeBlock(III)Z"))
    private boolean highway$remove(ItemInWorldManager manager, int x, int y, int z,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original,
            @com.llamalad7.mixinextras.sugar.Local(index=6) boolean harvest) {
        if (!thisPlayerMP.isCurrentToolAdventureModeExempt(x,y,z)) return false;
        boolean previous = highway$willHarvest;
        highway$willHarvest = harvest && !manager.isCreative();
        try {
            if (highway$willHarvest) WorldComponents.HARVEST.get().reserve(theWorld.getBlockTileEntity(x,y,z));
            return original.call(manager, x, y, z);
        }
        finally { highway$willHarvest = previous; }
    }

    @Redirect(method="removeBlock", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/World;setBlockToAir(III)Z"))
    private boolean highway$destroy(World level, int x, int y, int z) {
        var state = Highway.getBlockState(level, x, y, z);
        return state.onDestroyedByPlayer(level, new BlockPos(x, y, z), thisPlayerMP,
                thisPlayerMP.getHeldItemStack(), highway$willHarvest, state.getFluidState());
    }

    // R196 otherwise charges tool wear even when the block refused removal.
    @Inject(method="tryHarvestBlock", at=@At(value="INVOKE", target="Lnet/minecraft/ItemInWorldManager;isCreative()Z",
            ordinal=0), slice=@Slice(from=@At(value="INVOKE", target="Lnet/minecraft/ItemInWorldManager;removeBlock(III)Z")),
            cancellable=true)
    private void highway$refused(int x, int y, int z, CallbackInfoReturnable<Boolean> result,
            @com.llamalad7.mixinextras.sugar.Local(index=8) boolean removed) {
        if (removed) return;
        if (thisPlayerMP.playerNetServerHandler != null) StateChanges.correct(thisPlayerMP, theWorld, x, y, z);
        result.setReturnValue(false);
    }

    @Inject(method="tryHarvestBlock", at=@At("RETURN"))
    private void fish$notify(int x, int y, int z, CallbackInfoReturnable<Boolean> ci, @Share("fishOriginal") LocalRef<BlockState> state) {
        if (ci.getReturnValueZ())
            net.minecraft.world.level.gameevent.GameEvent.BLOCK_DESTROY.emit(theWorld, new BlockPos(x,y,z), thisPlayerMP, state.get());
    }

    @Shadow public ServerPlayer thisPlayerMP;
    @Shadow public World theWorld;

    // Native adventure mode can return before the BreakBlockEvent injection point.
    @Inject(method="tryHarvestBlock", at=@At("HEAD"), cancellable=true)
    private void highway$permission(int x, int y, int z, CallbackInfoReturnable<Boolean> ci) {
        if (thisPlayerMP.isCurrentToolAdventureModeExempt(x,y,z)) return;
        if (thisPlayerMP.playerNetServerHandler != null) StateChanges.correct(thisPlayerMP,theWorld,x,y,z);
        ci.setReturnValue(false);
    }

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

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "tryHarvestBlock")
    private boolean highway$portable(int x, int y, int z,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        var harvest = new WorldComponents.Harvest();
        try {
            return ScopedValue.where(WorldComponents.HARVEST, harvest).call(() -> original.call(x,y,z));
        } finally {
            harvest.finish(theWorld, x,y,z);
        }
    }

    // A subclass can implement onBlockDestroyed without delegating to Item.
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="tryHarvestBlock",
            at=@At(value="INVOKE", target="Lnet/minecraft/Item;onBlockDestroyed(Lnet/minecraft/BlockBreakInfo;)Z"))
    private boolean highway$destroy(Item item, BlockBreakInfo info,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        var stack = info.getHarvesterItemStack();
        if (stack == null || stack.getItem() != item || item instanceof ItemTool
                || !stack.has(net.minecraft.core.component.DataComponents.TOOL)) return original.call(item, info);
        int count = stack.stackSize, damage = stack.getItemDamage();
        boolean used = ScopedValue.where(RuleScopes.DESTROYING, info).call(() -> original.call(item, info));
        if (stack != thisPlayerMP.getHeldItemStack() || count != stack.stackSize || damage != stack.getItemDamage()) return used;
        return MiteRules.wearTool(stack, info) || used;
    }
}
