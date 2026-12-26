package org.moddedmite.fishloader.builtin.events.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.event.CommandEvent;

@Mixin(CommandHandler.class)
public abstract class CommandEvents {
    @Inject(method="executeCommand", at=@At("HEAD"), cancellable=true)
    private void fish$command(ICommandSender sender, String text, boolean override, CallbackInfoReturnable<Integer> cir) {
        var event = EVENT_BUS.post(new CommandEvent(sender, text));
        if (event.isCanceled()) cir.setReturnValue(event.getResult());
    }
}
