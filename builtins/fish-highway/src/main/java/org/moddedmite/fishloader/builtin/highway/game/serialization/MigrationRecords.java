package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import net.minecraft.core.Registry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Converts only known R196 record fields. Arbitrary mod compounds are opaque. */
final class MigrationRecords {
    private final MigrationPlan plan;
    long changes;

    MigrationRecords(MigrationPlan plan) { this.plan = plan; }

    private static List<NBTTagCompound> list(NBTTagCompound parent, String key) {
        if (!parent.hasKey(key)) return List.of();
        if (!(parent.getTag(key) instanceof NBTTagList tags)) throw new RegistrySerializationException("Expected list " + key);
        var result = new ArrayList<NBTTagCompound>();
        for (int i = 0; i < tags.tagCount(); i++) {
            if (!(tags.tagAt(i) instanceof NBTTagCompound tag))
                throw new RegistrySerializationException("Expected compound at " + key + "[" + i + "]");
            result.add(tag);
        }
        return result;
    }

    private String rename(Registry<?> table, String old) {
        String next = plan.name(table, old);
        if (!next.equals(old)) changes++;
        return next;
    }

    private void field(NBTTagCompound tag, String key, Registry<?> table) {
        if (tag.getTag(key) instanceof NBTTagString raw) {
            String next = rename(table, raw.data);
            if (!next.equals(raw.data)) tag.setString(key, next);
        }
    }

    private void stack(NBTTagCompound tag) {
        if (tag.hasNoTags()) return;
        String originalId = tag.getString("id");
        field(tag, "id", ITEM);
        var item = Item.itemsList[ItemStackSerialization.readId(tag)];
        if (tag.getTag("components") instanceof NBTTagCompound patch && patch.hasKey("minecraft:block_state"))
            carriedState(originalId, item, patch, "minecraft:block_state");
        if (tag.getTag("tag") instanceof NBTTagCompound root && root.hasKey(BlockItemState.TAG))
            carriedState(originalId, item, root, BlockItemState.TAG);
        if (item instanceof ItemMonsterPlacer) {
            field(tag, "subtype", ENTITY_TYPE);
            SpawnSerialization.entitySlot(tag.getString("subtype"));
        }
    }

    private void carriedState(String originalId, Item item, NBTTagCompound container, String key) {
        if (!(item instanceof ItemBlock form) || !(container.getTag(key) instanceof NBTTagCompound record))
            throw new RegistrySerializationException("Invalid carried block state");
        var selected = new java.util.HashSet<String>();
        for (var property : BlockItemState.properties(form.getBlock())) selected.add(property.getName());
        boolean component = key.equals("minecraft:block_state");
        if (component) {
            var state = new NBTTagCompound();
            // Component payloads omit Name. Property rules are keyed by the source block.
            var target = BlockState.of(form.getBlock(), 0).identifier().toString();
            state.setString("Name", plan.name(BLOCK, originalId).equals(target) ? originalId : target);
            state.setCompoundTag("Properties", record);
            record = state;
        }
        var old = StoredState.read(record);
        var next = plan.transform(old, selected);
        if (!next.equals(old)) changes++;
        var projection = new NBTTagCompound();
        projection.setCompoundTag(BlockItemState.TAG, next.write());
        BlockItemState.decode(BlockState.of(form.getBlock(), 0), projection);
        container.setCompoundTag(key, component ? next.write().getCompoundTag("Properties") : next.write());
    }

    void player(NBTTagCompound tag) {
        for (var item : list(tag, "Inventory")) {
            if (tag.hasKey("nanotime") && !plan.name(ITEM, item.getString("id")).equals(item.getString("id")))
                throw new RegistrySerializationException("Cannot migrate protected player inventory " + item.getString("id"));
            stack(item);
        }
        for (var item : list(tag, "EnderItems")) stack(item);
        if (tag.getTag("Riding") instanceof NBTTagCompound mount) entity(mount, false);
        if (!(tag.getTag("stats") instanceof NBTTagCompound stats)) return;
        for (Object entry : stats.getTags()) {
            if (!(entry instanceof NBTTagCompound group)) throw new RegistrySerializationException("Invalid stats");
            Registry<?> registry = switch (group.getName()) {
                case "minecraft:mined" -> BLOCK;
                case "minecraft:crafted", "minecraft:used", "minecraft:broken" -> ITEM;
                default -> null;
            };
            if (registry == null) continue;
            for (Object field : group.getTags().toArray()) {
                var value = (NBTBase) field;
                String old = value.getName(), next = rename(registry, old);
                if (old.equals(next)) continue;
                if (group.hasKey(next)) throw new RegistrySerializationException("Duplicate statistic " + next);
                group.removeTag(old);
                group.setTag(next, value);
            }
        }
        StatSerialization.read(stats, new HashMap<>());
    }

