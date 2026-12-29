package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.minecraft.util.TriState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerControllerMP.class)
public abstract class ClientDigMixin {
    @Shadow @Final private Minecraft mc;
    @Shadow @Final protected NetClientHandler netClientHandler;

    @Unique private LeftClickBlock fish$click(int x, int y, int z, EnumFace face, Action action) {
        return EVENT_BUS.post(new LeftClickBlock(mc.thePlayer, new BlockPos(x,y,z), face, action));
    }

    @Inject(method="clickBlock", at=@At("HEAD"), cancellable=true)
    private void fish$start(int x, int y, int z, EnumFace face, CallbackInfo ci,
                            @Share("click") LocalRef<LeftClickBlock> click) {
        var event = fish$click(x,y,z,face,Action.START);
        click.set(event);
        if (event.isCanceled()) ci.cancel();
    }

    @WrapWithCondition(method="clickBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;onBlockClicked(Lnet/minecraft/World;IIILnet/minecraft/EntityPlayer;)V"))
    private boolean fish$block(Block block, World level, int x, int y, int z, EntityPlayer player,
                               @Share("click") LocalRef<LeftClickBlock> click) {
        return click.get().getUseBlock() != TriState.FALSE;
    }

    // Creative clicks use a separate instant-break branch. In survival allow the block callback
    // before deciding whether to predict an instant break or begin accumulating damage.
    @Inject(method="clickBlock", at={
            @At(value="INVOKE", target="Lnet/minecraft/PlayerControllerMP;onPlayerDestroyBlock(IIILnet/minecraft/EnumFace;)Z"),
            @At(value="FIELD", opcode=org.objectweb.asm.Opcodes.PUTFIELD,
                    target="Lnet/minecraft/PlayerControllerMP;isHittingBlock:Z")}, cancellable=true)
    private void fish$mine(CallbackInfo ci, @Share("click") LocalRef<LeftClickBlock> click) {
        if (click.get().getUseItem() == TriState.FALSE) ci.cancel();
    }

    @Inject(method="onPlayerDamageBlock", at=@At("HEAD"), cancellable=true)
    private void fish$hold(int x, int y, int z, EnumFace face, CallbackInfo ci) {
        var event = fish$click(x,y,z,face,Action.CLIENT_HOLD);
        if (event.isCanceled() || event.getUseItem() == TriState.FALSE && !mc.thePlayer.inCreativeMode()) ci.cancel();
    }

    @Inject(method="onPlayerDamageBlock", at=@At(value="FIELD",
            target="Lnet/minecraft/EnumSignal;digging_block_complete:Lnet/minecraft/EnumSignal;"), cancellable=true)
    private void fish$stop(int x, int y, int z, EnumFace face, CallbackInfo ci) {
        var event = fish$click(x,y,z,face,Action.STOP);
        if (event.isCanceled() || event.getUseItem() == TriState.FALSE) {
            var controller = (PlayerControllerMP)(Object)this;
            controller.isHittingBlock = true;
            controller.resetBlockRemoving();
            ci.cancel();
        }
    }

    @Inject(method="onPlayerDestroyBlock", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/WorldClient;getBlockMetadata(III)I"), cancellable=true)
    private void fish$break(int x, int y, int z, EnumFace face, CallbackInfoReturnable<Boolean> ci) {
        var event = new BreakBlockEvent(mc.theWorld, new BlockPos(x,y,z),
                Highway.getBlockState(mc.theWorld,x,y,z), mc.thePlayer);
        if (EVENT_BUS.post(event).isCanceled()) ci.setReturnValue(false);
    }

    @Inject(method="sendDiggingPacket",at=@At("HEAD"),cancellable=true)
    private void highway$dig(EnumSignal signal,int x,int y,int z,EnumFace face,CallbackInfo ci) {
        if (signal == EnumSignal.digging_block_cancel) fish$click(x,y,z,face,Action.ABORT);
        if (!(mc.theWorld.provider instanceof Dimensions.Provider)) return;
        ci.cancel();
        PayloadSession.of(netClientHandler.getNetManager()).dig(mc.thePlayer,signal,x,y,z,face);
    }

    @Inject(method="sameToolAndBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;areItemStacksEqual(Lnet/minecraft/ItemStack;Lnet/minecraft/ItemStack;ZZZZ)Z"),
            cancellable=true)
    private void highway$tool(int x, int y, int z, CallbackInfoReturnable<Boolean> result,
            @com.llamalad7.mixinextras.sugar.Local(index=4) ItemStack previous,
            @com.llamalad7.mixinextras.sugar.Local(index=5) ItemStack current) {
        if (previous != null) result.setReturnValue(!((net.neoforged.neoforge.common.extensions.IItemStackExtension)
                (Object)previous).shouldCauseBlockBreakReset(current));
    }
}
