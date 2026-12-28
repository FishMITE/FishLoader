package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.*;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.entity.LivingAttributes;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class EntityAttributeModificationEvent extends Event implements IModBusEvent {
    private final LivingAttributes data;
    public EntityAttributeModificationEvent(LivingAttributes data) { this.data = data; }
    public List<EntityType<?>> getTypes() { return data.types(); }
    public boolean has(EntityType<?> type, Holder<Attribute> key) { return data.has(type, key.value()); }
    public void add(EntityType<?> type, Holder<Attribute> key) { add(type, key, key.value().getDefaultValue()); }
    public void add(EntityType<?> type, Holder<Attribute> key, double value) { data.add(type, key.value(), value); }
}