    private void entity(NBTTagCompound tag, boolean tile) {
        field(tag, "id", tile ? BLOCK_ENTITY_TYPE : ENTITY_TYPE);
        if (tile) {
            field(tag, "blockId", BLOCK);
            if ("minecraft:piston".equals(tag.getString("id")) && tag.getTag("MovedTile") instanceof NBTTagCompound moved)
                entity(moved, true);
        }
        else {
            for (String key : List.of("inTile", "carried", "DisplayTile")) field(tag, key, BLOCK);
            if (tag.getTag("BlockState") instanceof NBTTagCompound state) field(state, "Name", BLOCK);
            field(tag, "arrow_item_id", ITEM);
            if (tag.getTag("Riding") instanceof NBTTagCompound mount) entity(mount, false);
        }
        if (tag.hasKey("EntityId")) {
            field(tag, "EntityId", ENTITY_TYPE);
            if (tag.getTag("SpawnData") instanceof NBTTagCompound data) spawn(data);
            for (var choice : list(tag, "SpawnPotentials")) {
                field(choice, "Type", ENTITY_TYPE);
                if (choice.getTag("Properties") instanceof NBTTagCompound props) spawn(props);
            }
        }
        for (var item : list(tag, "Items")) stack(item);
        for (var item : list(tag, "Equipment")) stack(item);
        for (String key : List.of("Item", "RecordItem", "SaddleItem", "ArmorItem"))
            if (tag.getTag(key) instanceof NBTTagCompound item && item.hasKey("Count")) stack(item);
        if (tile) EntityTypeSerialization.validateBlockEntity(tag);
        else EntityTypeSerialization.validateEntity(tag);
    }

    private void spawn(NBTTagCompound data) {
        field(data, "id", ENTITY_TYPE);
        if (data.getTag("Riding") instanceof NBTTagCompound mount) spawn(mount);
    }

    private static int contribution(NBTTagCompound item) {
        if (item.hasNoTags()) return 0;
        if (!(item.getTag("id") instanceof NBTTagString id) || !(item.getTag("Count") instanceof NBTTagByte count))
            throw new RegistrySerializationException("Invalid stack in Anvil checksum");
        return id.data.hashCode() * 113 * count.data;
    }

    private static int checksum(List<NBTTagCompound> entries, boolean tile, int seed) {
        int sum = seed;
        for (var tag : entries) {
            if (tile) {
                for (var item : list(tag, "Items")) sum += contribution(item);
            } else if ("minecraft:item".equals(tag.getString("id"))) {
                sum += contribution(tag.getCompoundTag("Item"));
            }
        }
        return sum;
    }

    void chunk(NBTTagCompound level, int seed) {
        SectionSerialization.migrate(level, seed, state -> {
            var next = plan.state(state);
            if (!next.equals(state)) changes++;
            return next;
        });
        if (level.hasKey("TileTicks")) {
            for (var tick : list(level, "TileTicks")) field(tick, "i", BLOCK);
            ScheduledTickSerialization.read(level);
        }
        for (boolean tile : new boolean[]{false, true}) {
            String key = tile ? "TileEntities" : "Entities";
            String data = tile ? "TileEntityData" : "EntityData";
            var entries = list(level, data);
            if (!level.hasKey(data) || !(level.getTag(key) instanceof NBTTagInt original)
                    || original.data != checksum(entries, tile, seed))
                throw new RegistrySerializationException("Unsupported inventory layout or invalid " + key + " checksum");
            for (var tag : entries) entity(tag, tile);
            level.setInteger(key, checksum(entries, tile, seed));
        }
    }

    void village(NBTTagCompound root) {
        var features = root.getCompoundTag("data").getCompoundTag("Features");
        for (Object entry : features.getTags()) {
            if (!(entry instanceof NBTTagCompound start)) throw new RegistrySerializationException("Invalid village");
            for (var child : list(start, "Children"))
                for (String field : List.of("CA", "CB", "CC", "CD")) field(child, field, BLOCK);
        }
    }
}
