package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.CommandHandler;
import net.minecraft.ICommandSender;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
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

    @WrapMethod(method = "executeCommand")
    private int fish$executeBrigadier(ICommandSender sender, String text, boolean permissionOverride,
                                      Operation<Integer> legacy) {
        if (text == null) return legacy.call(sender, null, permissionOverride);
        CommandSourceStack source = CommandSourceStack.from(MinecraftServer.getServer(), sender, permissionOverride);
        return fish$getCommands().tryPerformPrefixedCommand(source, text,
                input -> OptionalInt.of(legacy.call(sender, input, permissionOverride))).orElseThrow();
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
