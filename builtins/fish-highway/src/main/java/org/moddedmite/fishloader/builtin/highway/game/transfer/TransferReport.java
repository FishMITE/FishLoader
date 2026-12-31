package org.moddedmite.fishloader.builtin.highway.game.transfer;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.CapabilityDiagnostics;

/** Query current views without calling insert/extract or traversing nested inventories. */
final class TransferReport {
    static final Set<String> IDS = Set.of("neoforge:item_handler", "neoforge:item_handler_automation",
            "neoforge:fluid_handler", "neoforge:energy_handler");

    static List<String> inspect(Object target) {
        var rows = new ArrayList<String>();
        if (target instanceof ItemStack stack && stack.stackSize > 0) {
            var access = ItemAccess.forStack(stack.copy());
            add(rows, "hand", access.getCapability(Capabilities.Item.ITEM),
                    access.getCapability(Capabilities.Fluid.ITEM), access.getCapability(Capabilities.Energy.ITEM));
        } else if (target instanceof Entity entity) {
            add(rows, "entity", Capabilities.Item.ENTITY.getCapability(entity, null),
                    Capabilities.Fluid.ENTITY.getCapability(entity, null), Capabilities.Energy.ENTITY.getCapability(entity, null));
            for (var side : Direction.values())
                add(rows, "automation " + side, Capabilities.Item.ENTITY_AUTOMATION.getCapability(entity, side),
                        Capabilities.Fluid.ENTITY.getCapability(entity, side), Capabilities.Energy.ENTITY.getCapability(entity, side));
        } else if (target instanceof CapabilityDiagnostics.Position block) {
            var world = (World) block.world();
            var pos = new BlockPos(block.x(), block.y(), block.z());
            for (var side : Direction.values())
                add(rows, side.name(), Capabilities.Item.BLOCK.getCapability(world, pos, null, null, side),
                        Capabilities.Fluid.BLOCK.getCapability(world, pos, null, null, side),
                        Capabilities.Energy.BLOCK.getCapability(world, pos, null, null, side));
        } else throw new IllegalArgumentException("Expected a loaded block, entity or held item");
        return rows.isEmpty() ? List.of("No transfer handlers") : rows;
    }

    private static void add(List<String> rows, String label, ResourceHandler<?> items,
                            ResourceHandler<?> fluids, EnergyHandler energy) {
        if (items == null && fluids == null && energy == null) return;
        rows.add(label + (items == null ? "" : " items=" + amounts(items))
                + (fluids == null ? "" : " fluid=" + amounts(fluids) + " mB")
                + (energy == null ? "" : " energy=" + energy.getAmountAsLong() + "/" + energy.getCapacityAsLong() + " FE"));
    }

    private static <R extends Resource> String amounts(ResourceHandler<R> handler) {
        int size = handler.size();
        var totals = new StringJoiner(", ", size + " slots [", "]");
        for (int i = 0; i < Math.min(12, size); i++)
            totals.add(handler.getAmountAsLong(i) + "/" + handler.getCapacityAsLong(i, handler.getResource(i)));
        if (size > 12) totals.add("...");
        return totals.toString();
    }
}
