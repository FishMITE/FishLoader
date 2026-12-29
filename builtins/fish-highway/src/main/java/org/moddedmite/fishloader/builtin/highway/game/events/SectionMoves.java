package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.Entity;
import net.minecraft.core.SectionPos;
import net.neoforged.neoforge.event.entity.EntityEvent;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class SectionMoves {
    private SectionMoves() {}

    public static SectionPos current(Entity entity) {
        var chunk = entity.getChunkAddedTo();
        if (chunk == null) return null;
        int y = entity.chunk_added_to_section_index;
        var layout = ExtendedChunk.layout(chunk.worldObj);
        if (layout != null) y = layout.physical().getSectionYFromSectionIndex(y);
        return SectionPos.of(chunk.xPosition, y, chunk.zPosition);
    }

    public static void moved(Entity entity, SectionPos previous) {
        if (previous == null) return;
        var next = current(entity);
        if (next != null && !previous.equals(next))
            EVENT_BUS.post(new EntityEvent.EnteringSection(entity, previous.asLong(), next.asLong()));
    }
}
