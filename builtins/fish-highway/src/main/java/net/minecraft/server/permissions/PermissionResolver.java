package net.minecraft.server.permissions;

import javax.annotation.Nullable;
import net.minecraft.ICommandSender;
import net.minecraft.Minecraft;
import net.minecraft.RConConsoleSource;
import net.minecraft.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * Resolves MITE 3-tier permissions:
 * <ul>
 *   <li>Integrated server in dev mode: all players and console receive {@link PermissionLevel#DEV}.</li>
 *   <li>Dedicated server in dev mode: only console/RCON and OP players receive {@link PermissionLevel#DEV}.</li>
 *   <li>Non-dev mode: console/RCON, OP players, and integrated host receive {@link PermissionLevel#SERVER};
 *       regular players receive {@link PermissionLevel#EVERYONE}.</li>
 *   <li>{@link PermissionLevel#DEV} grants every permission including all atoms and commands.</li>
 * </ul>
 */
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
            return PermissionLevel.DEV;
        }
        if (isFakePlayer) {
            return PermissionLevel.EVERYONE;
        }
        if (isConsole) {
            return devMode ? PermissionLevel.DEV : PermissionLevel.SERVER;
        }
        if (isPlayer) {
            if (!dedicatedServer) {
                if (devMode) {
                    return PermissionLevel.DEV;
                }
                return (isLocalHost || isOpped) ? PermissionLevel.SERVER : PermissionLevel.EVERYONE;
            }
            if (isOpped) {
                return devMode ? PermissionLevel.DEV : PermissionLevel.SERVER;
            }
            return PermissionLevel.EVERYONE;
        }
        return PermissionLevel.EVERYONE;
    }

    public static PermissionLevel resolveLevel(
            @Nullable MinecraftServer server,
            @Nullable ICommandSender sender,
            boolean permissionOverride,
            boolean devMode
    ) {
        if (permissionOverride) {
            return PermissionLevel.DEV;
        }
        if (sender == null || sender instanceof FakePlayer) {
            return PermissionLevel.EVERYONE;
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
        if (sender.canCommandSenderUseCommand(2, "")) {
            return devMode ? PermissionLevel.DEV : PermissionLevel.SERVER;
        }
        return PermissionLevel.EVERYONE;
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
        return permissions.hasPermission(Permissions.DEV);
    }
}
