package net.minecraft.client.data.models;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.model.ModelInstance;
import net.minecraft.client.renderer.block.dispatch.multipart.CombinedCondition;
import net.minecraft.client.renderer.block.dispatch.multipart.Condition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

public final class BlockModelGenerators {
    private final ModelProvider output;

    public final BiConsumer<Identifier, ModelInstance> modelOutput;

    BlockModelGenerators(ModelProvider output, BiConsumer<Identifier, ModelInstance> modelOutput) {
        this.output = output;
        this.modelOutput = modelOutput;
    }

    public static ConditionBuilder condition() {
        return new ConditionBuilder();
    }

    @SafeVarargs
    public static <T extends Enum<T> & StringRepresentable> ConditionBuilder condition(EnumProperty<T> property, T term, T... additionalTerms) {
        return condition().term(property, term, additionalTerms);
    }

    public static ConditionBuilder condition(BooleanProperty property, boolean term) {
        return condition().term(property, term);
    }

    public static Condition or(ConditionBuilder... terms) {
        return new CombinedCondition(CombinedCondition.Operation.OR, Stream.of(terms).map(ConditionBuilder::build).toList());
    }

    public static Condition and(ConditionBuilder... terms) {
        return new CombinedCondition(CombinedCondition.Operation.AND, Stream.of(terms).map(ConditionBuilder::build).toList());
    }

    // R196 blockstate output still used by the copper example until the dispatcher can bake models.
    public record Variant(Identifier model, int x, int y, boolean uvLock) {
        public Variant(Identifier model, int y) {
            this(model, 0, y, false);
        }

        public Variant {
            if (x < 0 || x >= 360 || x % 90 != 0) throw new IllegalArgumentException("Invalid x rotation " + x);
            if (y < 0 || y >= 360 || y % 90 != 0) throw new IllegalArgumentException("Invalid y rotation " + y);
        }
    }

    public void variants(Identifier block, Map<String, Variant> choices) {
        if (choices.isEmpty()) throw new IllegalArgumentException("No variants for " + block);
        var variants = new JsonObject();
        choices.forEach((key, variant) -> {
            output.reference(block, "variant.model", variant.model());
            var json = new JsonObject();
            json.addProperty("model", variant.model().toString());
            if (variant.x() != 0) json.addProperty("x", variant.x());
            if (variant.y() != 0) json.addProperty("y", variant.y());
            if (variant.uvLock()) json.addProperty("uvlock", true);
            variants.add(key, json);
        });
        var json = new JsonObject();
        json.add("variants", variants);
        output.blockState(block, json);
    }
}
