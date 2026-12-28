package net.minecraft.world.entity.ai.village.poi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE;

public final class PoiRecord {
    private final BlockPos pos;
    private final Holder<PoiType> type;
    private final Runnable dirty;
    private int free;

    PoiRecord(BlockPos pos, Holder<PoiType> type, int free, Runnable dirty) {
        this.pos = pos;
        this.type = type;
        this.dirty = dirty;
        this.free = Math.clamp(free, 0, type.value().maxTickets());
    }

    public record Packed(BlockPos pos, Identifier type, int freeTickets) {}
    public Packed pack() { return new Packed(pos, POINT_OF_INTEREST_TYPE.getKey(type.value()), free); }
    public BlockPos getPos() { return pos; }
    public Holder<PoiType> getPoiType() { return type; }
    public int getFreeTickets() { return free; }
    public boolean hasSpace() { return free > 0; }
    public boolean isOccupied() { return free < type.value().maxTickets(); }

    boolean acquireTicket() {
        if (!hasSpace()) return false;
        free--;
        dirty.run();
        return true;
    }

    boolean releaseTicket() {
        if (!isOccupied()) return false;
        free++;
        dirty.run();
        return true;
    }
}
