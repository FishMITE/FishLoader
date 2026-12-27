package net.neoforged.neoforge.common.data;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/** A provider owns one stack. A single-use output snapshots its context without changing that stack. */
public final class RecipeOutputWrapper implements ScopedRecipeOutput {
    @FunctionalInterface
    public interface Sink {
        void write(Identifier id, RecipeDefinition value, List<ICondition> conditions);
    }

    @FunctionalInterface
    public interface EncodedSink {
        void write(Identifier id, com.google.gson.JsonObject body, List<ICondition> conditions);
    }

    private final EncodedSink encoded;
    @Override public void acceptEncoded(Identifier id, com.google.gson.JsonObject body, ICondition... conditions) {
        encoded.write(id, body, Stream.concat(active().conditions.stream(), List.of(conditions).stream()).toList());
    }

    private record Context(String mod, List<ICondition> conditions) {}
    private final Sink sink;
    private final RecipeOutputWrapper root;
    private final Context previous;
    private final Context installed;
    private Context current;
    private boolean closed;

    public RecipeOutputWrapper(Sink sink) { this(sink, (id, body, conditions) -> {
        throw new UnsupportedOperationException("Output cannot carry custom recipes");
    }); }

    public RecipeOutputWrapper(Sink sink, EncodedSink encoded) {
        this(sink, encoded, new Context(null, List.of()));
    }

    private RecipeOutputWrapper(Sink sink, EncodedSink encoded, Context context) {
        this.encoded = encoded;
        this.sink = sink;
        root = this;
        previous = installed = null;
        current = context;
    }

    private RecipeOutputWrapper(RecipeOutputWrapper parent, Context context) {
        root = parent.root;
        sink = parent.sink;
        encoded = parent.encoded;
        previous = root.current;
        root.current = installed = context;
    }

    private static RecipeOutputWrapper wrap(RecipeOutput output) {
        if (output instanceof RecipeOutputWrapper wrapper) return wrapper;
        return new RecipeOutputWrapper((id, recipe, conditions) ->
                output.accept(id, recipe, conditions.toArray(ICondition[]::new)),
                (id, body, conditions) -> output.acceptEncoded(id, body, conditions.toArray(ICondition[]::new)));
    }

    private Context active() {
        if (closed) throw new IllegalStateException("Closed recipe scope");
        return root.current;
    }

    private Context extend(UnaryOperator<RecipeContextBuilder> configure) {
        var parent = active();
        var next = configure.apply(new RecipeContextBuilder(parent.mod));
        return new Context(next.mod, Stream.concat(parent.conditions.stream(), next.conditions.stream()).toList());
    }

    public static RecipeOutputWrapper withContext(RecipeOutput output, UnaryOperator<RecipeContextBuilder> configure) {
        var wrapper = wrap(output);
        return new RecipeOutputWrapper(wrapper, wrapper.extend(configure));
    }

    public static RecipeOutput singleUse(RecipeOutput output, UnaryOperator<RecipeContextBuilder> configure) {
        var wrapper = wrap(output);
        return new RecipeOutputWrapper(wrapper.sink, wrapper.encoded, wrapper.extend(configure));
    }

    @Override public void close() {
        if (installed == null || root.current != installed)
            throw new IllegalStateException("Recipe scopes must close once, innermost first");
        root.current = previous;
        closed = true;
    }

    @Override public Identifier defaultId(Identifier id) {
        var namespace = active().mod;
        return namespace == null ? id : Identifier.fromNamespaceAndPath(namespace, id.getPath());
    }

    @Override public void accept(Identifier id, RecipeDefinition value) {
        sink.write(id, value, active().conditions);
    }

    @Override public void accept(Identifier id, RecipeDefinition value, ICondition... conditions) {
        sink.write(id, value, Stream.concat(active().conditions.stream(), List.of(conditions).stream()).toList());
    }
}
