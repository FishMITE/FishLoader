package net.minecraft.client.data.models;

import net.minecraft.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.client.data.models.model.*;
import java.util.function.BiConsumer;

public final class ItemModelGenerators {
    private final ModelProvider output;

    public final BiConsumer<Identifier, ModelInstance> modelOutput;

    ItemModelGenerators(ModelProvider output, BiConsumer<Identifier, ModelInstance> modelOutput) {
        this.output = output;
        this.modelOutput = modelOutput;
    }

    public Identifier createFlatItemModel(Item item, ModelTemplate template) {
        return template.create(ModelLocationUtils.getModelLocation(item), TextureMapping.layer0(item), this.modelOutput);
    }

    public void generateFlatItem(Item item, ModelTemplate template) {
        output.item(BuiltInRegistries.ITEM.getKey(item), createFlatItemModel(item, template));
    }

    public Identifier createFlatItemModel(Item item, String suffix, ModelTemplate template) {
        return template.create(
            ModelLocationUtils.getModelLocation(item, suffix), TextureMapping.layer0(TextureMapping.getItemTexture(item, suffix)), this.modelOutput
        );
    }

    public Identifier createFlatItemModel(Item item, Item textureDonor, ModelTemplate template) {
        return template.create(ModelLocationUtils.getModelLocation(item), TextureMapping.layer0(textureDonor), this.modelOutput);
    }
}
