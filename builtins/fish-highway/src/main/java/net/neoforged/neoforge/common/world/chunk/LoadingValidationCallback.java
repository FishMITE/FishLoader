package net.neoforged.neoforge.common.world.chunk;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface LoadingValidationCallback {
    void validateTickets(WorldServer level, TicketHelper helper);
}
