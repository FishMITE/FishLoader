package net.minecraft.server.permissions;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandHandler;
import net.minecraft.Entity;
import net.minecraft.ICommand;
import net.minecraft.ICommandSender;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge;
import org.moddedmite.fishloader.builtin.highway.game.commands.LegacyCommandPermissions;

import static org.junit.jupiter.api.Assertions.*;

class MitePermissionsTest {
    private static final Permission CUSTOM_ATOM = Permission.Atom.create("test/custom_capability");

    private static CommandSourceStack source(PermissionSet permissions, List<String> messages) {
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(ChatMessageComponent message) { messages.add(message.toJson()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new CommandSourceStack(
                sink, null, Vec3.createVectorHelper(0, 64, 0), 0.0F, 0.0F, null,
                permissions, "Tester", null, null, false, false
        );
    }

    private static SuggestionContext suggestionContext(PermissionSet permissions) {
        return new SuggestionContext() {
            @Override public Collection<String> onlinePlayerNames() { return List.of("Alice"); }
            @Override @Nullable public MinecraftServer server() { return null; }
            @Override @Nullable public World level() { return null; }
            @Override @Nullable public Entity entity() { return null; }
            @Override public HolderLookup.Provider registries() { return HolderLookup.Provider.EMPTY; }
            @Override public PermissionSet permissions() { return permissions; }
        };
    }

    @Test
    void permissionLevelsOrderAndVanillaMappingWork() {
        assertTrue(PermissionLevel.ALL.isEqualOrHigherThan(PermissionLevel.ALL));
        for (var level : PermissionLevel.values()) {
            int id = level.ordinal();
            assertEquals(level, PermissionLevel.byId(id));
            assertEquals(level, PermissionLevel.INT_CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(id)).getOrThrow());
            assertEquals(level, PermissionLevel.CODEC.parse(JsonOps.INSTANCE,
                    new JsonPrimitive(level.name().toLowerCase(java.util.Locale.ROOT))).getOrThrow());
            for (var required : PermissionLevel.values()) {
                assertEquals(id >= required.ordinal(), level.isEqualOrHigherThan(required));
                assertEquals(id >= required.ordinal(), PermissionSet.of(level).hasPermission(Permissions.forLevel(required)));
            }
        }
        assertEquals(PermissionLevel.ALL, PermissionLevel.byId(-1));
        assertEquals(PermissionLevel.OWNERS, PermissionLevel.byId(5));
    }

    @Test
    void levelBasedPermissionsDoNotGrantArbitraryAtoms() {
        assertTrue(LevelBasedPermissionSet.ALL.hasPermission(Permissions.ALL));
        assertFalse(LevelBasedPermissionSet.ALL.hasPermission(Permissions.COMMANDS_ADMIN));
        assertFalse(LevelBasedPermissionSet.ALL.hasPermission(Permissions.COMMANDS_OWNER));
        assertFalse(LevelBasedPermissionSet.ALL.hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS));
        assertFalse(LevelBasedPermissionSet.ALL.hasPermission(CUSTOM_ATOM));

        assertTrue(LevelBasedPermissionSet.ADMIN.hasPermission(Permissions.ALL));
        assertTrue(LevelBasedPermissionSet.ADMIN.hasPermission(Permissions.COMMANDS_ADMIN));
        assertFalse(LevelBasedPermissionSet.ADMIN.hasPermission(Permissions.COMMANDS_OWNER));
        assertTrue(LevelBasedPermissionSet.ADMIN.hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS));
        assertFalse(LevelBasedPermissionSet.ADMIN.hasPermission(CUSTOM_ATOM));

