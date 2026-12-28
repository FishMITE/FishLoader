package net.minecraft.world.entity.ai.village.poi;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.*;
import static net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE;

public final class PoiSection {
    private final Map<Short, PoiRecord> records = new TreeMap<>();
    private final Map<Holder<PoiType>, Set<PoiRecord>> byType = new LinkedHashMap<>();
    private final Runnable dirty;

    public PoiSection(Runnable dirty) { this.dirty = dirty; }

    public record Packed(boolean isValid, List<PoiRecord.Packed> records) {}
    public Packed pack() { return new Packed(true, records.values().stream().map(PoiRecord::pack).toList()); }

    public PoiRecord get(BlockPos pos) { return records.get(SectionPos.sectionRelativePos(pos)); }
    public int getFreeTickets(BlockPos pos) { return get(pos) == null ? 0 : get(pos).getFreeTickets(); }
    public Optional<Holder<PoiType>> getType(BlockPos pos) {
        return Optional.ofNullable(get(pos)).map(PoiRecord::getPoiType);
    }

    public Stream<PoiRecord> getRecords(Predicate<Holder<PoiType>> filter, PoiManager.Occupancy occupancy) {
        return byType.entrySet().stream().filter(e -> filter.test(e.getKey()))
                .flatMap(e -> e.getValue().stream()).filter(occupancy.getTest());
    }

    public void restore(BlockPos pos, Holder<PoiType> type, PoiRecord.Packed saved) {
        int free = type.value().maxTickets();
        if (saved != null && pos.equals(saved.pos()) && saved.type().equals(POINT_OF_INTEREST_TYPE.getKey(type.value())))
            free = saved.freeTickets();
        if (get(pos) != null) throw new IllegalStateException("Duplicate POI at " + pos);
        var record = new PoiRecord(pos, type, free, dirty);
        records.put(SectionPos.sectionRelativePos(pos), record);
        byType.computeIfAbsent(type, ignored -> new LinkedHashSet<>()).add(record);
    }

    public PoiRecord add(BlockPos pos, Holder<PoiType> type) {
        var old = get(pos);
        if (old != null && old.getPoiType().equals(type)) return old;
        remove(pos);
        restore(pos, type, null);
        dirty.run();
        return get(pos);
    }

    public void remove(BlockPos pos) {
        var record = records.remove(SectionPos.sectionRelativePos(pos));
        if (record == null) return;
        var group = byType.get(record.getPoiType());
        group.remove(record);
        if (group.isEmpty()) byType.remove(record.getPoiType());
        dirty.run();
    }

    public boolean release(BlockPos pos) {
        if (get(pos) == null) throw new IllegalStateException("POI never registered at " + pos);
        return get(pos).releaseTicket();
    }
}
