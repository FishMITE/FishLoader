package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.moddedmite.fishloader.builtin.highway.game.commands.TestNoticeChat;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.objectweb.asm.Opcodes;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(Minecraft.class)
public abstract class ClientEvents {
    // Both loadWorld overloads use this assignment, including dimension switches and disconnects.
    @WrapOperation(method="loadWorld(Lnet/minecraft/WorldClient;Ljava/lang/String;)V",
            at=@At(value="FIELD", target="Lnet/minecraft/Minecraft;theWorld:Lnet/minecraft/WorldClient;",
                    opcode=Opcodes.PUTFIELD))
    private void fish$world(Minecraft client, WorldClient next, Operation<Void> assign) {
        WorldClient previous = client.theWorld;
        if (previous != next && previous != null) {
            try { EVENT_BUS.post(new LevelEvent.Unload(previous)); }
            finally { org.moddedmite.fishloader.builtin.highway.game.client.model.ModelRefresh.discard(previous); }
        }
        assign.call(client, next);
        TestNoticeChat.onWorldLoaded(previous, next);
    }

    @Inject(method="clickMouse", at=@At(value="INVOKE",
            target="Lnet/minecraft/InventoryPlayer;getCurrentItemStack()Lnet/minecraft/ItemStack;"))
    private void fish$empty(int button, CallbackInfo ci) {
        var client = (Minecraft)(Object)this;
        if (button == 0 && client.objectMouseOver == null)
            EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty(client.thePlayer));
    }

    @Inject(method="runTick", at=@At("HEAD"))
    private void fish$pre(CallbackInfo ci) {
        org.moddedmite.fishloader.config.ConfigAccess.tick(false);
        net.neoforged.fml.config.ModConfig.tick(false);
        EVENT_BUS.post(new ClientTickEvent.Pre());
    }

    @Inject(method="runTick", at=@At("RETURN"))
    private void fish$post(CallbackInfo ci) {
        EVENT_BUS.post(new ClientTickEvent.Post());
        TestNoticeChat.onClientTick((Minecraft)(Object)this);
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;handleMouseInput()V"))
    private void highway$mouse(GuiScreen screen, Operation<Void> original) {
        ScreenHooks.mouse(screen, (Minecraft)(Object)this, () -> original.call(screen));
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;handleKeyboardInput()V"))
    private void highway$keyboard(GuiScreen screen, Operation<Void> original) {
        ScreenHooks.keyboard(screen, () -> original.call(screen));
    }

    @WrapMethod(method="displayGuiScreen")
    private void fish$screen(GuiScreen next, Operation<Void> original) {
        var current = ((Minecraft)(Object)this).currentScreen;
        var opening = EVENT_BUS.post(new ScreenEvent.Opening(current, next));
        if (opening.isCanceled()) return;
        if (current != null) EVENT_BUS.post(new ScreenEvent.Closing(current));
        original.call(opening.getNewScreen());
    }
}
