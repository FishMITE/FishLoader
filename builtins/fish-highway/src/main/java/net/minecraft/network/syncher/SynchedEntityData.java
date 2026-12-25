package net.minecraft.network.syncher;

import net.minecraft.DataWatcher;
import net.minecraft.Entity;
import net.minecraft.WatchableObject;
import net.minecraft.ItemStack;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.DataWatcherAccessor;

import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SynchedEntityData {
    private static final class Layout {
        final List<EntityDataAccessor<?>> keys = new ArrayList<>();
        boolean sealed;

        synchronized List<EntityDataAccessor<?>> seal() {
            sealed = true;
            return keys;
        }

        synchronized <T> EntityDataAccessor<T> add(EntityDataSerializer<T> serializer) {
            if (sealed) throw new IllegalStateException("Declare entity data before constructing entities or subclasses");
            var key = new EntityDataAccessor<>(keys.size(), Objects.requireNonNull(serializer));
            keys.add(key);
            return key;
        }
    }

    private static final ClassValue<Layout> LAYOUTS = new ClassValue<>() {
        @Override protected Layout computeValue(Class<?> owner) {
            var layout = new Layout();
            if (owner != Entity.class) layout.keys.addAll(get(owner.getSuperclass()).seal());
            return layout;
        }
    };

    public static <T> EntityDataAccessor<T> defineId(Class<? extends Entity> owner, EntityDataSerializer<T> serializer) {
        return LAYOUTS.get(owner).add(serializer);
    }

    /** Initialize static accessors without constructing an entity or requiring a World. */
    public static String networkLayout(Class<? extends Entity> owner) {
        try {
            Class.forName(owner.getName(), true, owner.getClassLoader());
            var keys = LAYOUTS.get(owner).seal();
            if (keys.isEmpty()) return "";
            var names = new IdentityHashMap<EntityDataAccessor<?>, String>();
            for (Class<?> c = owner; c != Entity.class; c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if (field.getType() != EntityDataAccessor.class || !Modifier.isStatic(field.getModifiers())) continue;
                    field.setAccessible(true);
                    var key = (EntityDataAccessor<?>) field.get(null);
                    if (key != null) names.merge(key, field.getName(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
                }
            }
            var layout = new StringBuilder();
            for (var key : keys) {
                layout.append('/').append(key.id()).append(':').append(names.getOrDefault(key, ""))
                        .append(':').append(key.serializer().name);
            }
            return layout.toString();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot inspect entity data for " + owner.getName(), error);
        }
    }

    private static final int[] EMPTY = new int[0];
    private final DataWatcher watcher;
    private final List<EntityDataAccessor<?>> keys;
    private final int[] slots;
    private int blockStateSlots;

    private SynchedEntityData(Entity entity, List<EntityDataAccessor<?>> keys) {
        watcher = entity.getDataWatcher();
        this.keys = keys;
        slots = keys.isEmpty() ? EMPTY : new int[keys.size()];
        if (slots.length == 0) return;
        int used = 0;
        for (Object value : watcher.getAllWatched()) used |= 1 << ((WatchableObject) value).getDataValueId();
        for (int i = 0; i < slots.length; i++) {
            // Type 3 and index 31 would encode the stream terminator 0x7f.
            int free = ~used;
            if (keys.get(i).serializer() == EntityDataSerializers.FLOAT) free &= Integer.MAX_VALUE;
            if (free == 0) throw new IllegalStateException("No metadata slot for " + entity.getClass().getName() + " #" + i);
            slots[i] = Integer.numberOfTrailingZeros(free);
            used |= 1 << slots[i];
            if (keys.get(i).serializer() == EntityDataSerializers.BLOCK_STATE) blockStateSlots |= 1 << slots[i];
        }
    }

    public boolean isBlockStateSlot(int slot) {
        return slot >= 0 && slot < 32 && (blockStateSlots & (1 << slot)) != 0;
    }

    private int slot(EntityDataAccessor<?> key) {
        if (key.id() >= keys.size() || keys.get(key.id()) != key) {
            throw new IllegalArgumentException("Foreign entity data accessor #" + key.id());
        }
        return slots[key.id()];
    }

    public <T> T get(EntityDataAccessor<T> key) {
        return key.serializer().read(watcher, slot(key));
    }

    public <T> void set(EntityDataAccessor<T> key, T value) {
        int slot = slot(key);
        Object encoded = key.serializer().encode(value);
        if (key.serializer() == EntityDataSerializers.ITEM_STACK) {
            if (ItemStack.areItemStacksEqual(watcher.getWatchableObjectItemStack(slot), (ItemStack) encoded)) return;
            // R196 updateObject invokes equals on the new value, which cannot be null.
            if (encoded == null) {
                ((DataWatcherAccessor) watcher).highway$getWatchedObject(slot).setObject(null);
                watcher.setObjectWatched(slot);
                return;
            }
        }
        watcher.updateObject(slot, encoded);
    }

    public boolean isDirty() { return watcher.hasChanges(); }

    public static final class Builder {
        private final SynchedEntityData data;
        private int defined;

        public Builder(Entity entity) {
            var keys = LAYOUTS.get(entity.getClass()).seal();
            data = new SynchedEntityData(entity, keys);
        }

        public <T> Builder define(EntityDataAccessor<T> key, T initial) {
            int slot = data.slot(key);
            if ((defined & (1 << slot)) != 0) throw new IllegalStateException("Duplicate entity data #" + key.id());
            Object encoded = key.serializer().encode(initial);
            if (encoded == null) data.watcher.addObjectByDataType(slot, 5); // R196 ItemStack
            else data.watcher.addObject(slot, encoded);
            defined |= 1 << slot;
            return this;
        }

        public SynchedEntityData build() {
            if (Integer.bitCount(defined) != data.keys.size()) {
                throw new IllegalStateException("Missing entity data defaults. Check super.defineSynchedData(builder)");
            }
            return data;
        }
    }
}
