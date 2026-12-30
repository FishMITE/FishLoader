package net.minecraft.commands.arguments;

import com.mojang.serialization.Codec;
import java.io.IOException;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.RotationArgument;
import net.minecraft.commands.arguments.coordinates.Vec2Argument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.server.command.EnumArgument;
import net.neoforged.neoforge.server.command.ModIdArgument;

public final class SerializableArgumentTypes {
    public static final ResourceKey<Registry<SerializableArgument.Type<?>>> REGISTRY_KEY =
            Registries.COMMAND_ARGUMENT_TYPE;

    public static final WritableRegistry<SerializableArgument.Type<?>> REGISTRY = new MappedRegistry<>(REGISTRY_KEY);

    public static final Codec<SerializableArgument<?>> CODEC = REGISTRY.byNameCodec()
            .dispatch(SerializableArgument::type, SerializableArgument.Type::codec);

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final StreamCodec<StreamCodec.IO, SerializableArgument<?>> STREAM_CODEC = StreamCodec.ofIO(
            (out, argument) -> {
                SerializableArgument.Type type = argument.type();
                int id = REGISTRY.getIdOrThrow(type);
                out.writeInt(id);
                type.streamCodec().encode(StreamCodec.IO.writing(out), argument);
            },
            in -> {
                int id = in.readInt();
                SerializableArgument.Type<?> type = REGISTRY.byIdOrThrow(id);
                if (type == null) {
                    throw new IOException("Unknown command argument type id: " + id);
                }
                return type.streamCodec().decode(StreamCodec.IO.reading(in));
            }
    );

    static {
        bootstrap(REGISTRY);
    }

    private SerializableArgumentTypes() {}

    public static void bootstrap() {}

    private static void bootstrap(WritableRegistry<SerializableArgument.Type<?>> registry) {
        // Brigadier primitives
        Registry.register(registry, Identifier.fromNamespaceAndPath("brigadier", "bool"), BooleanArgument.TYPE);
        Registry.register(registry, Identifier.fromNamespaceAndPath("brigadier", "double"), DoubleArgument.TYPE);
        Registry.register(registry, Identifier.fromNamespaceAndPath("brigadier", "float"), FloatArgument.TYPE);
        Registry.register(registry, Identifier.fromNamespaceAndPath("brigadier", "integer"), IntegerArgument.TYPE);
        Registry.register(registry, Identifier.fromNamespaceAndPath("brigadier", "long"), LongArgument.TYPE);
        Registry.register(registry, Identifier.fromNamespaceAndPath("brigadier", "string"), StringArgument.TYPE);

        // Minecraft arguments
        Registry.register(registry, "block_pos", BlockPosArgument.TYPE);
        Registry.register(registry, "block_state", BlockStateArgument.TYPE);
        Registry.register(registry, "color", ColorArgument.TYPE);
        Registry.register(registry, "dimension", DimensionArgument.TYPE);
        Registry.register(registry, "entity", EntityArgument.TYPE);
        Registry.register(registry, "float_range", RangeArgument.Floats.TYPE);
        Registry.register(registry, "gamemode", GameModeArgument.TYPE);
        Registry.register(registry, "int_range", RangeArgument.Ints.TYPE);
        Registry.register(registry, "item_stack", ItemArgument.TYPE);
        Registry.register(registry, "message", MessageArgument.TYPE);
        Registry.register(registry, "nbt_compound_tag", CompoundTagArgument.TYPE);
        Registry.register(registry, "pattern", PatternArgument.TYPE);
        Registry.register(registry, "resource", ResourceArgument.TYPE);
        Registry.register(registry, "resource_key", ResourceKeyArgument.TYPE);
        Registry.register(registry, "resource_location", IdentifierArgument.TYPE);
        Registry.register(registry, "resource_or_tag", ResourceOrTagArgument.TYPE);
        Registry.register(registry, "resource_or_tag_key", ResourceOrTagKeyArgument.TYPE);
        Registry.register(registry, "rotation", RotationArgument.TYPE);
        Registry.register(registry, "time", TimeArgument.TYPE);
        Registry.register(registry, "uuid", UuidArgument.TYPE);
        Registry.register(registry, "vec2", Vec2Argument.TYPE);
        Registry.register(registry, "vec3", Vec3Argument.TYPE);

        // NeoForge extension arguments
        Registry.register(registry, Identifier.fromNamespaceAndPath("neoforge", "enum"), EnumArgument.TYPE);
        Registry.register(registry, Identifier.fromNamespaceAndPath("neoforge", "modid"), ModIdArgument.TYPE);
    }
}
