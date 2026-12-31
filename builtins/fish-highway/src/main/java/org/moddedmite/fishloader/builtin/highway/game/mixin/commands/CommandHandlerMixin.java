package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.CommandHandler;
import net.minecraft.ICommand;
import net.minecraft.ICommandSender;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionResolver;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandsAccess;
import org.moddedmite.fishloader.builtin.highway.game.commands.LegacyCommandPermissions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(value = CommandHandler.class, priority = 1100)
public abstract class CommandHandlerMixin implements CommandsAccess {
    @Unique
    private static final ScopedValue<PermissionSet> FISH_LEGACY_PERMISSIONS = ScopedValue.newInstance();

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
                input -> ScopedValue.where(FISH_LEGACY_PERMISSIONS, source.permissions())
                        .call(() -> OptionalInt.of(legacy.call(sender, input, permissionOverride))))
                .orElseThrow();
    }

    @WrapOperation(
            method = "executeCommand",
            slice = @Slice(to = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Minecraft;inDevMode()Z")
    )
    private boolean fish$gateLegacyDevBranches(Operation<Boolean> original) {
        if (FISH_LEGACY_PERMISSIONS.isBound()) {
            return FISH_LEGACY_PERMISSIONS.get().hasPermission(Permissions.COMMANDS_OWNER);
        }
        return original.call();
    }

    @WrapOperation(
            method = "executeCommand",
            slice = @Slice(
                    from = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"),
                    to = @At(value = "NEW", target = "net/minecraft/CommandNotFoundException")
            ),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Minecraft;inDevMode()Z")
    )
    private boolean fish$delegateLegacyDisableFlag(Operation<Boolean> original) {
        return true;
    }

    @WrapOperation(
            method = "isUserPrivileged",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Minecraft;inDevMode()Z")
    )
    private boolean fish$gateLegacyPrivilegedUser(Operation<Boolean> original) {
        if (FISH_LEGACY_PERMISSIONS.isBound()) {
            return FISH_LEGACY_PERMISSIONS.get().hasPermission(Permissions.COMMANDS_OWNER);
        }
        return original.call();
    }

    @WrapOperation(
            method = {
                    "executeCommand",
                    "getPossibleCommands(Lnet/minecraft/ICommandSender;Ljava/lang/String;)Ljava/util/List;",
                    "getPossibleCommands(Lnet/minecraft/ICommandSender;)Ljava/util/List;"
            },
            at = @At(value = "INVOKE", target = "Lnet/minecraft/ICommand;canCommandSenderUseCommand(Lnet/minecraft/ICommandSender;)Z")
    )
    private boolean fish$checkLegacyCommandPermission(
            ICommand command,
            ICommandSender sender,
            Operation<Boolean> original
    ) {
        if (FISH_LEGACY_PERMISSIONS.isBound()) {
            return LegacyCommandPermissions.canUse(command, FISH_LEGACY_PERMISSIONS.get(), () -> original.call(command, sender));
        }
        return LegacyCommandPermissions.canUse(command, sender, false, () -> original.call(command, sender));
    }

    @WrapOperation(
            method = "getPossibleCommands(Lnet/minecraft/ICommandSender;Ljava/lang/String;)Ljava/util/List;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/ICommand;addTabCompletionOptions(Lnet/minecraft/ICommandSender;[Ljava/lang/String;)Ljava/util/List;")
    )
    private List<?> fish$gateLegacyTabCompletion(
            ICommand command,
            ICommandSender sender,
            String[] args,
            Operation<List<?>> original
    ) {
        if (!LegacyCommandPermissions.canUse(command, sender, false, () -> command.canCommandSenderUseCommand(sender))) {
            return null;
        }
        return original.call(command, sender, args);
    }

    @WrapMethod(method = "getPossibleCommands(Lnet/minecraft/ICommandSender;Ljava/lang/String;)Ljava/util/List;")
    private List<String> fish$completeCommands(
            ICommandSender sender,
            String input,
            Operation<List<String>> legacy
    ) {
        if (input == null) {
            return legacy.call(sender, null);
        }
        Commands commands = this.fish$getCommands();
        String clean = input.stripLeading();
        if (clean.startsWith(Commands.COMMAND_PREFIX)) {
            clean = clean.substring(1);
        }
        int space = clean.indexOf(' ');
        MinecraftServer server = MinecraftServer.getServer();
        if (space >= 0) {
            String rootName = clean.substring(0, space);
            if (CommandBridge.isBrigadierRoot(commands, rootName)) {
                return CommandBridge.collectBrigadierCompletions(commands, server, sender, input);
            }
            return legacy.call(sender, input);
        }
        List<String> legacyResults = legacy.call(sender, input);
        List<String> filteredLegacy = CommandBridge.filterNonBrigadierCompletions(commands, legacyResults);
        List<String> brigadier = CommandBridge.collectBrigadierCompletions(commands, server, sender, input);
        PermissionSet permissions = PermissionResolver.resolve(server, sender, false);
        List<String> hardcoded = CommandBridge.collectHardcodedRootCompletions(commands, permissions, clean);
        List<String> combinedLegacy = CommandBridge.mergeCompletions(hardcoded, filteredLegacy);
        return CommandBridge.mergeCompletions(brigadier, combinedLegacy);
    }
}
