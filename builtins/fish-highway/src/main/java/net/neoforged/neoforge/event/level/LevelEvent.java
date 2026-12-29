package net.neoforged.neoforge.event.level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.*;

public abstract class LevelEvent extends Event {
    private final World level;
    protected LevelEvent(World level) { this.level = level; }
    public World getLevel() { return level; }

    public static final class Load extends LevelEvent {
        public Load(World level) { super(level); }
    }

    public static final class Save extends LevelEvent {
        public Save(World level) { super(level); }
    }

    public static final class Unload extends LevelEvent {
        public Unload(World level) { super(level); }
    }

    public static final class CreateSpawnPosition extends LevelEvent implements ICancellableEvent {
        private final WorldInfo settings;
        public CreateSpawnPosition(WorldServer level, WorldInfo settings) {
            super(level);
            this.settings = settings;
        }
        public WorldInfo getSettings() { return settings; }
    }

    public static final class PotentialSpawns extends LevelEvent implements ICancellableEvent {
        private final EnumCreatureType category;
        private final BlockPos pos;
        private final List<SpawnListEntry> entries;

        public PotentialSpawns(World level, EnumCreatureType category, BlockPos pos, List<SpawnListEntry> entries) {
            super(level);
            this.category = category;
            this.pos = pos;
            this.entries = new ArrayList<>(entries);
        }

        public EnumCreatureType getMobCategory() { return category; }
        public BlockPos getPos() { return pos; }
        public List<SpawnListEntry> getSpawnerDataList() { return Collections.unmodifiableList(entries); }
        public void addSpawnerData(SpawnListEntry entry) { entries.add(Objects.requireNonNull(entry)); }
        public void removeSpawnerData(SpawnListEntry entry) { entries.remove(entry); }
    }
}
