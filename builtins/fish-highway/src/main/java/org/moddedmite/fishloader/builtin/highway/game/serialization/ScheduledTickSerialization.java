package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;

import java.util.List;

/** R196 schedules each tick immediately. Resolve the whole list before handing it to that loop. */
public final class ScheduledTickSerialization {
    private static final List<String> INTEGER_FIELDS = List.of("x", "y", "z", "t", "p");

    private ScheduledTickSerialization() {}

    public static NBTTagList read(NBTTagCompound level) {
        if (!(level.getTag("TileTicks") instanceof NBTTagList ticks)) {
            throw new RegistrySerializationException("Expected a TileTicks list");
        }
        var runtime = new NBTTagList("TileTicks");
        for (int i = 0; i < ticks.tagCount(); i++) {
            if (!(ticks.tagAt(i) instanceof NBTTagCompound tick)) {
                throw new RegistrySerializationException("Expected a compound at TileTicks[" + i + "]");
            }
            for (String field : INTEGER_FIELDS) {
                if (!(tick.getTag(field) instanceof NBTTagInt)) {
                    throw new RegistrySerializationException("Expected an integer at TileTicks[" + i + "]." + field);
                }
            }
            int slot;
            try {
                slot = BlockSerialization.readId(tick, "i");
            } catch (RegistrySerializationException failure) {
                String location = "TileTicks[" + i + "] at (" + tick.getInteger("x") + ", "
                        + tick.getInteger("y") + ", " + tick.getInteger("z") + "): ";
                if (failure instanceof MissingRegistryEntryException) {
                    throw new MissingRegistryEntryException(location + failure.getMessage(), failure);
                }
                throw new RegistrySerializationException(location + failure.getMessage(), failure);
            }
            var entry = (NBTTagCompound) tick.copy();
            entry.setInteger("i", slot);
            runtime.appendTag(entry);
        }
        return runtime;
    }
}
