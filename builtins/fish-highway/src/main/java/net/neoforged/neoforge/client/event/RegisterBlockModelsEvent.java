package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import java.util.*;
import java.util.function.*;

public final class RegisterBlockModelsEvent extends Event implements IModBusEvent {

    public void register(Block block) {
        org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings.bindBlock(
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
    }
    public void registerItem(Item item) {
        org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings.bindItem(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item));
    }
}
