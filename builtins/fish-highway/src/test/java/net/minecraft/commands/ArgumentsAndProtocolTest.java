package net.minecraft.commands;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ChunkCoordinates;
import net.minecraft.Entity;
import net.minecraft.EnumGameType;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameModeArgument;
import net.minecraft.commands.arguments.RangeArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.SerializableArgumentTypes;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.RotationArgument;
import net.minecraft.commands.arguments.coordinates.Vec2Argument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.suggestions.SuggestLiteralString;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ClientCommandState;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.CommandPayloadCodec;

import static org.junit.jupiter.api.Assertions.*;

class ArgumentsAndProtocolTest {
    private static final ResourceKey<Registry<String>> ORES_KEY =
            ResourceKey.createRegistryKey(Identifier.parse("test:ores"));
    private static final TagKey<String> TAG_METALS =
            TagKey.create(ORES_KEY, Identifier.parse("mite:metals"));

    private static HolderLookup.Provider testRegistries() {
        var ores = new MappedRegistry<String>(ORES_KEY);
        Registry.register(ores, "minecraft:iron_ore", "iron_ore");
        Registry.register(ores, "mite:copper_ore", "copper_ore");
        Registry.register(ores, "mite:mithril_ore", "mithril_ore");
        ores.bindTags(Map.of(TAG_METALS, java.util.List.of(
                ores.get(Identifier.parse("minecraft:iron_ore")).orElseThrow(),
                ores.get(Identifier.parse("mite:copper_ore")).orElseThrow()
        )));
        ores.freeze();
        return HolderLookup.Provider.create(ores);
    }

    private static CommandSourceStack source(int opLevel, double x, double y, double z, float yaw, float pitch) {
        return new CommandSourceStack(
                CommandSource.NULL,
                null,
                Vec3.createVectorHelper(x, y, z),
                yaw,
                pitch,
                null,
                PermissionSet.of(PermissionLevel.fromVanillaLevel(opLevel)),
                "Tester",
                null,
                null,
                false,
                false
        );
    }

    private static SuggestionContext suggestionContext(
            PermissionSet permissions,
            HolderLookup.Provider registries,
            @Nullable List<String> serverRequestedInputs
    ) {
        return new SuggestionContext() {
            @Override
            public Collection<String> onlinePlayerNames() {
                return List.of("Steve", "Alex");
            }

            @Override
            public CompletableFuture<Suggestions> customSuggestion(com.mojang.brigadier.context.CommandContext<?> context) {
                if (serverRequestedInputs != null) {
                    serverRequestedInputs.add(context.getInput());
                }
                return Suggestions.empty();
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
                return permissions;
            }
        };
    }

