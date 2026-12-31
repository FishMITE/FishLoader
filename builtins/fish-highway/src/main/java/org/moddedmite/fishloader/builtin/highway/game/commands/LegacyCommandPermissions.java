package org.moddedmite.fishloader.builtin.highway.game.commands;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.CommandBase;
import net.minecraft.CommandXP;
import net.minecraft.ICommand;
import net.minecraft.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionResolver;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;

/**
 * Single source of truth for classifying and enforcing MITE's 3-tier permissions
 * ({@link PermissionLevel#ALL}, {@link PermissionLevel#ADMINS}, {@link PermissionLevel#OWNERS})
 * on legacy {@link ICommand} and {@code EnumCommand} entries.
 */
public final class LegacyCommandPermissions {
    private static final Set<String> LEGACY_EVERYONE = Set.of(
            "help", "tell", "w", "msg", "me", "list"
    );
    private static final Set<String> LEGACY_SERVER = Set.of(
            "op", "deop", "stop", "save-all", "save-off", "save-on",
            "ban", "ban-ip", "banlist", "pardon", "pardon-ip",
            "kick", "whitelist", "setidletimeout", "publish", "say"
    );
    private static final Set<String> LEGACY_DEV = Set.of(
            "time", "gamemode", "difficulty", "defaultgamemode", "kill",
            "toggledownfall", "weather", "tp", "give", "effect", "enchant",
            "seed", "debug", "spawnpoint", "gamerule", "clear",
            "spreadplayers", "playsound"
    );

    public record SubLiteral(String name, PermissionLevel level, boolean executable, boolean takesArgs) {}

    public record HardcodedCommand(
            String root,
            PermissionLevel level,
            boolean rootExecutable,
            boolean rootTakesArgs,
            List<SubLiteral> subLiterals
    ) {}

    private static final List<HardcodedCommand> HARDCODED_COMMANDS = List.of(
            // EVERYONE (6)
            new HardcodedCommand("skill", PermissionLevel.ALL, false, true, List.of()),
            new HardcodedCommand("mute", PermissionLevel.ALL, true, false, List.of()),
            new HardcodedCommand("pushout", PermissionLevel.ALL, true, false, List.of()),
            new HardcodedCommand("learn", PermissionLevel.ALL, false, true, List.of()),
            new HardcodedCommand("abandon", PermissionLevel.ALL, false, true, List.of()),
            new HardcodedCommand("hunger", PermissionLevel.ALL, true, false, List.of()),

            // DEV single-word no-arg (31)
            new HardcodedCommand("village", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("hour", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("grace", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("heal", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("nourish", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("starve", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("test", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("bolt", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("end", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("thirst", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("grow", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("tame", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("mobs", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("peaceful", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("hostile", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("malnourish", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("slaughter", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("spawning", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("killall", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("killmobs", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("nomobs", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("recall", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("corrupt", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("crash", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("books", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("noliquid", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("bb", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("cavern", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("cavern+", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("cavern!", PermissionLevel.OWNERS, true, false, List.of()),
            new HardcodedCommand("drill", PermissionLevel.OWNERS, true, false, List.of()),

            // DEV single-word executable with optional args (2)
            new HardcodedCommand("decoy", PermissionLevel.OWNERS, true, true, List.of()),
            new HardcodedCommand("fill", PermissionLevel.OWNERS, true, true, List.of()),

            // DEV single-word prefix-arg (11)
            new HardcodedCommand("level", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("health", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("satiation", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("nutrition", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("metadata", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("timber", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("protein", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("phytonutrients", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("insulin", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("achievement", PermissionLevel.OWNERS, false, true, List.of()),
            new HardcodedCommand("layermd", PermissionLevel.OWNERS, false, true, List.of()),

            // DEV single-word prefix-arg + literal subcommand (1)
            new HardcodedCommand("layer", PermissionLevel.OWNERS, false, true, List.of(
                    new SubLiteral("air", PermissionLevel.OWNERS, true, false)
            )),

            // DEV multi-word (6)
            new HardcodedCommand("night", PermissionLevel.OWNERS, false, false, List.of(
                    new SubLiteral("vision", PermissionLevel.OWNERS, true, false)
            )),
            new HardcodedCommand("damage", PermissionLevel.OWNERS, false, false, List.of(
                    new SubLiteral("armor", PermissionLevel.OWNERS, true, false),
                    new SubLiteral("item", PermissionLevel.OWNERS, true, true)
            )),
            new HardcodedCommand("repair", PermissionLevel.OWNERS, false, false, List.of(
                    new SubLiteral("item", PermissionLevel.OWNERS, true, false)
            )),
            new HardcodedCommand("essential", PermissionLevel.OWNERS, false, false, List.of(
                    new SubLiteral("fats", PermissionLevel.OWNERS, false, true)
            )),
            new HardcodedCommand("spawn", PermissionLevel.OWNERS, false, false, List.of(
                    new SubLiteral("animals", PermissionLevel.OWNERS, true, false),
                    new SubLiteral("squids", PermissionLevel.OWNERS, true, false),
                    new SubLiteral("bats", PermissionLevel.OWNERS, true, false),
                    new SubLiteral("mobs", PermissionLevel.OWNERS, true, false)
            )),
            new HardcodedCommand("tile", PermissionLevel.OWNERS, false, false, List.of(
                    new SubLiteral("entities", PermissionLevel.OWNERS, true, false)
            ))
    );

    public static List<HardcodedCommand> hardcodedCommands() {
        return HARDCODED_COMMANDS;
    }

    private LegacyCommandPermissions() {}

    public static PermissionLevel requiredLevel(@Nullable String name, @Nullable ICommand command, boolean isEnumCommand) {
        if (isEnumCommand) {
            return PermissionLevel.ALL;
        }
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (LEGACY_EVERYONE.contains(lower)) {
            return PermissionLevel.ALL;
        }
        if (LEGACY_SERVER.contains(lower)) {
            return PermissionLevel.ADMINS;
        }
        if (LEGACY_DEV.contains(lower)) {
            return PermissionLevel.OWNERS;
        }
        if (command instanceof CommandXP) {
            return PermissionLevel.OWNERS;
        }
        if (command instanceof CommandBase base) {
            return PermissionLevel.byId(base.getRequiredPermissionLevel());
        }
        return PermissionLevel.ALL;
    }

    public static PermissionLevel requiredLevel(@Nullable String name, @Nullable ICommand command) {
        return requiredLevel(name, command, false);
    }

    private static boolean isKnownBuiltinName(@Nullable String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return LEGACY_EVERYONE.contains(lower)
                || LEGACY_SERVER.contains(lower)
                || LEGACY_DEV.contains(lower);
    }

    public static boolean canUse(ICommand command, PermissionSet permissions, BooleanSupplier fallbackCheck) {
        if (permissions.hasPermission(Permissions.COMMANDS_OWNER)) {
            return true;
        }
        String name = command != null ? command.getCommandName() : null;
        PermissionLevel required = requiredLevel(name, command);
        if (!permissions.hasPermission(Permissions.forLevel(required))) {
            return false;
        }
        if (command == null || command instanceof CommandBase || isKnownBuiltinName(name)) {
            return true;
        }
        return fallbackCheck.getAsBoolean();
    }

    public static boolean canUse(
            ICommand command,
            @Nullable ICommandSender sender,
            boolean permissionOverride,
            BooleanSupplier fallbackCheck
    ) {
        MinecraftServer server = null;
        try {
            server = MinecraftServer.getServer();
        } catch (Throwable ignored) {
        }
        return canUse(command, PermissionResolver.resolve(server, sender, permissionOverride), fallbackCheck);
    }
}
