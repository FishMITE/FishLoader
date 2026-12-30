package net.minecraft.commands;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.EnumChatFormatting;
import net.minecraft.Item;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.arguments.ColorArgument;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.commands.arguments.PatternArgument;
import net.minecraft.commands.arguments.ResourceKeyArgument;
import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.SerializableArgumentTypes;
import net.minecraft.commands.arguments.StringRepresentableArgument;
import net.minecraft.commands.arguments.TimeArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.AvailableSounds;
import net.minecraft.commands.suggestions.PostEffects;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SerializableSuggestionTypes;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.suggestions.SummonableEntities;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.server.command.EnumArgument;
import net.neoforged.neoforge.server.command.ModIdArgument;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Command264AlignmentTest {
    private static final ResourceKey<Registry<String>> CUSTOM_KEY =
            ResourceKey.createRegistryKey(Identifier.parse("test:custom_items"));
    private static final TagKey<String> TAG_SPECIAL =
            TagKey.create(CUSTOM_KEY, Identifier.parse("test:special"));

    private static final DataComponentType<String> COMP_NAME =
            DataComponentType.<String>builder().persistent(Codec.STRING).build();
    private static final DataComponentType<Integer> COMP_POWER =
            DataComponentType.<Integer>builder().persistent(Codec.INT).build();
    private static final DataComponentType<Boolean> COMP_FRAGILE =
            DataComponentType.<Boolean>builder().persistent(Codec.BOOL).build();
    private static final DataComponentType<Integer> COMP_TRANSIENT =
            DataComponentType.<Integer>builder().networkSynchronized(StreamCodec.ofIO((o, v) -> o.writeInt(v), i -> i.readInt())).build();

    enum SampleMode implements StringRepresentable {
        FAST("fast_mode"),
        SAFE("safe_mode");

        private final String serialized;
        SampleMode(String serialized) { this.serialized = serialized; }

        @Override
        public String getSerializedName() { return this.serialized; }

        static final Codec<SampleMode> CODEC = Codec.STRING.comapFlatMap(
                s -> {
                    for (SampleMode m : values()) {
                        if (m.serialized.equals(s)) return com.mojang.serialization.DataResult.success(m);
                    }
                    return com.mojang.serialization.DataResult.error(() -> "Unknown mode: " + s);
                },
                SampleMode::getSerializedName
        );
    }

    static final class SampleModeArgument extends StringRepresentableArgument<SampleMode> {
        static final SampleModeArgument INSTANCE = new SampleModeArgument();
        static final SerializableArgument.Type<SampleModeArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

        private SampleModeArgument() {
            super(SampleMode.CODEC, SampleMode::values);
        }

        @Override
        public SerializableArgument.Type<? extends SerializableArgument.ContextFree<SampleMode>> type() {
            return TYPE;
        }
    }

    private static CommandSourceStack testSource(PermissionLevel level, List<String> messages) {
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(ChatMessageComponent message) { messages.add(message.toJson()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new CommandSourceStack(
                sink, null, Vec3.createVectorHelper(0, 64, 0), 0.0F, 0.0F, null,
                PermissionSet.of(level), "Tester", null, null, false, false
        );
    }

    private static SuggestionContext suggestionContext(
            HolderLookup.Provider registries,
            @Nullable List<String> askedServer
    ) {
        return new SuggestionContext() {
            @Override public Collection<String> onlinePlayerNames() { return List.of("Alice"); }
            @Override public CompletableFuture<Suggestions> customSuggestion(CommandContext<?> context) {
                if (askedServer != null) askedServer.add(context.getInput());
                return Suggestions.empty();
            }
            @Override @Nullable public MinecraftServer server() { return null; }
            @Override @Nullable public World level() { return null; }
            @Override @Nullable public Entity entity() { return null; }
            @Override public HolderLookup.Provider registries() { return registries; }
            @Override public PermissionSet permissions() { return PermissionSet.ALL_PERMISSIONS; }
        };
    }

    private static HolderLookup.Provider mockCommandRegistries() {
        var custom = new MappedRegistry<String>(CUSTOM_KEY) {
            void bind(Map<TagKey<String>, Set<net.minecraft.core.Holder.Reference<String>>> tags) {
                this.bindTags(tags);
            }
        };
        Registry.register(custom, "minecraft:ruby", "ruby");
        Registry.register(custom, "mite:adamantite", "adamantite");
        custom.freeze();
        custom.bind(Map.of(TAG_SPECIAL, Set.of(custom.getHolder(Identifier.parse("minecraft:ruby")).orElseThrow())));

        var sounds = new MappedRegistry<SoundEvent>(Registries.SOUND_EVENT);
        Registry.register(sounds, "minecraft:entity.pig.ambient", SoundEvent.createVariableRangeEvent(Identifier.parse("minecraft:entity.pig.ambient")));
        sounds.freeze();

        var entities = new MappedRegistry<EntityType<?>>(Registries.ENTITY_TYPE);
        ResourceKey<EntityType<?>> zombieKey = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.parse("minecraft:zombie"));
        Registry.register(entities, "minecraft:zombie", EntityType.Builder.of((t, w) -> null, MobCategory.MONSTER).build(zombieKey));
        entities.freeze();

        var components = new MappedRegistry<DataComponentType<?>>(Registries.DATA_COMPONENT_TYPE);
        Registry.register(components, "test:name", COMP_NAME);
        Registry.register(components, "test:power", COMP_POWER);
        Registry.register(components, "test:fragile", COMP_FRAGILE);
        Registry.register(components, "test:transient_val", COMP_TRANSIENT);
        components.freeze();

        var items = new MappedRegistry<Item>(Registries.ITEM);
        // Plain Object instances via unsafe allocation are avoided: use null-free stub lookup wrapper
        HolderLookup.Provider base = HolderLookup.Provider.create(custom, sounds, entities, components, items);
        return base;
    }

    private static HolderLookup.Provider mockItemComponentRegistries() {
        var components = new MappedRegistry<DataComponentType<?>>(Registries.DATA_COMPONENT_TYPE);
        Registry.register(components, "test:name", COMP_NAME);
        Registry.register(components, "test:power", COMP_POWER);
        Registry.register(components, "test:fragile", COMP_FRAGILE);
        Registry.register(components, "test:transient_val", COMP_TRANSIENT);
        components.freeze();

        Registry<Item> itemView = new MappedRegistry<>(Registries.ITEM) {
            private final java.lang.reflect.Constructor<?> refCtor = referenceConstructor();
            private final Map<Identifier, net.minecraft.core.Holder.Reference<Item>> entries = Map.of(
                    Identifier.parse("minecraft:stick"), ref(this, "minecraft:stick"),
                    Identifier.parse("minecraft:planks"), ref(this, "minecraft:planks")
            );

            private java.lang.reflect.Constructor<?> referenceConstructor() {
                try {
                    var ctor = net.minecraft.core.Holder.Reference.class.getDeclaredConstructor(
                            MappedRegistry.class, ResourceKey.class, Object.class);
                    ctor.setAccessible(true);
                    return ctor;
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            }

            @SuppressWarnings("unchecked")
            private net.minecraft.core.Holder.Reference<Item> ref(MappedRegistry<Item> owner, String id) {
                try {
                    return (net.minecraft.core.Holder.Reference<Item>) refCtor.newInstance(
                            owner, ResourceKey.create(Registries.ITEM, Identifier.parse(id)), null);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            }

            @Override
            public java.util.Optional<net.minecraft.core.Holder.Reference<Item>> getHolder(Identifier id) {
                return java.util.Optional.ofNullable(entries.get(id));
            }

            @Override
            public Set<Identifier> keySet() {
                return entries.keySet();
            }
        };
        return HolderLookup.Provider.create(components, itemView);
    }

    @Test
    void commandRegistriesMatchKeysAndRegisterStandardEntries() {
        assertEquals(Registries.COMMAND_ARGUMENT_TYPE, SerializableArgumentTypes.REGISTRY.key());
        assertEquals(Registries.COMMAND_SUGGESTION_TYPE, SerializableSuggestionTypes.REGISTRY.key());

        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("brigadier:bool")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("brigadier:integer")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("brigadier:long")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("brigadier:float")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("brigadier:double")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("brigadier:string")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:color")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:message")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:nbt_compound_tag")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:pattern")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:resource_key")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:resource_or_tag_key")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:time")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("minecraft:uuid")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("neoforge:enum")));
        assertNotNull(SerializableArgumentTypes.REGISTRY.getValue(Identifier.parse("neoforge:modid")));

        assertNotNull(SerializableSuggestionTypes.REGISTRY.getValue(Identifier.parse("minecraft:ask_server")));
        assertNotNull(SerializableSuggestionTypes.REGISTRY.getValue(Identifier.parse("minecraft:available_sounds")));
        assertNotNull(SerializableSuggestionTypes.REGISTRY.getValue(Identifier.parse("minecraft:summonable_entities")));
        assertNotNull(SerializableSuggestionTypes.REGISTRY.getValue(Identifier.parse("minecraft:post_effects")));
        assertNotNull(SerializableSuggestionTypes.REGISTRY.getValue(Identifier.parse("minecraft:literal")));
    }

    @Test
    void suggestionProvidersWorkLocallyAndOverWire() {
        HolderLookup.Provider registries = mockCommandRegistries();
        Commands commands = new Commands(CommandBuildContext.simple(registries), d -> {
            d.register(Commands.literal("sound")
                    .then(Commands.argument("id", net.minecraft.commands.arguments.IdentifierArgument.id())
                            .suggests(SuggestionProviders.AVAILABLE_SOUNDS)
                            .executes(ctx -> 1)));
            d.register(Commands.literal("spawn")
                    .then(Commands.argument("id", net.minecraft.commands.arguments.IdentifierArgument.id())
                            .suggests(SuggestionProviders.SUMMONABLE_ENTITIES)
                            .executes(ctx -> 1)));
            d.register(Commands.literal("fx")
                    .then(Commands.argument("id", net.minecraft.commands.arguments.IdentifierArgument.id())
                            .suggests(SuggestionProviders.POST_EFFECTS)
                            .executes(ctx -> 1)));
            d.register(Commands.literal("srv")
                    .then(Commands.argument("val", net.minecraft.commands.arguments.StringArgument.word())
                            .suggests(SuggestionProviders.serverOnly((server, ctx, builder) ->
                                    SuggestionContext.suggest(List.of("from_server"), builder)))
                            .executes(ctx -> 1)));
            d.register(Commands.literal("lit")
                    .then(Commands.argument("val", net.minecraft.commands.arguments.StringArgument.word())
                            .suggests(SuggestionProviders.literal("one", "two"))
                            .executes(ctx -> 1)));
        });

        SuggestionContext serverCtx = suggestionContext(registries, null);
        assertEquals(List.of("minecraft:entity.pig.ambient"),
                commands.suggestionBox().parse("sound ", serverCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertEquals(List.of("minecraft:zombie"),
                commands.suggestionBox().parse("spawn ", serverCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertTrue(commands.suggestionBox().parse("fx ", serverCtx).computeSuggestions().join().isEmpty());
        assertEquals(List.of("from_server"),
                commands.suggestionBox().parse("srv ", serverCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertEquals(List.of("one", "two"),
                commands.suggestionBox().parse("lit ", serverCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());

        // Round-trip over ClientboundCommandsPacket
        ClientboundCommandsPacket packet = commands.suggestionBox().toPacket(serverCtx);
        SuggestionBox clientBox = SuggestionBox.fromPacket(packet);
        List<String> asked = new ArrayList<>();
        SuggestionContext clientCtx = suggestionContext(registries, asked);

        assertEquals(List.of("minecraft:entity.pig.ambient"),
                clientBox.parse("sound ", clientCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertEquals(List.of("minecraft:zombie"),
                clientBox.parse("spawn ", clientCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertEquals(List.of("one", "two"),
                clientBox.parse("lit ", clientCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertTrue(asked.isEmpty());

        clientBox.parse("srv ", clientCtx).computeSuggestions().join();
        assertEquals(List.of("srv "), asked);
    }

    @Test
    void neoforgeAndVanilla264ArgumentsParseSuggestAndRoundTrip() throws IOException, CommandSyntaxException {
        HolderLookup.Provider registries = mockCommandRegistries();
        AtomicReference<SampleMode> capturedEnum = new AtomicReference<>();
        AtomicReference<String> capturedMod = new AtomicReference<>();
        AtomicReference<ResourceKey<String>> capturedKey = new AtomicReference<>();
        AtomicReference<ResourceOrTagKeyArgument.Result<String>> capturedKeyOrTag = new AtomicReference<>();
        AtomicReference<String> capturedMsg = new AtomicReference<>();
        AtomicReference<EnumChatFormatting> capturedColor = new AtomicReference<>();
        AtomicReference<UUID> capturedUuid = new AtomicReference<>();
        AtomicReference<Integer> capturedTime = new AtomicReference<>();
        AtomicReference<NBTTagCompound> capturedNbt = new AtomicReference<>();
        AtomicReference<Pattern> capturedPattern = new AtomicReference<>();

        Commands commands = new Commands(CommandBuildContext.simple(registries), d -> {
            d.register(Commands.literal("mode")
                    .then(Commands.argument("m", EnumArgument.enumArgument(SampleMode.class))
                            .executes(ctx -> {
                                capturedEnum.set(EnumArgument.getEnum(ctx, "m", SampleMode.class));
                                return 1;
                            })));
            d.register(Commands.literal("mod")
                    .then(Commands.argument("id", ModIdArgument.modIdArgument())
                            .executes(ctx -> {
                                capturedMod.set(ModIdArgument.getModId(ctx, "id"));
                                return 1;
                            })));
            d.register(Commands.literal("rkey")
                    .then(Commands.argument("k", ResourceKeyArgument.key(CUSTOM_KEY))
                            .executes(ctx -> {
                                capturedKey.set(ResourceKeyArgument.getRegistryKey(ctx, "k", CUSTOM_KEY));
                                return 1;
                            })));
            d.register(Commands.literal("rkeytag")
                    .then(Commands.argument("k", ResourceOrTagKeyArgument.resourceOrTagKey(CUSTOM_KEY))
                            .executes(ctx -> {
                                capturedKeyOrTag.set(ResourceOrTagKeyArgument.getResourceOrTagKey(ctx, "k", CUSTOM_KEY));
                                return 1;
                            })));
            d.register(Commands.literal("say")
                    .then(Commands.argument("msg", MessageArgument.message())
                            .executes(ctx -> {
                                capturedMsg.set(MessageArgument.getMessage(ctx, "msg").toString());
                                return 1;
                            })));
            d.register(Commands.literal("color")
                    .then(Commands.argument("c", ColorArgument.color())
                            .executes(ctx -> {
                                capturedColor.set(ColorArgument.getColor(ctx, "c"));
                                return 1;
                            })));
            d.register(Commands.literal("uuid")
                    .then(Commands.argument("u", UuidArgument.uuid())
                            .executes(ctx -> {
                                capturedUuid.set(UuidArgument.getUuid(ctx, "u"));
                                return 1;
                            })));
            d.register(Commands.literal("wait")
                    .then(Commands.argument("t", TimeArgument.time(10))
                            .executes(ctx -> {
                                capturedTime.set(TimeArgument.getTime(ctx, "t"));
                                return 1;
                            })));
            d.register(Commands.literal("nbt")
                    .then(Commands.argument("tag", CompoundTagArgument.compoundTag())
                            .executes(ctx -> {
                                capturedNbt.set(CompoundTagArgument.getCompoundTag(ctx, "tag"));
                                return 1;
                            })));
            d.register(Commands.literal("regex")
                    .then(Commands.argument("p", PatternArgument.pattern())
                            .executes(ctx -> {
                                capturedPattern.set(PatternArgument.getPattern(ctx, "p"));
                                return 1;
                            })));
        });

        CommandSourceStack src = testSource(PermissionLevel.DEV, new ArrayList<>());
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/mode safe_mode"));
        assertEquals(SampleMode.SAFE, capturedEnum.get());
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/mode FAST"));
        assertEquals(SampleMode.FAST, capturedEnum.get());
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/mode invalid"));

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/mod fish"));
        assertEquals("fish", capturedMod.get());

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/rkey mite:adamantite"));
        assertEquals(ResourceKey.create(CUSTOM_KEY, Identifier.parse("mite:adamantite")), capturedKey.get());

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/rkeytag #test:special"));
        assertEquals("#test:special", capturedKeyOrTag.get().asPrintable());
        assertTrue(capturedKeyOrTag.get().test(registries.registryOrThrow(CUSTOM_KEY).getHolder(Identifier.parse("minecraft:ruby")).orElseThrow()));

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/say hello world"));
        assertEquals("hello world", capturedMsg.get());

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/color gold"));
        assertEquals(EnumChatFormatting.GOLD, capturedColor.get());

        UUID expectedUuid = UUID.fromString("dd12be42-52a9-4a91-a8a1-11c01849e498");
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/uuid dd12be42-52a9-4a91-a8a1-11c01849e498"));
        assertEquals(expectedUuid, capturedUuid.get());

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/wait 2.5s"));
        assertEquals(50, capturedTime.get());
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/wait 1d"));
        assertEquals(24000, capturedTime.get());
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/wait 15t"));
        assertEquals(15, capturedTime.get());
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/wait 20"));
        assertEquals(20, capturedTime.get());
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/wait 5t"));

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/nbt {name:\"a\\\"b\",flag:true,nums:[1,2,3],bytes:[B;1b,2b],ints:[I;7,8]}"));
        assertEquals("a\"b", capturedNbt.get().getString("name"));
        assertEquals(1, capturedNbt.get().getByte("flag"));
        assertEquals(3, ((NBTTagList) capturedNbt.get().getTag("nums")).tagCount());
        assertArrayEquals(new byte[]{1, 2}, ((NBTTagByteArray) capturedNbt.get().getTag("bytes")).byteArray);
        assertArrayEquals(new int[]{7, 8}, ((NBTTagIntArray) capturedNbt.get().getTag("ints")).intArray);

        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/regex \"^[a-z]+$\""));
        assertTrue(capturedPattern.get().matcher("hello").matches());
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/regex \"[unclosed\""));

        // StringRepresentableArgument parse & suggest
        assertEquals(SampleMode.FAST, SampleModeArgument.INSTANCE.parse(new com.mojang.brigadier.StringReader("fast_mode")));
        assertEquals(List.of("fast_mode", "safe_mode"),
                SampleModeArgument.INSTANCE.listSuggestions(null, new SuggestionsBuilder("", 0)).join()
                        .getList().stream().map(Suggestion::getText).toList());

        // TagParser strict error check
        assertThrows(CommandSyntaxException.class, () -> TagParser.parseCompound("{bad}"));

        // StreamCodec round-trip for new serializable argument types
        List<SerializableArgument<?>> roundTrip = List.of(
                ColorArgument.INSTANCE,
                CompoundTagArgument.INSTANCE,
                new EnumArgument<>(SampleMode.class),
                MessageArgument.INSTANCE,
                ModIdArgument.INSTANCE,
                PatternArgument.INSTANCE,
                new ResourceKeyArgument<>(CUSTOM_KEY),
                new ResourceOrTagKeyArgument<>(CUSTOM_KEY),
                new TimeArgument(10),
                UuidArgument.INSTANCE
        );
        for (SerializableArgument<?> arg : roundTrip) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SerializableArgumentTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(out)), arg);
            SerializableArgument<?> decoded = SerializableArgumentTypes.STREAM_CODEC.decode(
                    StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(out.toByteArray()))));
            assertEquals(arg, decoded);
        }

        // Suggestions for TimeArgument units and ColorArgument
        SuggestionContext sugCtx = suggestionContext(registries, null);
        assertEquals(List.of("d", "s", "t"),
                commands.suggestionBox().parse("wait 10", sugCtx).computeSuggestions().join()
                        .getList().stream().map(Suggestion::getText).toList());
        assertTrue(commands.suggestionBox().parse("color gr", sugCtx).computeSuggestions().join()
                .getList().stream().map(Suggestion::getText).toList().containsAll(List.of("gray", "green")));
    }

    @Test
    void itemArgumentParsesLegacyMetaAndDataComponentPatches() {
        HolderLookup.Provider registries = mockItemComponentRegistries();
        AtomicReference<ItemInput> captured = new AtomicReference<>();

        Commands commands = new Commands(CommandBuildContext.simple(registries), d ->
                d.register(Commands.literal("give_test")
                        .then(Commands.argument("item", ItemArgument.item())
                                .executes(ctx -> {
                                    captured.set(ItemArgument.getItem(ctx, "item"));
                                    return 1;
                                }))));

        CommandSourceStack src = testSource(PermissionLevel.DEV, new ArrayList<>());

        // Plain item
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/give_test minecraft:stick"));
        assertEquals(0, captured.get().metadata());
        assertEquals(DataComponentPatch.EMPTY, captured.get().components());

        // Legacy metadata syntax preserved
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(src, "/give_test minecraft:planks[1]"));
        assertEquals(1, captured.get().metadata());
        assertEquals(DataComponentPatch.EMPTY, captured.get().components());

        // 26.4 DataComponent patch syntax (set + remove)
        assertEquals(OptionalInt.of(1), commands.tryPerformPrefixedCommand(
                src, "/give_test minecraft:stick[test:name=\"Excalibur\", test:power=10, !test:fragile]"
        ));
        DataComponentPatch patch = captured.get().components();
        assertEquals("Excalibur", patch.get(COMP_NAME).orElseThrow());
        assertEquals(10, patch.get(COMP_POWER).orElseThrow());
        assertTrue(patch.isPatched(COMP_FRAGILE));
        assertTrue(patch.get(COMP_FRAGILE).isEmpty());

        // Error cases
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/give_test minecraft:stick[test:unknown=1]"));
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/give_test minecraft:stick[test:transient_val=1]"));
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/give_test minecraft:stick[test:power=1,test:power=2]"));
        assertEquals(OptionalInt.of(0), commands.tryPerformPrefixedCommand(src, "/give_test minecraft:stick[test:power=\"bad\"]"));

        // Component suggestions (excludes transient)
        SuggestionContext sugCtx = suggestionContext(registries, null);
        List<String> afterBracket = commands.suggestionBox().parse("give_test minecraft:stick[", sugCtx)
                .computeSuggestions().join().getList().stream().map(Suggestion::getText).toList();
        assertTrue(afterBracket.contains("test:name="));
        assertTrue(afterBracket.contains("test:power="));
        assertTrue(afterBracket.contains("test:fragile="));
        assertFalse(afterBracket.contains("test:transient_val="));

        List<String> afterComma = commands.suggestionBox().parse("give_test minecraft:stick[test:power=1,!", sugCtx)
                .computeSuggestions().join().getList().stream().map(Suggestion::getText).toList();
        assertTrue(afterComma.contains("test:fragile"));
        assertFalse(afterComma.contains("test:fragile="));
    }

    @Test
    void builtinCommandTranslationKeysFormatWithoutErrors() throws IOException {
        java.util.Map<String, String> lang = new java.util.HashMap<>();
        try (var stream = Command264AlignmentTest.class.getResourceAsStream("/assets/minecraft/lang/en_US.lang")) {
            assertNotNull(stream, "Missing /assets/minecraft/lang/en_US.lang on test classpath");
            try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq > 0) {
                        String key = line.substring(0, eq);
                        String value = line.substring(eq + 1).replaceAll("%(\\d+\\$)?[\\d\\.]*[df]", "%$1s");
                        lang.put(key, value);
                    }
                }
            }
        }

        record Case(String key, ChatMessageComponent component, Object[] args, String[] expectedSubstrings) {}
        List<Case> cases = List.of(
                new Case("gameMode.creative", ChatMessageComponent.createFromTranslationKey("gameMode.creative"),
                        new Object[0], new String[]{"Creative"}),
                new Case("gameMode.changed", ChatMessageComponent.createFromTranslationKey("gameMode.changed"),
                        new Object[0], new String[]{"game mode"}),
                new Case("commands.gamemode.success.self", ChatMessageComponent.createFromTranslationWithSubstitutions(
                        "commands.gamemode.success.self", ChatMessageComponent.createFromTranslationKey("gameMode.creative")),
                        new Object[]{"Creative Mode"}, new String[]{"Creative Mode"}),
                new Case("commands.gamemode.success.other", ChatMessageComponent.createFromTranslationWithSubstitutions(
                        "commands.gamemode.success.other", "Steve", ChatMessageComponent.createFromTranslationKey("gameMode.creative")),
                        new Object[]{"Steve", "Creative Mode"}, new String[]{"Steve", "Creative Mode"}),
                new Case("commands.generic.permission", ChatMessageComponent.createFromTranslationKey("commands.generic.permission"),
                        new Object[0], new String[]{"permission"}),
                new Case("commands.time.set", ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.set", 1000L),
                        new Object[]{1000L}, new String[]{"1000"}),
                new Case("commands.time.added", ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.added", 200L),
                        new Object[]{200L}, new String[]{"200"}),
                new Case("commands.give.success", ChatMessageComponent.createFromTranslationWithSubstitutions("commands.give.success", "Stick", 280, 4, "Steve"),
                        new Object[]{"Stick", 280, 4, "Steve"}, new String[]{"Stick", "280", "4", "Steve"}),
                new Case("commands.effect.success", ChatMessageComponent.createFromTranslationWithSubstitutions(
                        "commands.effect.success", ChatMessageComponent.createFromTranslationKey("potion.moveSpeed"), 1, 0, "Steve", 30),
                        new Object[]{"Speed", 1, 0, "Steve", 30}, new String[]{"Speed", "1", "0", "Steve", "30"}),
                new Case("commands.effect.success.removed", ChatMessageComponent.createFromTranslationWithSubstitutions(
                        "commands.effect.success.removed", ChatMessageComponent.createFromTranslationKey("potion.moveSpeed"), "Steve"),
                        new Object[]{"Speed", "Steve"}, new String[]{"Speed", "Steve"}),
                new Case("commands.effect.success.removed.all", ChatMessageComponent.createFromTranslationWithSubstitutions("commands.effect.success.removed.all", "Steve"),
                        new Object[]{"Steve"}, new String[]{"Steve"}),
                new Case("commands.enchant.success", ChatMessageComponent.createFromTranslationKey("commands.enchant.success"),
                        new Object[0], new String[]{"Enchanting"}),
                new Case("commands.kill.success", ChatMessageComponent.createFromTranslationKey("commands.kill.success"),
                        new Object[0], new String[]{"hurt"}),
                new Case("commands.tp.success", ChatMessageComponent.createFromTranslationWithSubstitutions("commands.tp.success", "Steve", "Alex"),
                        new Object[]{"Steve", "Alex"}, new String[]{"Steve", "Alex"}),
                new Case("commands.tp.success.coordinates", ChatMessageComponent.createFromTranslationWithSubstitutions(
                        "commands.tp.success.coordinates", "Steve", "1.00", "64.00", "-2.00"),
                        new Object[]{"Steve", "1.00", "64.00", "-2.00"}, new String[]{"Steve", "1.00", "64.00", "-2.00"})
        );

        for (Case c : cases) {
            String template = lang.get(c.key());
            assertNotNull(template, "Missing translation key in en_US.lang: " + c.key());
            String formatted = String.format(java.util.Locale.ROOT, template, c.args());
            for (String expected : c.expectedSubstrings()) {
                assertTrue(formatted.contains(expected), "Expected '" + expected + "' in '" + formatted + "' for key " + c.key());
            }
            String json = c.component().toJson();
            assertTrue(json.contains("\"translate\":\"" + c.key() + "\""), "Expected translate key in JSON: " + json);
        }
    }

    @Test
    void commandTranslationsHaveMatchingLocalesAndFormatCleanly() {
        var en = new java.util.LinkedHashMap<String, String>();
        var zh = new java.util.LinkedHashMap<String, String>();
        var provider = new org.moddedmite.fishloader.builtin.highway.game.commands.CommandTranslations();
        provider.reload(en, "en_US");
        provider.reload(zh, "zh_CN");

        assertFalse(en.isEmpty());
        assertEquals(en.keySet(), zh.keySet(), "en_US and zh_CN keys must match");

        java.util.regex.Pattern placeholder = java.util.regex.Pattern.compile("%(?:(\\d+)\\$)?s");
        for (String key : en.keySet()) {
            for (var entry : List.of(java.util.Map.entry("en_US", en.get(key)), java.util.Map.entry("zh_CN", zh.get(key)))) {
                String template = entry.getValue();
                assertNotNull(template);
                assertFalse(template.isBlank(), "Blank translation for " + key + " (" + entry.getKey() + ")");
                int maxArg = 0;
                int sequential = 0;
                var matcher = placeholder.matcher(template);
                while (matcher.find()) {
                    if (matcher.group(1) != null) {
                        maxArg = Math.max(maxArg, Integer.parseInt(matcher.group(1)));
                    } else {
                        sequential++;
                    }
                }
                int argCount = Math.max(maxArg, sequential);
                Object[] sampleArgs = new Object[argCount];
                for (int i = 0; i < argCount; i++) {
                    sampleArgs[i] = "ARG" + (i + 1);
                }
                String formatted = String.format(java.util.Locale.ROOT, template, sampleArgs);
                for (int i = 0; i < argCount; i++) {
                    assertTrue(formatted.contains("ARG" + (i + 1)),
                            "Missing arg " + (i + 1) + " in formatted " + key + " (" + entry.getKey() + "): " + formatted);
                }
            }
        }

        var msg = org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage.of(
                "commands.enchant.failed.level",
                "10 is higher than 5",
                10,
                5
        );
        assertEquals("10 is higher than 5", msg.getString());
        assertTrue(msg.toComponent().toJson().contains("\"translate\":\"commands.enchant.failed.level\""));
    }
}
