package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.NetClientHandler;
import net.minecraft.Packet1Login;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.SuggestionBox;
import net.neoforged.neoforge.client.ClientCommandHandler;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ClientCommandState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetClientHandler.class)
public abstract class NetClientHandlerMixin implements ClientCommandState.Holder {
    @Unique
    private final ClientCommandState fish$commandState = createCommandState();

    @Unique
    private static ClientCommandState createCommandState() {
        ClientCommandState state = new ClientCommandState();
        state.setTreeTransform(serverBox -> ClientCommandHandler.mergeServerCommands(serverBox, CommandBuildContext.builtin()));
        return state;
    }

    @Override
    public ClientCommandState fish$commandState() {
        return this.fish$commandState;
    }

    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void fish$initClientCommandsOnLogin(Packet1Login packet, CallbackInfo ci) {
        this.fish$commandState.setSuggestionBox(
                ClientCommandHandler.mergeServerCommands(SuggestionBox.EMPTY, CommandBuildContext.builtin())
        );
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void fish$handleCommandPayload(Packet250CustomPayload packet, CallbackInfo ci) {
        if (this.fish$commandState.receive(packet)) {
            ci.cancel();
        }
    }
}
