package org.moddedmite.fishloader.builtin.highway.game.registry;

import net.minecraft.Block;
import net.minecraft.Item;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

/** Replace mod-supplied legacy constructor IDs with free internal MITE slots. */
public final class LegacyObjectSlots {
    private LegacyObjectSlots() {}

    public static int block(int requested) {
        if (ConstructionContext.isConstructing() || !modCaller(Block.class)) return requested;
        var bindings = LegacyBindings.of(Block.class);
        for (int slot = 1; slot < RuntimeSlots.BLOCK_COUNT && slot < Block.blocksList.length; slot++) {
            if (Block.blocksList[slot] == null && !bindings.unavailable(slot)) {
                bindings.relocateReservation(requested, slot);
                return slot;
            }
        }
        throw new IllegalStateException("No free MITE block slot for legacy constructor");
    }

    /** MITE Item constructors add 256 to the supplied value. */
    public static int item(int requested) {
        if (ConstructionContext.isConstructing()) return ConstructionContext.formArgument(requested);
        if (!modCaller(Item.class)) return requested;
        var bindings = LegacyBindings.of(Item.class);
        for (int slot = RuntimeSlots.BLOCK_COUNT; slot < RuntimeSlots.ITEM_COUNT && slot < Item.itemsList.length; slot++) {
            if (Item.itemsList[slot] == null && !bindings.unavailable(slot)) {
                bindings.relocateReservation(requested + RuntimeSlots.ITEM_OFFSET, slot);
                return slot - RuntimeSlots.ITEM_OFFSET;
            }
        }
        throw new IllegalStateException("No free MITE item slot for legacy constructor");
    }

    private static boolean modCaller(Class<?> base) {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> {
            var iterator = frames.iterator();
            while (iterator.hasNext()) {
                var frame = iterator.next();
                Class<?> type = frame.getDeclaringClass();
                if (type == base && frame.getMethodName().equals("<clinit>")) return false;
                if (type == LegacyObjectSlots.class || type == ConstructionContext.class || type == base
                        || type.getName().startsWith("org.moddedmite.fishloader.builtin.highway.game.mixin.")) continue;
                var mod = FishLoader.getModIdForClass(type);
                if (mod.isEmpty()) return false;
                return !java.util.Set.of("minecraft", "mite", "fish-mite", "fish-highway", "fish-legacy")
                        .contains(mod.get());
            }
            return false;
        });
    }
}