    @Test
    void coordinateRangeGameModeAndDimensionArgumentsWork() throws Exception {
        HolderLookup.Provider registries = testRegistries();
        AtomicReference<ChunkCoordinates> capturedPos = new AtomicReference<>();
        AtomicReference<Vec3> capturedVec = new AtomicReference<>();
        AtomicReference<double[]> capturedVec2 = new AtomicReference<>();
        AtomicReference<float[]> capturedRot = new AtomicReference<>();
        AtomicReference<EnumGameType> capturedMode = new AtomicReference<>();
        AtomicReference<Identifier> capturedDim = new AtomicReference<>();
        AtomicReference<RangeArgument.IntRange> capturedRange = new AtomicReference<>();

        Commands commands = new Commands(CommandBuildContext.simple(registries), d -> {
            d.register(Commands.literal("pos")
                    .then(Commands.argument("p", BlockPosArgument.blockPos())
                            .executes(ctx -> {
                                capturedPos.set(BlockPosArgument.getBlockPos(ctx, "p"));
                                return 1;
                            })));
            d.register(Commands.literal("vec")
                    .then(Commands.argument("v", Vec3Argument.vec3(true))
                            .executes(ctx -> {
                                capturedVec.set(Vec3Argument.getVec3(ctx, "v"));
                                return 1;
                            })));
            d.register(Commands.literal("v2")
                    .then(Commands.argument("v", Vec2Argument.vec2(false))
                            .executes(ctx -> {
                                capturedVec2.set(Vec2Argument.getVec2(ctx, "v"));
                                return 1;
                            })));
            d.register(Commands.literal("rot")
                    .then(Commands.argument("r", RotationArgument.rotation())
                            .executes(ctx -> {
                                capturedRot.set(RotationArgument.getRotation(ctx, "r").getRotation(ctx.getSource()));
                                return 1;
                            })));
            d.register(Commands.literal("gm")
                    .then(Commands.argument("mode", GameModeArgument.gameMode())
                            .executes(ctx -> {
                                capturedMode.set(GameModeArgument.getGameMode(ctx, "mode"));
                                return 1;
                            })));
            d.register(Commands.literal("dim")
                    .then(Commands.argument("d", DimensionArgument.dimension())
                            .executes(ctx -> {
                                capturedDim.set(DimensionArgument.getDimensionId(ctx, "d"));
                                return 1;
                            })));
            d.register(Commands.literal("rng")
                    .then(Commands.argument("r", RangeArgument.intRange())
                            .executes(ctx -> {
                                capturedRange.set(RangeArgument.getIntRange(ctx, "r"));
                                return 1;
                            })));
        });

        CommandSourceStack src = source(2, 10.0, 64.0, -20.0, 90.0F, 0.0F);

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/pos ~2 ~-4 ~5"));
        assertEquals(12, capturedPos.get().posX);
        assertEquals(60, capturedPos.get().posY);
        assertEquals(-15, capturedPos.get().posZ);

        // Local coordinates ^0 ^0 ^5 facing yaw=90 (negative X in Minecraft)
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/vec ^0 ^1 ^5"));
        assertEquals(5.0, capturedVec.get().xCoord, 1e-5);
        assertEquals(65.0, capturedVec.get().yCoord, 1e-5);
        assertEquals(-20.0, capturedVec.get().zCoord, 1e-5);

        // Centered integer coordinate in Vec3Argument(true)
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/vec 1 2 3"));
        assertEquals(1.5, capturedVec.get().xCoord, 1e-5);
        assertEquals(2.0, capturedVec.get().yCoord, 1e-5);
        assertEquals(3.5, capturedVec.get().zCoord, 1e-5);

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/v2 ~3 10"));
        assertArrayEquals(new double[]{13.0, 10.0}, capturedVec2.get(), 1e-5);

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/rot ~15 45"));
        assertArrayEquals(new float[]{105.0F, 45.0F}, capturedRot.get(), 1e-5F);

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/gm creative"));
        assertEquals(EnumGameType.CREATIVE, capturedMode.get());

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/dim mite:underworld"));
        assertEquals(DimensionArgument.UNDERWORLD, capturedDim.get());
        assertEquals(-2, DimensionArgument.toNumericDimensionId(capturedDim.get()));

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/dim fish_dimension:42"));
        assertEquals(Identifier.parse("fish_dimension:42"), capturedDim.get());
        assertEquals(42, DimensionArgument.toNumericDimensionId(capturedDim.get()));
        assertEquals(Identifier.parse("fish_dimension:42"), DimensionArgument.fromNumericDimensionId(42));
        assertNull(DimensionArgument.toNumericDimensionId(Identifier.parse("dimension:42")));

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/rng 2..8"));
        assertTrue(capturedRange.get().matches(2));
        assertTrue(capturedRange.get().matches(8));
        assertFalse(capturedRange.get().matches(1));
        assertFalse(capturedRange.get().matches(9));
    }

    @Test
    void entitySelectorAndResourceOrTagArgumentsParseAndSuggest() throws Exception {
        HolderLookup.Provider registries = testRegistries();
        AtomicReference<EntitySelector> capturedSelector = new AtomicReference<>();
        AtomicReference<ResourceOrTagArgument.Result<String>> capturedTagOrRes = new AtomicReference<>();

        Commands commands = new Commands(CommandBuildContext.simple(registries), d -> {
            d.register(Commands.literal("select")
                    .then(Commands.argument("targets", EntityArgument.entities())
                            .executes(ctx -> {
                                capturedSelector.set(ctx.getArgument("targets", EntitySelector.class));
                                return 1;
                            })));
            d.register(Commands.literal("single_player")
                    .then(Commands.argument("player", EntityArgument.player())
                            .executes(ctx -> 1)));
            d.register(Commands.literal("ore")
                    .then(Commands.argument("target", ResourceOrTagArgument.resourceOrTag(ORES_KEY))
                            .executes(ctx -> {
                                capturedTagOrRes.set(ResourceOrTagArgument.getResourceOrTag(ctx, "target", ORES_KEY));
                                return 1;
                            })));
        });

        CommandSourceStack op = source(2, 0, 64, 0, 0, 0);
        CommandSourceStack nonOp = source(0, 0, 64, 0, 0, 0);

        // Selector with options succeeds for op
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(op, "/select @e[type=Zombie,limit=3,distance=..12,sort=nearest]"));
        assertNotNull(capturedSelector.get());
        assertEquals(3, capturedSelector.get().getMaxResults());
        assertTrue(capturedSelector.get().includesEntities());
        assertTrue(capturedSelector.get().isWorldLimited());

