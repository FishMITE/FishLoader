package net.xiaoyu233.fml.reload.utils.id;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntitySlots;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Deprecated(since = "4.2.0", forRemoval = false)
public class IdAllocator {
    private static final String GLOBAL_FILE = FishLoader.CONFIG_DIR + "/id/!ranges.cfg";
    private static final String MOD_DIR = FishLoader.CONFIG_DIR + "/id/";
    private static final ReentrantReadWriteLock LOCK = new ReentrantReadWriteLock();
    private static final Map<String, Map<IdType, ModRange>> GLOBAL_RANGES = new ConcurrentHashMap<>();
    private final String modId;
    private final Map<IdType, ModRange> ranges = new EnumMap<>(IdType.class);
    private final Map<IdType, Map<String, Integer>> idMaps = new EnumMap<>(IdType.class);
    
    public IdAllocator(String modId) {
        this.modId = modId.toLowerCase(Locale.ROOT);
        LOCK.writeLock().lock();
        try {
            loadGlobal();
            loadModConfig();
        } finally {
            LOCK.writeLock().unlock();
        }
    }

    private static void loadGlobal() {
        File f = new File(GLOBAL_FILE);
        if (!f.exists()) return;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.contains("=") || !line.contains(":")) continue;
                String[] p = line.split(":");
                String modId = p[0];
                String[] rest = p[1].split("=");
                IdType type = IdType.valueOf(rest[0]);
                String[] nums = rest[1].split(",");
                int start = Integer.parseInt(nums[0]);
                int count = Integer.parseInt(nums[1]);
                if (start < type.initial || count <= 0 || (long) start + count - 1 > type.maxRaw()) {
                    // Old item ranges could extend past the constructor limit. Keep individual saved IDs.
                    FishLoader.LOGGER.warn("Ignoring out-of-bounds legacy range {}", line);
                    continue;
                }
                ModRange range = new ModRange(modId, type, start, count);
                GLOBAL_RANGES.computeIfAbsent(modId, s -> new EnumMap<>(IdType.class)).put(type, range);
                for (int i = 0; i < count; i++) {
                    IdStorage.RESERVED.get(type).add(start + i);
                }
            }
        } catch (Exception e) {
            FishLoader.LOGGER.error("Failed to load !ranges.cfg", e);
        }
    }

    private static void saveGlobal() {
        try {
            File f = new File(GLOBAL_FILE);
            if (!f.exists()) f.getParentFile().mkdirs();
            try (PrintWriter w = new PrintWriter(f, StandardCharsets.UTF_8)) {
                for (var e : GLOBAL_RANGES.entrySet()) {
                    for (var r : e.getValue().values()) {
                        w.println(r);
                    }
                }
            }
        } catch (Exception e) {
            FishLoader.LOGGER.error("Failed to save !ranges.cfg", e);
        }
    }

    public IdAllocator setCount(IdType type, int count) {
        LOCK.writeLock().lock();
        try {
            var modRanges = GLOBAL_RANGES.computeIfAbsent(modId, s -> new EnumMap<>(IdType.class));
            ModRange existing = modRanges.get(type);
            if (existing != null && existing.count() == count) {
                ranges.put(type, existing);
                return this;
            }
            var reserved = IdStorage.RESERVED.get(type);
            if (existing != null) {
                for (int i = 0; i < existing.count(); i++) reserved.remove(existing.initial() + i);
            }
            try {
                ModRange range = IdRangeAllocator.createRange(modId, type, count);
                if (range == null) {
                    ranges.remove(type);
                    modRanges.remove(type);
                    return this;
                }
                ranges.put(type, range);
                modRanges.put(type, range);
            } catch (RuntimeException failure) {
                if (existing != null) {
                    for (int i = 0; i < existing.count(); i++) reserved.add(existing.initial() + i);
                }
                throw failure;
            }
        } finally {
            LOCK.writeLock().unlock();
        }
        return this;
    }

    public int getId(IdType type, String name) {
        LOCK.writeLock().lock();
        try {
            var map = idMaps.computeIfAbsent(type, s -> new ConcurrentHashMap<>());
            Integer existing = map.get(name);
            if (existing != null) return allocated(type, name, existing);
            if (type == IdType.ENTITY) RegistryBootstrap.checkWritable();
            ModRange range = ranges.get(type);
            if (range == null) throw new IllegalStateException("Type not enabled: " + type);
            int id = nextFree(type, range);
            IdStorage.USED.get(type).add(id);
            map.put(name, id);
            saveAll();
            return allocated(type, name, id);
        } finally {
            LOCK.writeLock().unlock();
        }
    }

    /** @deprecated Use Highway.registerBlock with a namespaced Identifier. */
    @Deprecated(since = "4.1.1", forRemoval = false)
    public int getBlockId(String name) {
        return getId(IdType.BLOCK, name);
    }

    /** @deprecated Use Highway.registerItem with a namespaced Identifier. */
    @Deprecated(since = "4.1.1", forRemoval = false)
    public int getItemId(String name) {
        return getId(IdType.ITEM, name);
    }

    private int nextFree(IdType type, ModRange range) {
        Set<Integer> used = IdStorage.USED.get(type);
        for (int i = 0; i < range.count(); i++) {
            int id = range.initial() + i;
            if (!used.contains(id) && !alreadyBound(type, id)) {
                return id;
            }
        }
        throw new RuntimeException("ID exhausted: " + type);
    }

    private static boolean alreadyBound(IdType type, int raw) {
        if (type == IdType.ENTITY) return EntitySlots.occupied(raw);
        if (type == IdType.BLOCK) {
            return LegacyBindings.of(Block.class).unavailable(raw) || LegacyBindings.of(Item.class).unavailable(raw);
        }
        if (type == IdType.ITEM) {
            var items = LegacyBindings.of(Item.class);
            int id = raw + RuntimeSlots.ITEM_OFFSET;
            return items.unavailable(id) || items.unavailable(id + RuntimeSlots.ITEM_OFFSET);
        }
        return false;
    }

    private int allocated(IdType type, String name, int raw) {
        if (type != IdType.BLOCK && type != IdType.ITEM) return raw;
        Identifier key = modId.isEmpty() || name.isEmpty() ? null : Identifier.tryBuild(modId, name);
        if (type == IdType.BLOCK) {
            LegacyBindings.of(Block.class).reserve(raw, key, -1);
            return raw;
        }
        // Old mods pass either the result or the result minus 256 to the numeric Item constructor.
        int id = raw + RuntimeSlots.ITEM_OFFSET;
        int direct = id + RuntimeSlots.ITEM_OFFSET;
        var items = LegacyBindings.of(Item.class);
        items.reserve(id, key, direct);
        items.reserve(direct, key, id);
        return id;
    }
    
    private void saveAll() {
        saveGlobal();
        saveMod();
    }
    
    private void saveMod() {
	    File f = null;
	    try {
		    f = new File(MOD_DIR, modId + ".cfg");
		    if (!f.exists()) f.getParentFile().mkdirs();
		    try (PrintWriter w = new PrintWriter(f, StandardCharsets.UTF_8)) {
			    for (var entry : idMaps.entrySet()) {
				    IdType type = entry.getKey();
				    w.println("[" + type.name().toLowerCase() + "]");
				    List<Map.Entry<String, Integer>> sortedEntries = new ArrayList<>(entry.getValue().entrySet());
				    sortedEntries.sort(Map.Entry.comparingByValue());
				    for (var kv : sortedEntries) {
					    int out = (type == IdType.ITEM) ? kv.getValue() + RuntimeSlots.ITEM_OFFSET : kv.getValue();
					    w.println(kv.getKey() + "=" + out);
				    }
			    }
		    }
	    } catch (Exception e) {
		    FishLoader.LOGGER.error("Failed to save {}", f, e);
	    }
    }
    
    private void loadModConfig() {
        File f = new File(MOD_DIR, modId + ".cfg");
        if (!f.exists()) return;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            IdType current = null;
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("[") && line.endsWith("]")) {
                    current = IdType.valueOf(line.substring(1, line.length() - 1).toUpperCase());
                    continue;
                }
                if (current == null || !line.contains("=")) continue;
                String[] p = line.split("=");
                int id = Integer.parseInt(p[1].trim());
                int raw = (current == IdType.ITEM) ? id - RuntimeSlots.ITEM_OFFSET : id;
                idMaps.computeIfAbsent(current, t -> new ConcurrentHashMap<>()).put(p[0], raw);
                IdStorage.USED.get(current).add(raw);
                // Reserve configured slots before the mod asks for them. A config alone cannot name a live object.
                if (current == IdType.BLOCK) LegacyBindings.of(Block.class).reserveSlot(id);
                if (current == IdType.ITEM) {
                    LegacyBindings.of(Item.class).reserveSlot(id);
                    LegacyBindings.of(Item.class).reserveSlot(id + RuntimeSlots.ITEM_OFFSET);
                }
            }
        } catch (Exception e) {
            FishLoader.LOGGER.error("Failed to load {}", f, e);
        }
    }
}
