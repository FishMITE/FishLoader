package net.neoforged.neoforge.event;

import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.*;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class RegisterRecipePropertiesEvent extends Event implements IModBusEvent {
    private final BiConsumer<ResourceKey<RecipePropertySet>, RecipeManager.IngredientExtractor> registrar;

    public RegisterRecipePropertiesEvent(BiConsumer<ResourceKey<RecipePropertySet>, RecipeManager.IngredientExtractor> registrar) {
        this.registrar = registrar;
    }

    public void register(ResourceKey<RecipePropertySet> key, RecipeManager.IngredientExtractor extractor) {
        registrar.accept(key, extractor);
    }
}
