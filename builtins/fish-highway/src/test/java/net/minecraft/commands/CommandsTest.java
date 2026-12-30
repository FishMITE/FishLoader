package net.minecraft.commands;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.RootCommandNode;
import com.mojang.serialization.MapCodec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.SerializableArgumentTypes;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.AvailableSounds;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.PostEffects;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SerializableSuggestionTypes;
import net.minecraft.commands.suggestions.SuggestLiteralString;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.suggestions.SummonableEntities;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CommandsTest {
    private static final ResourceKey<Registry<String>> TEST_REGISTRY_KEY =
            ResourceKey.createRegistryKey(Identifier.parse("test:items"));

    private static HolderLookup.Provider testRegistries() {
        MappedRegistry<String> items = new MappedRegistry<>(TEST_REGISTRY_KEY);
        Registry.register(items, "minecraft:iron_ingot", "iron");
        Registry.register(items, "minecraft:copper_ingot", "copper");
        Registry.register(items, "mite:mithril_ingot", "mithril");
        items.freeze();
        return HolderLookup.Provider.create(items);
    }

    private static CommandSourceStack testSource(PermissionLevel level, List<String> messages) {
        CommandSource sink = new CommandSource() {
            @Override
            public void sendSystemMessage(ChatMessageComponent message) {
                messages.add(message.toJson());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        return new CommandSourceStack(
                sink,
                null,
                Vec3.createVectorHelper(1.0D, 64.0D, -2.0D),
                0.0F,
                0.0F,
                null,
                PermissionSet.of(level),
                "Tester",
                null,
                null,
                false,
                false
        );
    }

    private static SuggestionContext testSuggestionContext(PermissionLevel level, HolderLookup.Provider registries) {
        return new SuggestionContext() {
            @Override
            public Collection<String> onlinePlayerNames() {
                return List.of("Alice", "Bob");
            }

            @Override
            @Nullable
            public MinecraftServer server() {
                return null;
            }

            @Override
            @Nullable
            public World level() {
                return null;
            }

            @Override
            @Nullable
            public Entity entity() {
                return null;
            }

            @Override
            public HolderLookup.Provider registries() {
                return registries;
            }

            @Override
            public PermissionSet permissions() {
                return PermissionSet.of(level);
            }
        };
    }

    @Test
    void executesCommandsWithArgumentsPermissionsAndRedirects() {
        HolderLookup.Provider registries = testRegistries();
        AtomicReference<String> captured = new AtomicReference<>();

        Commands commands = new Commands(CommandBuildContext.simple(registries), dispatcher -> {
            var greet = dispatcher.register(Commands.literal("greet")
                    .then(Commands.argument("target", StringArgument.word())
                            .then(Commands.argument("count", IntegerArgument.integer(1, 10))
                                    .then(Commands.argument("loud", BooleanArgument.bool())
                                            .executes(ctx -> {
                                                String target = StringArgument.getString(ctx, "target");
                                                int count = IntegerArgument.getInteger(ctx, "count");
                                                boolean loud = BooleanArgument.getBool(ctx, "loud");
                                                captured.set(target + ":" + count + ":" + loud);
                                                return count;
                                            })))));
            dispatcher.register(Commands.literal("hi").redirect(greet));
            dispatcher.register(Commands.literal("secret")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.argument("id", IdentifierArgument.id())
                            .executes(ctx -> {
                                Identifier id = IdentifierArgument.getId(ctx, "id");
                                captured.set(id.toString());
                                return 42;
                            })));
        });

        List<String> messages = new ArrayList<>();
        CommandSourceStack player = testSource(PermissionLevel.EVERYONE, messages);
        CommandSourceStack op = testSource(PermissionLevel.DEV, messages);

        // Execute direct command with leading slash
        assertEquals(OptionalInt.of(3), commands.tryPerformPrefixedCommand(player, "/greet Steve 3 true"));
        assertEquals("Steve:3:true", captured.get());

        // Execute redirected alias
        assertEquals(OptionalInt.of(5), commands.tryPerformPrefixedCommand(player, "hi Alex 5 false"));
        assertEquals("Alex:5:false", captured.get());

        // Permission check blocks non-op directly (never falls through to legacy)
        messages.clear();
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(
                player,
                "/secret mite:mithril_ingot",
                input -> {
                    fail("Permission-denied Brigadier command must not fall through to legacy: " + input);
                    return OptionalInt.of(99);
                }
        ));
        assertTrue(messages.stream().anyMatch(m -> m.toLowerCase(java.util.Locale.ROOT).contains("permission")));
        // Op succeeds
        assertEquals(OptionalInt.of(42), commands.tryPerformPrefixedCommand(op, "/secret mite:mithril_ingot"));
        assertEquals("mite:mithril_ingot", captured.get());

        // Unknown command returns OptionalInt.empty() for legacy MITE fallback
        assertEquals(OptionalInt.empty(), commands.tryPerformPrefixedCommand(op, "/unknown_mite_cmd foo bar"));

        // Out-of-range integer reports failure and returns 0
        messages.clear();
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(player, "/greet Steve 99 true"));
        assertFalse(messages.isEmpty());
    }

    @Test
    void scopedParseContextIsAvailableInsideContextfulArguments() {
        HolderLookup.Provider registries = testRegistries();

        final class RegistryEntryArg implements SerializableArgument<String> {
            @Override
            public String parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
                assertSame(context, CommandBox.grabParseContext());
                Identifier id = IdentifierArgument.INSTANCE.parse(reader);
                String resolved = context.registries().registryOrThrow(TEST_REGISTRY_KEY).getValue(id);
                if (resolved == null) {
                    throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(reader);
                }
                return resolved;
            }

            @Override
            public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
                return context.getSource().suggestRegistryElements(context, TEST_REGISTRY_KEY, builder, v -> true);
            }

            @Override
            public Type<? extends SerializableArgument<String>> type() {
                return new Type<>(MapCodec.unit(this), StreamCodec.ofIO((o, v) -> {}, i -> this));
            }
        }

        AtomicReference<String> resolved = new AtomicReference<>();
        Commands commands = new Commands(CommandBuildContext.simple(registries), dispatcher ->
                dispatcher.register(Commands.literal("lookup")
                        .then(Commands.argument("item", new RegistryEntryArg().toBrigadier())
                                .executes(ctx -> {
                                    resolved.set(ctx.getArgument("item", String.class));
                                    return 1;
                                }))));

        CommandSourceStack source = testSource(PermissionLevel.EVERYONE, new ArrayList<>());
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(source, "/lookup mite:mithril_ingot"));
        assertEquals("mithril", resolved.get());

        // Suggestions work via SuggestionBox with namespace-aware matching
        SuggestionContext sugCtx = testSuggestionContext(PermissionLevel.EVERYONE, registries);
        Suggestions suggestions = commands.suggestionBox().parse("lookup iron", sugCtx).computeSuggestions().join();
        assertEquals(List.of("minecraft:iron_ingot"),
                suggestions.getList().stream().map(Suggestion::getText).toList());
    }

    @Test
    void suggestionBoxFiltersByPermissionAndSupportsCustomSuggestions() {
        HolderLookup.Provider registries = testRegistries();
        Commands commands = new Commands(CommandBuildContext.simple(registries), dispatcher -> {
            dispatcher.register(Commands.literal("public_cmd")
                    .then(Commands.argument("flag", BooleanArgument.bool())
                            .executes(ctx -> 1)));
            dispatcher.register(Commands.literal("admin_cmd")
                    .requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
                    .then(Commands.argument("who", StringArgument.word())
                            .suggests(SuggestionProviders.serverOnly((server, ctx, builder) ->
                                    SuggestionContext.suggest(List.of("Alpha", "Beta"), builder)))
                            .executes(ctx -> 1)));
        });

        RootCommandNode<SuggestionContext> playerTree = commands.suggestionBox().filteredRoot(testSuggestionContext(PermissionLevel.EVERYONE, registries));
        assertNotNull(playerTree.getChild("public_cmd"));
        assertNull(playerTree.getChild("admin_cmd"));

        RootCommandNode<SuggestionContext> adminTree = commands.suggestionBox().filteredRoot(testSuggestionContext(PermissionLevel.SERVER, registries));
        assertNotNull(adminTree.getChild("public_cmd"));
        assertNotNull(adminTree.getChild("admin_cmd"));

        // Boolean suggestions
        Suggestions boolSuggestions = commands.suggestionBox()
                .parse("public_cmd ", testSuggestionContext(PermissionLevel.EVERYONE, registries))
                .computeSuggestions().join();
        assertEquals(List.of("false", "true"),
                boolSuggestions.getList().stream().map(Suggestion::getText).toList());

        // Custom suggestion provider wrapped explicitly via SuggestionProviders.serverOnly
        Suggestions customSuggestions = commands.suggestionBox()
                .parse("admin_cmd ", testSuggestionContext(PermissionLevel.SERVER, registries))
                .computeSuggestions().join();
        assertEquals(List.of("Alpha", "Beta"),
                customSuggestions.getList().stream().map(Suggestion::getText).toList());
    }

    @Test
    @SuppressWarnings("deprecation")
    void serializableArgumentAndSuggestionStreamCodecsRoundTrip() throws IOException {
        List<SerializableArgument<?>> args = List.of(
                BooleanArgument.INSTANCE,
                new IntegerArgument(-5, 100),
                new LongArgument(0L, Long.MAX_VALUE),
                new FloatArgument(-1.5F, 2.5F),
                new DoubleArgument(-Double.MAX_VALUE, 42.25D),
                StringArgument.WORD,
                StringArgument.QUOTABLE_PHRASE,
                StringArgument.GREEDY_PHRASE,
                IdentifierArgument.INSTANCE
        );

        for (SerializableArgument<?> arg : args) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            SerializableArgumentTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)), arg);
            SerializableArgument<?> decoded = SerializableArgumentTypes.STREAM_CODEC.decode(
                    StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
            assertEquals(arg, decoded);
        }

        List<SerializableCustomSuggestion> suggestions = List.of(
                AskServer.INSTANCE,
                AvailableSounds.INSTANCE,
                SummonableEntities.INSTANCE,
                PostEffects.INSTANCE,
                new SuggestLiteralString(List.of("alpha", "beta"))
        );
        for (SerializableCustomSuggestion sug : suggestions) {
            ByteArrayOutputStream sugBytes = new ByteArrayOutputStream();
            SerializableSuggestionTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(sugBytes)), sug);
            SerializableCustomSuggestion decodedSug = SerializableSuggestionTypes.STREAM_CODEC.decode(
                    StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(sugBytes.toByteArray()))));
            assertEquals(sug, decodedSug);
        }

        CustomSuggestion wrapped = CustomSuggestion.unwrapOrThrow(
                SuggestionProviders.serverOnly((server, ctx, builder) -> Suggestions.empty()));
        assertSame(AskServer.INSTANCE, wrapped.serializable());

        // Strict 26.4 cast checks reject raw Brigadier types/lambdas everywhere
        assertThrows(UnsupportedOperationException.class, () -> SerializableArgument.castOrThrow(StringArgumentType.word()));
        assertThrows(UnsupportedOperationException.class, () -> SerializableArgument.unwrapOrThrow(StringArgumentType.word()));
        assertThrows(UnsupportedOperationException.class, () -> CustomSuggestion.castOrThrow((ctx, builder) -> Suggestions.empty()));
        assertThrows(UnsupportedOperationException.class, () -> CustomSuggestion.unwrapOrThrow((ctx, builder) -> Suggestions.empty()));
        assertThrows(UnsupportedOperationException.class, () ->
                new Commands(CommandBuildContext.simple(testRegistries()), d ->
                        d.register(Commands.literal("raw_arg").then(Commands.argument("x", StringArgumentType.word())))));
        assertThrows(UnsupportedOperationException.class, () ->
                new Commands(CommandBuildContext.simple(testRegistries()), d ->
                        d.register(Commands.literal("raw_sug").then(Commands.argument("x", StringArgument.word())
                                .suggests((ctx, builder) -> Suggestions.empty())))));
        assertNotNull(SerializableArgument.castOrThrow(StringArgument.word()));
        assertNotNull(CustomSuggestion.castOrThrow(SuggestionProviders.serverOnly((server, ctx, builder) -> Suggestions.empty())));

        // Commands.LEVEL_* 26.4 aliases map cleanly onto MITE 3-tier checks
        assertSame(Commands.LEVEL_EVERYONE, Commands.LEVEL_ALL);
        assertSame(Commands.LEVEL_SERVER, Commands.LEVEL_MODERATORS);
        assertSame(Commands.LEVEL_DEV, Commands.LEVEL_GAMEMASTERS);
        assertSame(Commands.LEVEL_SERVER, Commands.LEVEL_ADMINS);
        assertSame(Commands.LEVEL_SERVER, Commands.LEVEL_OWNERS);
    }

    @Test
    void commandEventSelectsParsedOrLegacyExecutionExactlyOnce() {
        var registries = testRegistries();
        var messages = new ArrayList<String>();
        var source = testSource(PermissionLevel.DEV, messages);
        var commands = new Commands(CommandBuildContext.simple(registries), dispatcher -> {
            dispatcher.register(Commands.literal("go").executes(ctx -> 42));
            dispatcher.register(Commands.literal("old").executes(ctx -> fail("Ignored replacement")));
        });
        var seen = new ArrayList<String>();
        Consumer<CommandEvent> listener = event -> {
            assertSame(source, event.getExecutionContext());
            String text = event.getParseResults().commandString();
            seen.add(text);
            if (text.equals("deny")) {
                event.setException(new IllegalArgumentException("command denied"));
                event.setCanceled(true);
            } else if (!text.equals("pass")) {
                event.setParseResults(commands.parseBox().parse(text.equals("old") ? "legacy" : "go",
                        ParseContext.of(source, registries)));
            }
        };
        NeoForge.EVENT_BUS.addListener(listener);
        try {
            assertEquals(42, commands.performPrefixedCommand(source, "alias"));
            assertEquals(OptionalInt.of(42), commands.tryPerformPrefixedCommand(source, "/alias"));
            assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(source, "deny"));
            assertTrue(messages.stream().anyMatch(s -> s.contains("command denied")));
            var legacy = new ArrayList<String>();
            for (String input : List.of("old", "/pass")) {
                assertEquals(OptionalInt.of(7), commands.tryPerformPrefixedCommand(source, input, text -> {
                    legacy.add(text);
                    return OptionalInt.of(7);
                }));
            }
            assertEquals(List.of("legacy", "/pass"), legacy);
            assertEquals(List.of("alias", "alias", "deny", "old", "pass"), seen);
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void registerCommandsEventFiresOnNeoForgeEventBus() {
        HolderLookup.Provider registries = testRegistries();
        AtomicReference<Commands.CommandSelection> seenSelection = new AtomicReference<>();
        Consumer<RegisterCommandsEvent> listener = event -> {
            seenSelection.set(event.getCommandSelection());
            event.getDispatcher().register(Commands.literal("event_ping").executes(ctx -> 7));
        };
        NeoForge.EVENT_BUS.addListener(listener);
        try {
            Commands commands = new Commands(Commands.CommandSelection.INTEGRATED, CommandBuildContext.simple(registries));
            assertEquals(Commands.CommandSelection.INTEGRATED, seenSelection.get());
            assertEquals(OptionalInt.of(7), commands.tryPerformPrefixedCommand(testSource(PermissionLevel.EVERYONE, new ArrayList<>()), "/event_ping"));
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }
}
