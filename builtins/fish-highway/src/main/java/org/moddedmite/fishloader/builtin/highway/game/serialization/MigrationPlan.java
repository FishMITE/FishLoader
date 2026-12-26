package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static net.minecraft.core.registries.BuiltInRegistries.*;

/** A single explicit transition between mod releases. No aliases are installed in live registries. */
public final class MigrationPlan {
    private record Key(Registry<?> table, String name) {}
    private record Field(String block, String property) {}
    private record Value(Field field, String value) {}
    private final Map<Key, String> names = new HashMap<>();
    private final Map<Field, String> fields = new HashMap<>();
    private final Map<Value, String> values = new HashMap<>();
    private final Map<Field, String> defaults = new HashMap<>();
    final String version;

    public MigrationPlan(String version) {
        this.version = RegistrySerialization.parse(version).toString();
    }

    private static <K> void put(Map<K, String> map, K key, String target) {
        if (target == null || target.isEmpty() || map.putIfAbsent(key, target) != null)
            throw new IllegalArgumentException("Empty or duplicate migration for " + key);
    }

    public MigrationPlan rename(Registry<?> table, String oldName, String newName) {
        if (!List.of(BLOCK, ITEM, ENTITY_TYPE, BLOCK_ENTITY_TYPE).contains(table)
                || oldName.equals(newName) || oldName.equals(BlockSerialization.AIR) || newName.equals(BlockSerialization.AIR))
            throw new IllegalArgumentException("Unsupported migration " + oldName);
        RegistrySerialization.parse(oldName);
        RegistrySerialization.parse(newName);
        put(names, new Key(table, oldName), newName);
        return this;
    }

    public MigrationPlan property(String block, String oldName, String newName) {
        put(fields, new Field(block, oldName), newName);
        return this;
    }

    public MigrationPlan value(String block, String property, String oldValue, String newValue) {
        put(values, new Value(new Field(block, property), oldValue), newValue);
        return this;
    }

    public MigrationPlan added(String block, String property, String initial) {
        put(defaults, new Field(block, property), initial);
        return this;
    }

    String name(Registry<?> table, String key) {
        return names.getOrDefault(new Key(table, key), key);
    }

    private Property<?> target(Field source, String property) {
        var block = RegistrySerialization.resolve(BLOCK, name(BLOCK, source.block));
        var definition = StateDefinition.forBlock(block);
        if (definition != null) for (var entry : definition.getProperties())
            if (entry.getName().equals(property)) return entry;
        throw new IllegalArgumentException("Unknown target property " + source.block + "." + property);
    }

    void validate(RegistrySnapshot saved) {
        var tables = Map.<Registry<?>, List<String>>of(BLOCK, saved.blocks(), ITEM, saved.items(),
                ENTITY_TYPE, saved.entities(), BLOCK_ENTITY_TYPE, saved.blockEntities());
        if (names.isEmpty() && fields.isEmpty() && values.isEmpty() && defaults.isEmpty())
            throw new IllegalArgumentException("Empty migration " + version);
        var covered = new HashMap<String, HashSet<String>>();
        var targets = new HashSet<Key>();
        names.forEach((key, next) -> {
            var target = new Key(key.table, next);
            if (names.containsKey(target) || !targets.add(target) || tables.get(key.table).contains(next))
                throw new IllegalArgumentException("Conflicting or chained migration " + key.name + " -> " + next);
            if (!tables.get(key.table).contains(key.name)) throw new IllegalArgumentException("Absent source " + key.name);
            RegistrySerialization.resolve(key.table, next);
            covered.computeIfAbsent(key.table.key().identifier().toString(), ignored -> new HashSet<>()).add(key.name);
        });
        for (var group : saved.missingFrom(RegistrySnapshot.capture())) {
            var mapped = covered.get(group.registry());
            for (var key : group.keys()) {
                if (mapped == null || !mapped.contains(key))
                    throw new MissingRegistryEntryException("No migration for " + group.registry() + " " + key);
            }
        }
        var destinations = new HashSet<Field>();
        fields.forEach((f, next) -> {
            checkSource(saved, f);
            if (fields.containsKey(new Field(f.block, next)) || !destinations.add(new Field(f.block, next)))
                throw new IllegalArgumentException("Conflicting property " + next);
            target(f, next);
        });
        var valueTargets = new HashSet<Value>();
        values.forEach((v, next) -> {
            checkSource(saved, v.field);
            if (!valueTargets.add(new Value(v.field, next)) || values.containsKey(new Value(v.field, next))
                    || target(v.field, fields.getOrDefault(v.field, v.field.property)).getValue(next).isEmpty())
                throw new IllegalArgumentException("Invalid value migration " + v);
        });
        defaults.forEach((f, initial) -> {
            checkSource(saved, f);
            if (destinations.contains(f) || target(f, f.property).getValue(initial).isEmpty())
                throw new IllegalArgumentException("Invalid default " + f);
        });
    }

    private static void checkSource(RegistrySnapshot saved, Field field) {
        if (!saved.blocks().contains(field.block) || !field.property.matches("[a-z0-9_]+"))
            throw new IllegalArgumentException("Invalid source " + field);
    }

    StoredState state(StoredState old) {
        var result = transform(old, null);
        result.resolve();
        return result;
    }

    StoredState transform(StoredState old, java.util.Set<String> itemFields) {
        var properties = new TreeMap<String, String>();
        old.properties().forEach((key, raw) -> {
            var field = new Field(old.name(), key);
            put(properties, fields.getOrDefault(field, key), values.getOrDefault(new Value(field, raw), raw));
        });
        defaults.forEach((field, initial) -> {
            if (field.block.equals(old.name()) && (itemFields == null || itemFields.contains(field.property)))
                put(properties, field.property, initial);
        });
        if (old.meta() >= 0 && !properties.isEmpty()) throw new IllegalArgumentException("Cannot infer properties from raw Meta");
        return new StoredState(name(BLOCK, old.name()), old.meta(), properties);
    }
}
