package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.List;
import net.minecraft.NBTTagCompound;
import net.minecraft.nbt.TagParser;

public final class CompoundTagArgument implements SerializableArgument.ContextFree<NBTTagCompound> {
    public static final CompoundTagArgument INSTANCE = new CompoundTagArgument();
    public static final SerializableArgument.Type<CompoundTagArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final List<String> EXAMPLES = List.of("{}", "{foo=bar}");

    private CompoundTagArgument() {}

    public static ArgumentType<NBTTagCompound> compoundTag() {
        return INSTANCE.toBrigadier();
    }

    public static NBTTagCompound getCompoundTag(CommandContext<?> context, String name) {
        return context.getArgument(name, NBTTagCompound.class);
    }

    @Override
    public NBTTagCompound parse(StringReader reader) throws CommandSyntaxException {
        return TagParser.parseCompound(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<CompoundTagArgument> type() {
        return TYPE;
    }
}
