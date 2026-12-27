package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import java.util.List;
import java.util.OptionalInt;
import net.minecraft.CommandHandler;
import net.minecraft.ICommandSender;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandsAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CommandHandler.class, priority = 1100)
public abstract class CommandHandlerMixin implements CommandsAccess {
    @Unique
    private Commands fish$commands;

    @Override
    public Commands fish$getCommands() {
        if (this.fish$commands == null) {
            this.fish$commands = CommandBridge.createServerCommands(MinecraftServer.getServer());
        }
        return this.fish$commands;
    }

    @Override
    public void fish$rebuildCommands() {
        this.fish$commands = CommandBridge.createServerCommands(MinecraftServer.getServer());
    }

    @Inject(method = "executeCommand", at = @At("HEAD"), cancellable = true)
    private void fish$executeBrigadier(
            ICommandSender sender,
            String text,
            boolean permissionOverride,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (text == null) return;
        var event = NeoForge.EVENT_BUS.post(new CommandEvent(sender, text));
        if (event.isCanceled()) {
            cir.setReturnValue(event.getResult());
            return;
        }
        Commands commands = this.fish$getCommands();
        CommandSourceStack source = CommandSourceStack.from(MinecraftServer.getServer(), sender, permissionOverride);
        OptionalInt result = commands.tryPerformPrefixedCommand(source, text);
        if (result.isPresent()) {
            cir.setReturnValue(result.getAsInt());
        }
    }

    @Inject(method = "getPossibleCommands(Lnet/minecraft/ICommandSender;Ljava/lang/String;)Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void fish$appendBrigadierCompletions(
            ICommandSender sender,
            String input,
            CallbackInfoReturnable<List<String>> cir
    ) {
        if (input == null) return;
        List<String> brigadier = CommandBridge.collectBrigadierCompletions(
                this.fish$getCommands(),
                MinecraftServer.getServer(),
                sender,
                input
        );
        if (!brigadier.isEmpty()) {
            cir.setReturnValue(CommandBridge.mergeCompletions(brigadier, cir.getReturnValue()));
        }
    }
}
