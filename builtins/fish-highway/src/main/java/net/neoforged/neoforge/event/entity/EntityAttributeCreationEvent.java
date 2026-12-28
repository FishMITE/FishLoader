package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.entity.LivingAttributes;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class EntityAttributeCreationEvent extends Event implements IModBusEvent {
    private final LivingAttributes data;
    public EntityAttributeCreationEvent(LivingAttributes data) { this.data = data; }
    public void put(EntityType<?> type, AttributeSupplier supplier) { data.put(type, supplier); }
}
