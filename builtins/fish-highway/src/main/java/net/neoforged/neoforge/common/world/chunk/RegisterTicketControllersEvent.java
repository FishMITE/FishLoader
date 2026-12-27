package net.neoforged.neoforge.common.world.chunk;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public final class RegisterTicketControllersEvent extends net.neoforged.bus.api.Event implements net.neoforged.fml.event.IModBusEvent {
    private final Map<Identifier, TicketController> registry;
    RegisterTicketControllersEvent(Map<Identifier, TicketController> registry) { this.registry = registry; }
    public void register(TicketController controller) {
        if (registry.putIfAbsent(controller.id(), controller) != null)
            throw new IllegalArgumentException("Duplicate ticket controller " + controller.id());
    }
}
