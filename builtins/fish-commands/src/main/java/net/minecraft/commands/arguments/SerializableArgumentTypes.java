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
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class SerializableArgumentTypes {
    public static final ResourceKey<Registry<SerializableArgument.Type<?>>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("command_argument_type"));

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

    private static void bootstrap(WritableRegistry<SerializableArgument.Type<?>> registry) {
        Registry.register(registry, "block_pos", BlockPosArgument.TYPE);
        Registry.register(registry, "block_state", BlockStateArgument.TYPE);
        Registry.register(registry, "bool", BooleanArgument.TYPE);
        Registry.register(registry, "dimension", DimensionArgument.TYPE);
        Registry.register(registry, "double", PrimitiveArguments.DoubleArg.TYPE);
        Registry.register(registry, "entity", EntityArgument.TYPE);
        Registry.register(registry, "float", PrimitiveArguments.FloatArg.TYPE);
        Registry.register(registry, "float_range", RangeArgument.Floats.TYPE);
        Registry.register(registry, "gamemode", GameModeArgument.TYPE);
        Registry.register(registry, "greedy_string", PrimitiveArguments.GreedyArg.TYPE);
        Registry.register(registry, "int_range", RangeArgument.Ints.TYPE);
        Registry.register(registry, "integer", PrimitiveArguments.IntArg.TYPE);
        Registry.register(registry, "item_stack", ItemArgument.TYPE);
        Registry.register(registry, "long", PrimitiveArguments.LongArg.TYPE);
        Registry.register(registry, "quoted_string", PrimitiveArguments.QuotedArg.TYPE);
        Registry.register(registry, "resource", ResourceArgument.TYPE);
        Registry.register(registry, "resource_location", IdentifierArgument.TYPE);
        Registry.register(registry, "resource_or_tag", ResourceOrTagArgument.TYPE);
        Registry.register(registry, "rotation", RotationArgument.TYPE);
        Registry.register(registry, "vec2", Vec2Argument.TYPE);
        Registry.register(registry, "vec3", Vec3Argument.TYPE);
        Registry.register(registry, "word", PrimitiveArguments.WordArg.TYPE);
    }
}