        // Owner level grants selectors but custom atoms require an explicit grant
        assertTrue(LevelBasedPermissionSet.OWNER.hasPermission(Permissions.ALL));
        assertTrue(LevelBasedPermissionSet.OWNER.hasPermission(Permissions.COMMANDS_ADMIN));
        assertTrue(LevelBasedPermissionSet.OWNER.hasPermission(Permissions.COMMANDS_OWNER));
        assertTrue(LevelBasedPermissionSet.OWNER.hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS));
        assertFalse(LevelBasedPermissionSet.OWNER.hasPermission(CUSTOM_ATOM));

        // Union combines SERVER + custom atom without elevating to DEV
        PermissionSet combined = LevelBasedPermissionSet.ADMIN.union(p -> p.equals(CUSTOM_ATOM));
        assertTrue(combined.hasPermission(Permissions.COMMANDS_ADMIN));
        assertTrue(combined.hasPermission(CUSTOM_ATOM));
        assertFalse(combined.hasPermission(Permissions.COMMANDS_OWNER));
    }

    @Test
    void permissionRegistriesAndCodecsRoundTripHeadlessly() {
        assertEquals(Registries.PERMISSION_TYPE, PermissionTypes.REGISTRY.key());
        assertEquals(Registries.PERMISSION_CHECK_TYPE, PermissionCheckTypes.REGISTRY.key());
        assertNotNull(PermissionTypes.REGISTRY.getValue(Identifier.withDefaultNamespace("atom")));
        assertNotNull(PermissionTypes.REGISTRY.getValue(Identifier.withDefaultNamespace("command_level")));
        assertNotNull(PermissionCheckTypes.REGISTRY.getValue(Identifier.withDefaultNamespace("always_pass")));
        assertNotNull(PermissionCheckTypes.REGISTRY.getValue(Identifier.withDefaultNamespace("require")));

        // Atom shorthand string codec
        Permission atom = new Permission.Atom(Identifier.parse("minecraft:commands/entity_selectors"));
        JsonElement atomJson = Permission.CODEC.encodeStart(JsonOps.INSTANCE, atom).getOrThrow();
        assertTrue(atomJson.isJsonPrimitive());
        assertEquals(atom, Permission.CODEC.parse(JsonOps.INSTANCE, atomJson).getOrThrow());

        // HasCommandLevel codec
        Permission dev = Permissions.COMMANDS_OWNER;
        JsonElement devJson = Permission.CODEC.encodeStart(JsonOps.INSTANCE, dev).getOrThrow();
        assertEquals(dev, Permission.CODEC.parse(JsonOps.INSTANCE, devJson).getOrThrow());

        // PermissionCheck codec
        JsonElement alwaysJson = PermissionCheck.CODEC.encodeStart(JsonOps.INSTANCE, PermissionCheck.AlwaysPass.INSTANCE).getOrThrow();
        assertSame(PermissionCheck.AlwaysPass.INSTANCE, PermissionCheck.CODEC.parse(JsonOps.INSTANCE, alwaysJson).getOrThrow());

        PermissionCheck requireServer = new PermissionCheck.Require(Permissions.COMMANDS_ADMIN);
        JsonElement requireJson = PermissionCheck.CODEC.encodeStart(JsonOps.INSTANCE, requireServer).getOrThrow();
        assertEquals(requireServer, PermissionCheck.CODEC.parse(JsonOps.INSTANCE, requireJson).getOrThrow());
    }

    @Test
    void resolverEnforcesOption1BAndOption2Server() {
        // Non-dev mode
        assertEquals(PermissionLevel.ALL, PermissionResolver.resolveLevel(false, false, true, false, false, false, false, false));
        assertEquals(PermissionLevel.ADMINS, PermissionResolver.resolveLevel(false, false, true, true, false, false, false, false));
        assertEquals(PermissionLevel.ADMINS, PermissionResolver.resolveLevel(false, false, true, false, true, false, false, false));
        assertEquals(PermissionLevel.ADMINS, PermissionResolver.resolveLevel(true, true, false, false, false, false, false, false));
        assertEquals(PermissionLevel.ALL, PermissionResolver.resolveLevel(true, false, true, false, false, false, false, false));
        assertEquals(PermissionLevel.ADMINS, PermissionResolver.resolveLevel(true, false, true, true, false, false, false, false));
        assertEquals(PermissionLevel.ALL, PermissionResolver.resolveLevel(true, false, true, true, true, true, false, false));
        assertEquals(PermissionLevel.OWNERS, PermissionResolver.resolveLevel(true, false, true, false, false, false, true, false));

        // Dev mode on integrated server: all players + host + console get DEV
        assertEquals(PermissionLevel.OWNERS, PermissionResolver.resolveLevel(false, false, true, false, false, false, false, true));
        assertEquals(PermissionLevel.OWNERS, PermissionLevel.OWNERS.equals(
                PermissionResolver.resolveLevel(false, false, true, false, true, false, false, true))
                ? PermissionLevel.OWNERS : PermissionLevel.ALL);
        assertEquals(PermissionLevel.OWNERS, PermissionResolver.resolveLevel(false, true, false, false, false, false, false, true));

        // Dev mode on dedicated server (Option 1.B): only console + OP get DEV; regular player stays EVERYONE
        assertEquals(PermissionLevel.ALL, PermissionResolver.resolveLevel(true, false, true, false, false, false, false, true));
        assertEquals(PermissionLevel.OWNERS, PermissionResolver.resolveLevel(true, false, true, true, false, false, false, true));
        assertEquals(PermissionLevel.OWNERS, PermissionResolver.resolveLevel(true, true, false, false, false, false, false, true));
    }

    @Test
    void commandsRespectEveryoneServerAndDevTiersEndToEnd() {
        Commands commands = new Commands(CommandBuildContext.simple(HolderLookup.Provider.EMPTY), d -> {
            Commands.registerBuiltinCommands(d, Commands.CommandSelection.ALL, CommandBuildContext.simple(HolderLookup.Provider.EMPTY));
            d.register(Commands.literal("custom_atom_cmd")
                    .requires(Commands.hasPermission(new PermissionCheck.Require(CUSTOM_ATOM)))
                    .executes(ctx -> 99));
        });

        var everyoneRoot = commands.suggestionBox().filteredRoot(suggestionContext(LevelBasedPermissionSet.ALL));
        assertNotNull(everyoneRoot.getChild("help"));
        assertNull(everyoneRoot.getChild("reload"));
        assertNull(everyoneRoot.getChild("fish"));
        assertNull(everyoneRoot.getChild("give"));
        assertNull(everyoneRoot.getChild("tp"));
        assertNull(everyoneRoot.getChild("custom_atom_cmd"));

        var serverRoot = commands.suggestionBox().filteredRoot(suggestionContext(LevelBasedPermissionSet.ADMIN));
        assertNotNull(serverRoot.getChild("help"));
        assertNotNull(serverRoot.getChild("reload"));
        assertNotNull(serverRoot.getChild("fish"));
        assertNull(serverRoot.getChild("give"));
        assertNull(serverRoot.getChild("tp"));
        assertNull(serverRoot.getChild("gamemode"));
        assertNull(serverRoot.getChild("time"));
        assertNull(serverRoot.getChild("custom_atom_cmd"));

        var devRoot = commands.suggestionBox().filteredRoot(suggestionContext(LevelBasedPermissionSet.OWNER));
        assertNotNull(devRoot.getChild("help"));
        assertNotNull(devRoot.getChild("reload"));
        assertNotNull(devRoot.getChild("fish"));
        assertNotNull(devRoot.getChild("give"));
        assertNotNull(devRoot.getChild("tp"));
        assertNotNull(devRoot.getChild("gamemode"));
        assertNotNull(devRoot.getChild("time"));
        assertNull(devRoot.getChild("custom_atom_cmd"));

        // Selector permissions
        CommandSourceStack everyoneSrc = source(LevelBasedPermissionSet.ALL, new ArrayList<>());
        CommandSourceStack serverSrc = source(LevelBasedPermissionSet.ADMIN, new ArrayList<>());
        CommandSourceStack devSrc = source(LevelBasedPermissionSet.OWNER, new ArrayList<>());
        assertFalse(ParseContext.of(everyoneSrc, HolderLookup.Provider.EMPTY).allowsSelectors());
        assertTrue(ParseContext.of(serverSrc, HolderLookup.Provider.EMPTY).allowsSelectors());
        assertTrue(ParseContext.of(devSrc, HolderLookup.Provider.EMPTY).allowsSelectors());

        // Execution check: permission-denied registered commands MUST NOT fall through to legacy
        List<String> everyoneMessages = new ArrayList<>();
        List<String> serverMessages = new ArrayList<>();
        CommandSourceStack everyoneDenied = source(LevelBasedPermissionSet.ALL, everyoneMessages);
        CommandSourceStack serverDenied = source(LevelBasedPermissionSet.ADMIN, serverMessages);

        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(everyoneDenied, "/custom_atom_cmd", input -> {
            fail("Must not fall through to legacy");
            return OptionalInt.of(1);
        }));
        assertTrue(everyoneMessages.stream().anyMatch(m -> m.toLowerCase(Locale.ROOT).contains("permission")));

        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(serverDenied, "/custom_atom_cmd", input -> {
            fail("Must not fall through to legacy");
            return OptionalInt.of(1);
        }));
        assertEquals(OptionalInt.of(99), commands.tryPerformPrefixedCommand(
                source(LevelBasedPermissionSet.OWNER.union(CUSTOM_ATOM::equals), new ArrayList<>()), "/custom_atom_cmd"));

        // SERVER cannot execute /give and it must NOT fall through to legacy CommandGive
        serverMessages.clear();
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(serverDenied, "/give @p minecraft:stick", input -> {
            fail("Denied /give must not fall through to legacy");
            return OptionalInt.of(1);
        }));
        assertTrue(serverMessages.stream().anyMatch(m -> m.toLowerCase(Locale.ROOT).contains("permission")));

        // Truly unknown command still falls through to legacy handler
        AtomicBoolean legacyCalled = new AtomicBoolean(false);
        assertEquals(OptionalInt.of(7), commands.tryPerformPrefixedCommand(everyoneDenied, "/legacy_only", input -> {
            legacyCalled.set(true);
            return OptionalInt.of(7);
        }));
        assertTrue(legacyCalled.get());
    }

    private static ICommand stubLegacyCommand(String name, int requiredLevel) {
        return new CommandBase() {
            @Override public String getCommandName() { return name; }
            @Override public int getRequiredPermissionLevel() { return requiredLevel; }
            @Override public String getCommandUsage(ICommandSender sender) { return "/" + name; }
            @Override public void processCommand(ICommandSender sender, String[] args) {}
        };
    }

    private static ICommand stubRawICommand(String name) {
        return new ICommand() {
            @Override public String getCommandName() { return name; }
            @Override public String getCommandUsage(ICommandSender sender) { return "/" + name; }
            @Override public List<String> getCommandAliases() { return List.of(); }
            @Override public void processCommand(ICommandSender sender, String[] args) {}
            @Override public boolean canCommandSenderUseCommand(ICommandSender sender) { return false; }
            @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) { return List.of(); }
            @Override public boolean isUsernameIndex(String[] args, int index) { return false; }
            @Override public int compareTo(Object o) { return 0; }
        };
    }

    @Test
    void legacyCommandPermissionsUnifyClassificationAndEnforcement() {
        // Classification
        assertEquals(PermissionLevel.ALL, LegacyCommandPermissions.requiredLevel("day", null, true));
        assertEquals(PermissionLevel.ALL, LegacyCommandPermissions.requiredLevel("xp", null, true));
        assertEquals(PermissionLevel.ALL, LegacyCommandPermissions.requiredLevel("help", null));
        assertEquals(PermissionLevel.ALL, LegacyCommandPermissions.requiredLevel("tell", null));
        assertEquals(PermissionLevel.ALL, LegacyCommandPermissions.requiredLevel("list", null));

        assertEquals(PermissionLevel.ADMINS, LegacyCommandPermissions.requiredLevel("op", null));
        assertEquals(PermissionLevel.ADMINS, LegacyCommandPermissions.requiredLevel("kick", null));
        assertEquals(PermissionLevel.ADMINS, LegacyCommandPermissions.requiredLevel("ban", null));
        assertEquals(PermissionLevel.ADMINS, LegacyCommandPermissions.requiredLevel("stop", null));
        assertEquals(PermissionLevel.ADMINS, LegacyCommandPermissions.requiredLevel("whitelist", null));

        assertEquals(PermissionLevel.OWNERS, LegacyCommandPermissions.requiredLevel("weather", null));
        assertEquals(PermissionLevel.OWNERS, LegacyCommandPermissions.requiredLevel("gamerule", null));
        assertEquals(PermissionLevel.OWNERS, LegacyCommandPermissions.requiredLevel("clear", null));
        assertEquals(PermissionLevel.OWNERS, LegacyCommandPermissions.requiredLevel("difficulty", null));
        assertEquals(PermissionLevel.OWNERS, LegacyCommandPermissions.requiredLevel("playsound", null));

        // Custom CommandBase follows vanilla 5-tier -> MITE 3-tier mapping
        assertEquals(PermissionLevel.ALL, LegacyCommandPermissions.requiredLevel("mycmd0", stubLegacyCommand("mycmd0", 0)));
        assertEquals(PermissionLevel.MODERATORS, LegacyCommandPermissions.requiredLevel("mycmd1", stubLegacyCommand("mycmd1", 1)));
        assertEquals(PermissionLevel.GAMEMASTERS, LegacyCommandPermissions.requiredLevel("mycmd2", stubLegacyCommand("mycmd2", 2)));
        assertEquals(PermissionLevel.ADMINS, LegacyCommandPermissions.requiredLevel("mycmd3", stubLegacyCommand("mycmd3", 3)));
        assertEquals(PermissionLevel.OWNERS, LegacyCommandPermissions.requiredLevel("mycmd4", stubLegacyCommand("mycmd4", 4)));

        ICommand kick = stubLegacyCommand("kick", 3);
        ICommand weather = stubLegacyCommand("weather", 2);
        ICommand raw = stubRawICommand("custom_raw");

        // SERVER can run /kick even when R196 fallback returns false (DedicatedServer.func_110455_j() == 0)
        assertTrue(LegacyCommandPermissions.canUse(kick, LevelBasedPermissionSet.ADMIN, () -> false));
        // SERVER cannot run /weather even when R196 fallback returns true
        assertFalse(LegacyCommandPermissions.canUse(weather, LevelBasedPermissionSet.ADMIN, () -> true));
        // EVERYONE cannot run /kick or /weather even when R196 fallback returns true (Option 1.B)
        assertFalse(LegacyCommandPermissions.canUse(kick, LevelBasedPermissionSet.ALL, () -> true));
        assertFalse(LegacyCommandPermissions.canUse(weather, LevelBasedPermissionSet.ALL, () -> true));
        // DEV can run everything even when fallback returns false
        assertTrue(LegacyCommandPermissions.canUse(kick, LevelBasedPermissionSet.OWNER, () -> false));
        assertTrue(LegacyCommandPermissions.canUse(weather, LevelBasedPermissionSet.OWNER, () -> false));
        assertTrue(LegacyCommandPermissions.canUse(raw, LevelBasedPermissionSet.OWNER, () -> false));
        // Custom non-CommandBase ICommand respects fallback for non-DEV
        assertFalse(LegacyCommandPermissions.canUse(raw, LevelBasedPermissionSet.ALL, () -> false));
        assertTrue(LegacyCommandPermissions.canUse(raw, LevelBasedPermissionSet.ALL, () -> true));
        assertFalse(LegacyCommandPermissions.canUse(raw, LevelBasedPermissionSet.ADMIN, () -> false));
        assertTrue(LegacyCommandPermissions.canUse(raw, LevelBasedPermissionSet.ADMIN, () -> true));
    }

    @Test
    void combinedSuggestionBoxIncludesHardcodedCommandsWithPermissionsAndSerializes() throws IOException {
        CommandBuildContext buildContext = CommandBuildContext.simple(HolderLookup.Provider.EMPTY);
        Commands commands = new Commands(buildContext, d ->
                Commands.registerBuiltinCommands(d, Commands.CommandSelection.ALL, buildContext));
        CommandHandler handler = new CommandHandler();
        handler.registerCommand(stubLegacyCommand("op", 3));
        handler.registerCommand(stubLegacyCommand("clear", 2));
        handler.registerCommand(stubLegacyCommand("weather", 2));

        SuggestionBox combined = CommandBridge.buildCombinedSuggestionBox(commands, handler);

        var everyoneRoot = combined.filteredRoot(suggestionContext(LevelBasedPermissionSet.ALL));
        for (String name : List.of("day", "skills", "version", "mute", "skill", "learn", "abandon", "hunger", "pushout")) {
            assertNotNull(everyoneRoot.getChild(name), "EVERYONE should see " + name);
        }
        assertNull(everyoneRoot.getChild("skills").getChild("on"));
        assertNull(everyoneRoot.getChild("skills").getChild("off"));
        for (String name : List.of("heal", "level", "killmobs", "cavern", "spawn", "night", "damage", "repair", "essential", "tile")) {
            assertNull(everyoneRoot.getChild(name), "EVERYONE must not see " + name);
        }

        var serverRoot = combined.filteredRoot(suggestionContext(LevelBasedPermissionSet.ADMIN));
        assertNotNull(serverRoot.getChild("reload"));
        assertNotNull(serverRoot.getChild("fish"));
        assertNotNull(serverRoot.getChild("op"));
        for (String name : List.of("heal", "killmobs", "spawn", "night", "damage", "repair", "essential", "tile")) {
            assertNull(serverRoot.getChild(name), "SERVER must not see " + name);
        }

        SuggestionContext devCtx = suggestionContext(LevelBasedPermissionSet.OWNER);
        var devRoot = combined.filteredRoot(devCtx);
        assertNotNull(devRoot.getChild("night").getChild("vision"));
        assertNotNull(devRoot.getChild("spawn").getChild("mobs"));
        assertNotNull(devRoot.getChild("spawn").getChild("animals"));
        assertNotNull(devRoot.getChild("spawn").getChild("squids"));
        assertNotNull(devRoot.getChild("spawn").getChild("bats"));
        assertNotNull(devRoot.getChild("damage").getChild("armor"));
        assertNotNull(devRoot.getChild("damage").getChild("item"));
        assertNotNull(devRoot.getChild("repair").getChild("item"));
        assertNotNull(devRoot.getChild("essential").getChild("fats"));
        assertNotNull(devRoot.getChild("tile").getChild("entities"));
        assertNotNull(devRoot.getChild("layer").getChild("air"));
        assertNotNull(devRoot.getChild("skills").getChild("on"));
        assertNotNull(devRoot.getChild("skills").getChild("off"));
        assertNotNull(devRoot.getChild("clear").getChild("books"));

        ClientboundCommandsPacket encoded = combined.toPacket(devCtx);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ClientboundCommandsPacket.STREAM_CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)), encoded);
        ClientboundCommandsPacket decoded = ClientboundCommandsPacket.STREAM_CODEC.decode(
                StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
        SuggestionBox roundTripped = SuggestionBox.fromPacket(decoded);
        assertNotNull(roundTripped.dispatcher().getRoot().getChild("night").getChild("vision"));
        assertNotNull(roundTripped.dispatcher().getRoot().getChild("spawn").getChild("mobs"));
        assertNotNull(roundTripped.dispatcher().getRoot().getChild("skills").getChild("on"));
    }

    @Test
    void bridgeFiltersBrigadierRootsAndCompletesHardcodedRootsByPermission() {
        CommandBuildContext buildContext = CommandBuildContext.simple(HolderLookup.Provider.EMPTY);
        Commands commands = new Commands(buildContext, d ->
                Commands.registerBuiltinCommands(d, Commands.CommandSelection.ALL, buildContext));

        assertTrue(CommandBridge.isBrigadierRoot(commands, "give"));
        assertTrue(CommandBridge.isBrigadierRoot(commands, "time"));
        assertTrue(CommandBridge.isBrigadierRoot(commands, "help"));
        assertTrue(CommandBridge.isBrigadierRoot(commands, "?"));
        assertFalse(CommandBridge.isBrigadierRoot(commands, "op"));
        assertFalse(CommandBridge.isBrigadierRoot(commands, "weather"));
        assertFalse(CommandBridge.isBrigadierRoot(commands, ""));
        assertFalse(CommandBridge.isBrigadierRoot(commands, null));

        assertNull(CommandBridge.filterNonBrigadierCompletions(commands, null));
        assertEquals(
                List.of("kick", "op", "weather"),
                CommandBridge.filterNonBrigadierCompletions(commands, List.of("give", "?", "kick", "time", "op", "help", "weather"))
        );

        List<String> everyoneH = CommandBridge.collectHardcodedRootCompletions(commands, LevelBasedPermissionSet.ALL, "h");
        assertTrue(everyoneH.contains("hunger"));
        assertFalse(everyoneH.contains("heal"));
        assertFalse(everyoneH.contains("help"));

        List<String> devH = CommandBridge.collectHardcodedRootCompletions(commands, LevelBasedPermissionSet.OWNER, "h");
        assertTrue(devH.contains("hunger"));
        assertTrue(devH.contains("heal"));
        assertTrue(devH.contains("health"));
        assertTrue(devH.contains("hour"));
        assertTrue(devH.contains("hostile"));
        assertFalse(devH.contains("help"));

        List<String> devT = CommandBridge.collectHardcodedRootCompletions(commands, LevelBasedPermissionSet.OWNER, "t");
        assertTrue(devT.contains("tile"));
        assertTrue(devT.contains("timber"));
        assertFalse(devT.contains("time"));
        assertFalse(devT.contains("teleport"));
    }
}
