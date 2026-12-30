package net.minecraft.commands.arguments;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;

/**
 * @deprecated Use the standard 26.4 argument classes directly:
 * {@link IntegerArgument}, {@link LongArgument}, {@link FloatArgument},
 * {@link DoubleArgument}, and {@link StringArgument}.
 */
@Deprecated(forRemoval = false)
public final class PrimitiveArguments {
    private PrimitiveArguments() {}

    public static ArgumentType<Integer> integer() { return IntegerArgument.integer(); }
    public static ArgumentType<Integer> integer(int min) { return IntegerArgument.integer(min); }
    public static ArgumentType<Integer> integer(int min, int max) { return IntegerArgument.integer(min, max); }
    public static int getInteger(CommandContext<?> context, String name) { return IntegerArgument.getInteger(context, name); }

    public static ArgumentType<Long> longArg() { return LongArgument.longArg(); }
    public static ArgumentType<Long> longArg(long min) { return LongArgument.longArg(min); }
    public static ArgumentType<Long> longArg(long min, long max) { return LongArgument.longArg(min, max); }
    public static long getLong(CommandContext<?> context, String name) { return LongArgument.getLong(context, name); }

    public static ArgumentType<Float> floatArg() { return FloatArgument.floatArg(); }
    public static ArgumentType<Float> floatArg(float min) { return FloatArgument.floatArg(min); }
    public static ArgumentType<Float> floatArg(float min, float max) { return FloatArgument.floatArg(min, max); }
    public static float getFloat(CommandContext<?> context, String name) { return FloatArgument.getFloat(context, name); }

    public static ArgumentType<Double> doubleArg() { return DoubleArgument.doubleArg(); }
    public static ArgumentType<Double> doubleArg(double min) { return DoubleArgument.doubleArg(min); }
    public static ArgumentType<Double> doubleArg(double min, double max) { return DoubleArgument.doubleArg(min, max); }
    public static double getDouble(CommandContext<?> context, String name) { return DoubleArgument.getDouble(context, name); }

    public static ArgumentType<String> word() { return StringArgument.word(); }
    public static ArgumentType<String> string() { return StringArgument.string(); }
    public static ArgumentType<String> greedyString() { return StringArgument.greedyString(); }
    public static String getString(CommandContext<?> context, String name) { return StringArgument.getString(context, name); }
}
