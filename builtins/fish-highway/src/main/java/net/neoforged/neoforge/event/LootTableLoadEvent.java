package net.neoforged.neoforge.event;

import java.util.Objects;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

public final class LootTableLoadEvent extends Event implements ICancellableEvent {
    private final Identifier name;
    private LootTable table;

    public LootTableLoadEvent(Identifier name, LootTable table) {
        this.name = Objects.requireNonNull(name);
        this.table = Objects.requireNonNull(table);
    }

    public Identifier getName() { return name; }
    public LootTable getTable() { return table; }
    public void setTable(LootTable table) { this.table = Objects.requireNonNull(table); }
}
