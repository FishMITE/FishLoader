package net.minecraft.client.data.models;

import java.util.Map;
import net.minecraft.resources.Identifier;

public final class ItemModelGenerators {
    private final ModelProvider output;

    ItemModelGenerators(ModelProvider output) { this.output = output; }

    public void generateFlatItem(Identifier item) {
        generateFlatItem(item, item.withPrefix("item/"));
    }

    public void generateFlatItem(Identifier item, Identifier texture) {
        var model = item.withPrefix("item/");
        output.model(model, "item/generated", Map.of("layer0", texture));
        output.item(item, model);
    }

    public void generateHandheldItem(Identifier item, Identifier texture) {
        var model = item.withPrefix("item/");
        output.model(model, "item/handheld", Map.of("layer0", texture));
        output.item(item, model);
    }
}