        // Selector rejected for non-op, player name accepted
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(nonOp, "/select @e"));
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(nonOp, "/select Steve"));
        assertEquals("Steve", capturedSelector.get().getPlayerName());

        // Single-player argument rejects @a and @e
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(op, "/single_player @a"));
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(op, "/single_player @e[limit=1]"));
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(op, "/single_player @p"));

        // ResourceOrTag parses both #tag and single element
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(op, "/ore #mite:metals"));
        assertEquals("#mite:metals", capturedTagOrRes.get().asPrintable());
        assertTrue(capturedTagOrRes.get().cast(ORES_KEY).isPresent());
        assertTrue(capturedTagOrRes.get().cast(ResourceKey.createRegistryKey(Identifier.parse("other:ores"))).isEmpty());
        assertTrue(capturedTagOrRes.get().test(registries.registryOrThrow(ORES_KEY).get(Identifier.parse("mite:copper_ore")).orElseThrow()));
        assertFalse(capturedTagOrRes.get().test(registries.registryOrThrow(ORES_KEY).get(Identifier.parse("mite:mithril_ore")).orElseThrow()));

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(op, "/ore mite:mithril_ore"));
        assertEquals("mite:mithril_ore", capturedTagOrRes.get().asPrintable());

        // Suggestions for #tag
        SuggestionContext sugCtx = suggestionContext(PermissionSet.of(PermissionLevel.DEV), registries, null);
        Suggestions tagSuggestions = commands.suggestionBox().parse("ore #", sugCtx).computeSuggestions().join();
        assertEquals(List.of("#mite:metals"), tagSuggestions.getList().stream().map(Suggestion::getText).toList());

        // Entity suggestions include @ selectors + online players
        Suggestions entitySuggestions = commands.suggestionBox().parse("select ", sugCtx).computeSuggestions().join();
        List<String> texts = entitySuggestions.getList().stream().map(Suggestion::getText).toList();
        assertTrue(texts.contains("@p"));
        assertTrue(texts.contains("@e"));
        assertTrue(texts.contains("Steve"));
    }

    @Test
    void commandTreeAndSuggestionPacketsRoundTripEndToEnd() throws Exception {
        HolderLookup.Provider registries = testRegistries();
        Commands serverCommands = new Commands(CommandBuildContext.simple(registries), d -> {
            var give = d.register(Commands.literal("give")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.argument("target", EntityArgument.players())
                            .then(Commands.argument("item", ItemArgument.item())
                                    .executes(ctx -> 1))));
            d.register(Commands.literal("g").redirect(give));
            d.register(Commands.literal("mode")
                    .then(Commands.argument("value", GameModeArgument.gameMode())
                            .suggests(new SuggestLiteralString(List.of("survival", "creative")).toBrigadier())
                            .executes(ctx -> 1)));
            d.register(Commands.literal("dynamic")
                    .then(Commands.argument("arg", ResourceArgument.resource(ORES_KEY))
                            .suggests(SuggestionProviders.serverOnly((server, ctx, builder) ->
                                    SuggestionContext.suggest(List.of("server_only"), builder)))
                            .executes(ctx -> 1)));
            d.register(Commands.literal("place")
                    .then(Commands.argument("pos", BlockPosArgument.blockPos())
                            .then(Commands.argument("block", BlockStateArgument.block())
                                    .executes(ctx -> 1))));
        });

        // 1. Serialize filtered command tree for an OP player and transfer via chunked Packet250CustomPayload
        SuggestionContext opServerCtx = suggestionContext(PermissionSet.of(PermissionLevel.DEV), registries, null);
        ClientboundCommandsPacket treePacket = serverCommands.suggestionBox().toPacket(opServerCtx);
        List<Packet250CustomPayload> frames = CommandPayloadCodec.encodeCommandTree(treePacket);
        assertFalse(frames.isEmpty());

        ClientCommandState clientState = new ClientCommandState();
        for (Packet250CustomPayload frame : frames) {
            assertTrue(clientState.receive(frame));
        }

        SuggestionBox clientBox = clientState.suggestionBox();
        assertNotSame(SuggestionBox.EMPTY, clientBox);
        assertNotNull(clientBox.dispatcher().getRoot().getChild("give"));
        assertNotNull(clientBox.dispatcher().getRoot().getChild("g"));
        assertNotNull(clientBox.dispatcher().getRoot().getChild("mode"));
        assertNotNull(clientBox.dispatcher().getRoot().getChild("dynamic"));
        assertNotNull(clientBox.dispatcher().getRoot().getChild("place"));
        // Redirect preserved across wire serialization
        assertSame(
                clientBox.dispatcher().getRoot().getChild("give"),
                clientBox.dispatcher().getRoot().getChild("g").getRedirect()
        );

        // 2. Client-side local suggestions work without asking server (SuggestLiteralString)
        List<String> askedServer = new ArrayList<>();
        SuggestionContext clientCtx = suggestionContext(SuggestionBox.ALLOW_RESTRICTED_COMMANDS, registries, askedServer);
        Suggestions localSuggestions = clientBox.parse("mode ", clientCtx).computeSuggestions().join();
        assertEquals(List.of("creative", "survival"),
                localSuggestions.getList().stream().map(Suggestion::getText).toList());
        assertTrue(askedServer.isEmpty());

        // 3. Server-only lambda suggestion serialized as AskServer triggers clientCtx.customSuggestion(...)
        clientBox.parse("dynamic ", clientCtx).computeSuggestions().join();
        assertEquals(List.of("dynamic "), askedServer);

        // 4. Non-op packet strips restricted /give command
        SuggestionContext playerServerCtx = suggestionContext(PermissionSet.NO_PERMISSIONS, registries, null);
        ClientboundCommandsPacket playerTreePacket = serverCommands.suggestionBox().toPacket(playerServerCtx);
        SuggestionBox playerClientBox = SuggestionBox.fromPacket(playerTreePacket);
        assertNull(playerClientBox.dispatcher().getRoot().getChild("give"));
        assertNotNull(playerClientBox.dispatcher().getRoot().getChild("mode"));

        // 5. Dynamic suggestion request/response round-trip via ClientCommandState
        List<Packet250CustomPayload> sentToServer = new ArrayList<>();
        CompletableFuture<Suggestions> pending = clientState.requestSuggestions("/dynamic ", sentToServer::add);
        assertEquals(1, sentToServer.size());

        ServerboundCommandSuggestionPacket decodedReq = CommandPayloadCodec.decodeSuggestionRequest(sentToServer.getFirst());
        assertEquals("/dynamic ", decodedReq.command());

        ClientboundCommandSuggestionsPacket serverRes = new ClientboundCommandSuggestionsPacket(
                decodedReq.id(),
                9,
                0,
                List.of(new ClientboundCommandSuggestionsPacket.Entry("server_only", "From server"))
        );
        Packet250CustomPayload resPayload = CommandPayloadCodec.encodeSuggestionResponse(serverRes);
        assertTrue(clientState.receive(resPayload));

        Suggestions completed = pending.join();
        assertEquals(1, completed.getList().size());
        assertEquals("server_only", completed.getList().getFirst().getText());
        assertEquals("From server", completed.getList().getFirst().getTooltip().getString());
        assertEquals(9, completed.getRange().getStart());
    }

    @Test
    void allPhase2SerializableArgumentsRoundTripStreamCodec() throws IOException {
        List<SerializableArgument<?>> args = List.of(
                BlockPosArgument.INSTANCE,
                BlockStateArgument.INSTANCE,
                DimensionArgument.INSTANCE,
                new EntityArgument(true, false),
                new EntityArgument(false, true),
                GameModeArgument.INSTANCE,
                ItemArgument.INSTANCE,
                RangeArgument.Ints.INSTANCE,
                RangeArgument.Floats.INSTANCE,
                new ResourceArgument<>(ORES_KEY),
                new ResourceOrTagArgument(ORES_KEY),
                RotationArgument.INSTANCE,
                new Vec2Argument(false),
                new Vec3Argument(true)
        );
        for (SerializableArgument<?> arg : args) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SerializableArgumentTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(out)), arg);
            SerializableArgument<?> decoded = SerializableArgumentTypes.STREAM_CODEC.decode(
                    StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(out.toByteArray()))));
            if (arg instanceof ResourceOrTagArgument) {
                var encoded = new ByteArrayOutputStream();
                SerializableArgumentTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(encoded)), decoded);
                assertArrayEquals(out.toByteArray(), encoded.toByteArray());
                assertInstanceOf(ResourceOrTagArgument.class, decoded);
            } else assertEquals(arg, decoded);
        }
    }
}
