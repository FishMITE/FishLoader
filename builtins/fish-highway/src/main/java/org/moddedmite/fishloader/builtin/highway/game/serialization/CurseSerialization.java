package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.util.List;
import java.util.UUID;
import net.minecraft.Curse;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagString;
import net.minecraft.core.registries.BuiltInRegistries;

/** Persist world curses by canonical registry key rather than numeric cursesList slots. */
public final class CurseSerialization {
    private static final String KEY = "curses";
    private static final UUID ZERO_UUID = new UUID(0L, 0L);

    private CurseSerialization() {}

    public static void write(NBTTagCompound data, List<?> curses) {
        if (curses == null || curses.isEmpty()) {
            data.removeTag(KEY);
            return;
        }
        var list = new NBTTagList(KEY);
        for (Object raw : curses) {
            if (!(raw instanceof Curse curse)) {
                throw new RegistrySerializationException("Invalid world curse entry: " + raw);
            }
            if (curse.cursed_player_username == null || curse.cursed_player_username.isEmpty()) {
                throw new RegistrySerializationException("Missing cursed player username");
            }
            var definition = curse.id > 0 && curse.id < Curse.cursesList.length ? Curse.cursesList[curse.id] : null;
            var id = definition == null ? null : BuiltInRegistries.CURSE.getKey(definition);
            if (id == null) {
                throw new RegistrySerializationException("Unregistered world curse slot " + curse.id);
            }
            var entry = new NBTTagCompound();
            entry.setString("player", curse.cursed_player_username);
            entry.setString("witch", (curse.cursing_entity_uuid == null ? ZERO_UUID : curse.cursing_entity_uuid).toString());
            entry.setString("curse", id.toString());
            entry.setLong("time", curse.time_of_realization);
            entry.setBoolean("realized", curse.has_been_realized);
            entry.setBoolean("known", curse.effect_known);
            list.appendTag(entry);
        }
        data.setTag(KEY, list);
    }

    public static void read(NBTTagCompound data, List<Object> out) {
        if (!data.hasKey(KEY)) return;
        var tag = data.getTag(KEY);
        if (tag instanceof NBTTagList list) {
            for (int i = 0; i < list.tagCount(); i++) {
                if (!(list.tagAt(i) instanceof NBTTagCompound entry)) {
                    throw new RegistrySerializationException("Invalid world curse at " + i);
                }
                String player = requireString(entry, "player", i);
                UUID witch = parseUuid(requireString(entry, "witch", i), i);
                Curse definition = RegistrySerialization.resolve(BuiltInRegistries.CURSE, requireString(entry, "curse", i));
                long time = requireLong(entry, "time", i);
                boolean realized = requireBoolean(entry, "realized", i);
                boolean known = requireBoolean(entry, "known", i);
                var curse = new Curse(player, witch, definition, time, realized, known);
                curse.effect_has_already_been_learned = curse.effect_known;
                out.add(curse);
            }
            return;
        }
        if (tag instanceof NBTTagString legacy) {
            if (legacy.data.isEmpty()) throw new RegistrySerializationException("Empty legacy world curses");
            String[] entries = legacy.data.split("\\|", -1);
            for (int i = 0; i < entries.length; i++) {
                String[] parts = entries[i].split(":", -1);
                if (parts.length != 6 || parts[0].isEmpty()) {
                    throw new RegistrySerializationException("Malformed legacy world curse at " + i);
                }
                UUID witch = parseUuid(parts[1], i);
                int slot;
                long time;
                try {
                    slot = Integer.parseInt(parts[2]);
                    time = Long.parseLong(parts[3]);
                } catch (NumberFormatException error) {
                    throw new RegistrySerializationException("Invalid legacy world curse numeric field at " + i, error);
                }
                if (slot < 1 || slot > 16 || Curse.cursesList[slot] == null
                        || BuiltInRegistries.CURSE.getKey(Curse.cursesList[slot]) == null) {
                    throw new RegistrySerializationException("Unsupported legacy world curse slot " + slot);
                }
                boolean realized = parseStrictBoolean(parts[4], i);
                boolean known = parseStrictBoolean(parts[5], i);
                var curse = new Curse(parts[0], witch, Curse.cursesList[slot], time, realized, known);
                curse.effect_has_already_been_learned = curse.effect_known;
                out.add(curse);
            }
            return;
        }
        throw new RegistrySerializationException("Invalid world curses");
    }

    private static String requireString(NBTTagCompound entry, String field, int index) {
        if (entry.getTag(field) instanceof NBTTagString text && !text.data.isEmpty()) return text.data;
        throw new RegistrySerializationException("Missing or invalid curse." + field + " at " + index);
    }

    private static long requireLong(NBTTagCompound entry, String field, int index) {
        if (entry.getTag(field) instanceof NBTTagLong value) return value.data;
        throw new RegistrySerializationException("Missing or invalid curse." + field + " at " + index);
    }

    private static boolean requireBoolean(NBTTagCompound entry, String field, int index) {
        if (entry.getTag(field) instanceof NBTTagByte value && (value.data == 0 || value.data == 1)) {
            return value.data == 1;
        }
        throw new RegistrySerializationException("Missing or invalid curse." + field + " at " + index);
    }

    private static UUID parseUuid(String raw, int index) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException error) {
            throw new RegistrySerializationException("Invalid curse witch UUID at " + index + ": " + raw, error);
        }
    }

    private static boolean parseStrictBoolean(String raw, int index) {
        if ("true".equals(raw)) return true;
        if ("false".equals(raw)) return false;
        throw new RegistrySerializationException("Invalid legacy curse boolean at " + index + ": " + raw);
    }
}
