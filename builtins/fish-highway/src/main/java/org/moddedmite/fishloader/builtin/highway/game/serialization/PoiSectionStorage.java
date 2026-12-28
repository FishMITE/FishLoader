package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE;
import net.minecraft.world.entity.ai.village.poi.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;

/** Chunk-owned, evaluated one section at a time. Save tickets in the same revision as the blocks. */
public final class PoiSectionStorage {
    public interface Access {
        PoiSectionStorage highway$poi(boolean create);
    }

    private static final String KEY = "fish:poi";
    private final Map<Integer, PoiSection> sections = new HashMap<>();
    private NBTTagCompound pending = new NBTTagCompound();

    public static PoiSectionStorage of(Chunk chunk) {
        return ((Access)(Object)chunk).highway$poi(true);
    }

    public static void read(Chunk chunk, NBTTagCompound tag) {
        if (tag.getTag(KEY) instanceof NBTTagCompound data) {
            var storage = of(chunk);
            storage.sections.clear();
            storage.pending = (NBTTagCompound)data.copy();
        }
    }

    public static void write(Chunk chunk, NBTTagCompound tag) {
        var storage = ((Access)(Object)chunk).highway$poi(false);
        if (storage == null) return;
        var data = (NBTTagCompound) storage.pending.copy();
        storage.sections.forEach((y, section) -> {
            if (data.hasKey(y.toString()) && !(data.getTag(y.toString()) instanceof NBTTagCompound)) return;
            var entries = data.getCompoundTag(y.toString());
            for (var record : section.pack().records()) {
                var item = new NBTTagCompound();
                item.setString("type", record.type().toString());
                item.setInteger("free_tickets", record.freeTickets());
                entries.setCompoundTag(Short.toString(SectionPos.sectionRelativePos(record.pos())), item);
            }
            if (!entries.hasNoTags()) data.setCompoundTag(y.toString(), entries);
        });
        if (!data.hasNoTags()) tag.setCompoundTag(KEY, data);
    }

    public PoiSection section(Chunk chunk, int y) {
        return sections.computeIfAbsent(y, sy -> {
            var result = new PoiSection(chunk::setChunkModified);
            var sectionKey = sy.toString();
            var saved = pending.getTag(sectionKey);
            if (saved != null && !(saved instanceof NBTTagCompound)) {
                System.getLogger("FishLoader").log(System.Logger.Level.WARNING,
                        "Invalid POI section retained at " + SectionPos.of(chunk.xPosition, sy, chunk.zPosition));
                return result;
            }
            // Keep unreadable slots out of the ticket pool until the block changes.
            var unknown = new NBTTagCompound();
            var valid = new HashMap<String, NBTTagCompound>();
            if (saved instanceof NBTTagCompound entries) for (var raw : entries.getTags()) {
                var tag = (NBTBase)raw;
                if (tag instanceof NBTTagCompound item && item.getTag("type") instanceof NBTTagString
                        && item.getTag("free_tickets") instanceof NBTTagInt) {
                    var id = Identifier.tryParse(item.getString("type"));
                    if (id != null && POINT_OF_INTEREST_TYPE.containsKey(id) && item.getInteger("free_tickets") >= 0) {
                        valid.put(tag.getName(), item);
                        continue;
                    }
                }
                unknown.setTag(tag.getName(), tag.copy());
            }
            if (!unknown.hasNoTags()) System.getLogger("FishLoader").log(System.Logger.Level.WARNING,
                    "Retained invalid or unregistered POIs at " + SectionPos.of(chunk.xPosition, sy, chunk.zPosition));
            int index = ExtendedChunk.index(chunk, sy << 4);
            var arrays = chunk.getBlockStorageArray();
            if (index < 0 || index >= arrays.length) throw new IllegalArgumentException("Section out of range " + y);
            var storage = arrays[index];
            if (storage != null && !storage.isEmpty() && !PoiTypes.isEmpty()) {
                var wide = (WideSection)(Object)storage;
                var section = SectionPos.of(chunk.xPosition, sy, chunk.zPosition);
                for (short i = 0; i < 4096; i++) {
                    int x = SectionPos.sectionRelativeX(i), z = SectionPos.sectionRelativeZ(i), dy = SectionPos.sectionRelativeY(i);
                    if (storage.getExtBlockID(x, dy, z) == 0) continue;
                    var type = PoiTypes.forState(wide.highway$state(x, dy, z));
                    if (type.isEmpty()) continue;
                    var pos = section.relativeToBlockPos(i);
                    String key = Short.toString(i);
                    if (unknown.hasKey(key)) continue;
                    var item = valid.get(key);
                    var prior = item == null ? null : new PoiRecord.Packed(pos,
                            Identifier.parse(item.getString("type")), item.getInteger("free_tickets"));
                    result.restore(pos, type.get(), prior);
                }
            }
            if (unknown.hasNoTags()) pending.removeTag(sy.toString());
            else pending.setCompoundTag(sy.toString(), unknown);
            return result;
        });
    }

    public static void changed(Chunk chunk, int x, int y, int z) {
        var storage = ((Access)(Object)chunk).highway$poi(false);
        if (storage == null) return;
        var section = storage.sections.get(y >> 4);
        var pos = new BlockPos((chunk.xPosition << 4) + x, y, (chunk.zPosition << 4) + z);
        var array = chunk.getBlockStorageArray()[ExtendedChunk.index(chunk, y)];
        var state = array == null ? net.minecraft.world.level.block.state.BlockState.AIR
                : ((WideSection)(Object)array).highway$state(x, y & 15, z);
        var type = PoiTypes.forState(state);
        // Invalidate stale claims even before the first query, including quarantined entries.
        String sy = Integer.toString(y >> 4);
        if (storage.pending.getTag(sy) instanceof NBTTagCompound saved) {
            String key = Short.toString(SectionPos.sectionRelativePos(pos));
            if (section != null || type.isEmpty() || !(saved.getTag(key) instanceof NBTTagCompound item)
                    || !(item.getTag("type") instanceof NBTTagString)
                    || !type.get().unwrapKey().orElseThrow().identifier().toString().equals(item.getString("type")))
                saved.removeTag(key);
            if (saved.hasNoTags()) storage.pending.removeTag(sy);
        } else if (storage.pending.hasKey(sy)) return;
        if (section == null) return;
        if (type.isPresent()) section.add(pos, type.get());
        else section.remove(pos);
    }
}
