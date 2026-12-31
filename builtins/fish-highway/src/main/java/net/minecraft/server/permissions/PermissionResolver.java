package net.minecraft.server.permissions;

import javax.annotation.Nullable;
import net.minecraft.ICommandSender;
import net.minecraft.Minecraft;
import net.minecraft.RConConsoleSource;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.util.FakePlayer;

/** R196 operators resolve to admins. Development and explicit overrides retain owner command access. */
public final class PermissionResolver {
    private PermissionResolver() {}

    public static boolean isDevMode() {
        try {
            return Minecraft.inDevMode();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static PermissionLevel resolveLevel(
            boolean dedicatedServer,
            boolean isConsole,
            boolean isPlayer,
            boolean isOpped,
            boolean isLocalHost,
            boolean isFakePlayer,
            boolean permissionOverride,
            boolean devMode
    ) {
        if (permissionOverride) {
            return PermissionLevel.OWNERS;
        }
        if (isFakePlayer) {
            return PermissionLevel.ALL;
        }
        if (isConsole) {
            return devMode ? PermissionLevel.OWNERS : PermissionLevel.ADMINS;
        }
        if (isPlayer) {
            if (!dedicatedServer) {
                if (devMode) {
                    return PermissionLevel.OWNERS;
                }
                return (isLocalHost || isOpped) ? PermissionLevel.ADMINS : PermissionLevel.ALL;
            }
            if (isOpped) {
                return devMode ? PermissionLevel.OWNERS : PermissionLevel.ADMINS;
            }
            return PermissionLevel.ALL;
        }
        return PermissionLevel.ALL;
    }

    public static PermissionLevel resolveLevel(
            @Nullable MinecraftServer server,
            @Nullable ICommandSender sender,
            boolean permissionOverride,
            boolean devMode
    ) {
        if (permissionOverride) {
            return PermissionLevel.OWNERS;
        }
        if (sender == null || sender instanceof FakePlayer) {
            return PermissionLevel.ALL;
        }
        if (sender instanceof ServerPlayer player) {
            MinecraftServer srv = server != null ? server : player.mcServer;
            boolean dedicated = srv != null && srv.isDedicatedServer();
            String name = player.getEntityName();
            boolean isLocalHost = srv != null && !dedicated && name != null && name.equals(srv.getServerOwner());
            boolean isOpped = srv != null && srv.getConfigurationManager() != null && name != null
                    && srv.getConfigurationManager().isPlayerOpped(name);
            return resolveLevel(dedicated, false, true, isOpped, isLocalHost, false, false, devMode);
        }
        boolean dedicated = server != null && server.isDedicatedServer();
        if (sender instanceof MinecraftServer || sender instanceof RConConsoleSource) {
            return resolveLevel(dedicated, true, false, false, false, false, false, devMode);
        }
        for (int level = 4; level > 0; level--)
            if (sender.canCommandSenderUseCommand(level, "")) return PermissionLevel.byId(level);
        return PermissionLevel.ALL;
    }

    public static PermissionSet resolve(
            @Nullable MinecraftServer server,
            @Nullable ICommandSender sender,
            boolean permissionOverride
    ) {
        return PermissionSet.of(resolveLevel(server, sender, permissionOverride, isDevMode()));
    }

    public static PermissionSet resolve(@Nullable ServerPlayer player) {
        return resolve(player != null ? player.mcServer : null, player, false);
    }

    public static boolean hasDev(@Nullable ServerPlayer player) {
        if (player == null) {
            return false;
        }
        PermissionSet permissions = player instanceof PermissionSetSupplier supplier
                ? supplier.permissions()
                : resolve(player);
        return permissions.hasPermission(Permissions.COMMANDS_OWNER);
    }
}
