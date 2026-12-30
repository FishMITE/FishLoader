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
 * ({@link PermissionLevel#EVERYONE}, {@link PermissionLevel#SERVER}, {@link PermissionLevel#DEV})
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
            new HardcodedCommand("skill", PermissionLevel.EVERYONE, false, true, List.of()),
            new HardcodedCommand("mute", PermissionLevel.EVERYONE, true, false, List.of()),
            new HardcodedCommand("pushout", PermissionLevel.EVERYONE, true, false, List.of()),
            new HardcodedCommand("learn", PermissionLevel.EVERYONE, false, true, List.of()),
            new HardcodedCommand("abandon", PermissionLevel.EVERYONE, false, true, List.of()),
            new HardcodedCommand("hunger", PermissionLevel.EVERYONE, true, false, List.of()),

            // DEV single-word no-arg (31)
            new HardcodedCommand("village", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("hour", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("grace", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("heal", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("nourish", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("starve", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("test", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("bolt", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("end", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("thirst", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("grow", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("tame", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("mobs", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("peaceful", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("hostile", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("malnourish", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("slaughter", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("spawning", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("killall", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("killmobs", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("nomobs", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("recall", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("corrupt", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("crash", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("books", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("noliquid", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("bb", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("cavern", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("cavern+", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("cavern!", PermissionLevel.DEV, true, false, List.of()),
            new HardcodedCommand("drill", PermissionLevel.DEV, true, false, List.of()),

            // DEV single-word executable with optional args (2)
            new HardcodedCommand("decoy", PermissionLevel.DEV, true, true, List.of()),
            new HardcodedCommand("fill", PermissionLevel.DEV, true, true, List.of()),

            // DEV single-word prefix-arg (11)
            new HardcodedCommand("level", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("health", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("satiation", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("nutrition", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("metadata", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("timber", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("protein", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("phytonutrients", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("insulin", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("achievement", PermissionLevel.DEV, false, true, List.of()),
            new HardcodedCommand("layermd", PermissionLevel.DEV, false, true, List.of()),

            // DEV single-word prefix-arg + literal subcommand (1)
            new HardcodedCommand("layer", PermissionLevel.DEV, false, true, List.of(
                    new SubLiteral("air", PermissionLevel.DEV, true, false)
            )),

            // DEV multi-word (6)
            new HardcodedCommand("night", PermissionLevel.DEV, false, false, List.of(
                    new SubLiteral("vision", PermissionLevel.DEV, true, false)
            )),
            new HardcodedCommand("damage", PermissionLevel.DEV, false, false, List.of(
                    new SubLiteral("armor", PermissionLevel.DEV, true, false),
                    new SubLiteral("item", PermissionLevel.DEV, true, true)
            )),
            new HardcodedCommand("repair", PermissionLevel.DEV, false, false, List.of(
                    new SubLiteral("item", PermissionLevel.DEV, true, false)
            )),
            new HardcodedCommand("essential", PermissionLevel.DEV, false, false, List.of(
                    new SubLiteral("fats", PermissionLevel.DEV, false, true)
            )),
            new HardcodedCommand("spawn", PermissionLevel.DEV, false, false, List.of(
                    new SubLiteral("animals", PermissionLevel.DEV, true, false),
                    new SubLiteral("squids", PermissionLevel.DEV, true, false),
                    new SubLiteral("bats", PermissionLevel.DEV, true, false),
                    new SubLiteral("mobs", PermissionLevel.DEV, true, false)
            )),
            new HardcodedCommand("tile", PermissionLevel.DEV, false, false, List.of(
                    new SubLiteral("entities", PermissionLevel.DEV, true, false)
            ))
    );

    public static List<HardcodedCommand> hardcodedCommands() {
        return HARDCODED_COMMANDS;
    }

    private LegacyCommandPermissions() {}

    public static PermissionLevel requiredLevel(@Nullable String name, @Nullable ICommand command, boolean isEnumCommand) {
        if (isEnumCommand) {
            return PermissionLevel.EVERYONE;
        }
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (LEGACY_EVERYONE.contains(lower)) {
            return PermissionLevel.EVERYONE;
        }
        if (LEGACY_SERVER.contains(lower)) {
            return PermissionLevel.SERVER;
        }
        if (LEGACY_DEV.contains(lower)) {
            return PermissionLevel.DEV;
        }
        if (command instanceof CommandXP) {
            return PermissionLevel.DEV;
        }
        if (command instanceof CommandBase base) {
            return PermissionLevel.fromVanillaLevel(base.getRequiredPermissionLevel());
        }
        return PermissionLevel.EVERYONE;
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
        if (permissions.hasPermission(Permissions.DEV)) {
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
