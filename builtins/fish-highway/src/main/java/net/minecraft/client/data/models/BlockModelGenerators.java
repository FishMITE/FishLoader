package net.minecraft.client.data.models;

import com.google.gson.JsonObject;
import java.util.Map;
import net.minecraft.resources.Identifier;

public final class BlockModelGenerators {
    private final ModelProvider output;

    BlockModelGenerators(ModelProvider output) { this.output = output; }

    public void createTrivialCube(Identifier block) {
        var model = block.withPrefix("block/");
        cube(model, model);
        variants(block, Map.of("", new Variant(model, 0)), model);
    }

    public void cube(Identifier model, Identifier texture) {
        output.model(model, "block/cube_all", Map.of("all", texture));
    }

    public void createHorizontalFacingBlock(Identifier block, Identifier front, Identifier side, Identifier top) {
        var model = block.withPrefix("block/");
        output.model(model, "block/orientable", Map.of("front", front, "side", side, "top", top));
        variants(block, Map.of("facing=north", new Variant(model, 0), "facing=east", new Variant(model, 90),
                "facing=south", new Variant(model, 180), "facing=west", new Variant(model, 270)), model);
    }

    public record Variant(Identifier model, int y) {
        public Variant {
            if (y < 0 || y >= 360 || y % 90 != 0) throw new IllegalArgumentException("Invalid y rotation " + y);
        }
    }

    public void variants(Identifier block, Map<String, Variant> choices, Identifier inventory) {
        if (choices.isEmpty()) throw new IllegalArgumentException("No variants for " + block);
        var variants = new JsonObject();
        choices.forEach((selector, variant) -> {
            output.reference(block, "variants[" + selector + "].model", variant.model(), false);
            var json = new JsonObject();
            json.addProperty("model", variant.model().toString());
            if (variant.y() != 0) json.addProperty("y", variant.y());
            variants.add(selector, json);
        });
        var state = new JsonObject();
        state.add("variants", variants);
        output.write("blockstates", block, state);
        if (inventory != null) output.item(block, inventory);
    }

    public void cubeBottomTop(Identifier model, Identifier bottom, Identifier top, Identifier side) {
        output.model(model, "block/cube_bottom_top", Map.of("bottom", bottom, "top", top, "side", side));
    }
}
