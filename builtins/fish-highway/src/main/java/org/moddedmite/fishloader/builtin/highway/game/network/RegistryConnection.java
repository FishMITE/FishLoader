package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.*;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.net.Socket;

/** One per TcpConnection. Bind only for the duration of wire IO or deferred packet handling. */
public final class RegistryConnection {
    private static final ScopedValue<RegistryConnection> ACTIVE = ScopedValue.newInstance();
    private volatile ConnectionIds incoming;

    public static ConnectionIds ids() {
        var mapping = ACTIVE.isBound() ? ACTIVE.get().incoming : null;
        return mapping == null ? ConnectionIds.IDENTITY : mapping;
    }

    public static void login(DataInput input) throws IOException {
        if (!ACTIVE.isBound() || ACTIVE.get().incoming != null) throw new IOException("Unexpected Highway login");
        ACTIVE.get().incoming = RegistryLayout.local().read(input);
    }

    public Packet read(ILogAgent log, DataInput input, Socket socket) throws IOException {
        return ScopedValue.where(ACTIVE, this).call(() -> {
            Packet packet = Packet.readPacket(log, input, false, socket);
            if (incoming != null && incoming != ConnectionIds.IDENTITY) translate(packet, incoming);
            return packet;
        });
    }

    public void write(Packet packet, DataOutput output) throws IOException {
        if (incoming == null || incoming == ConnectionIds.IDENTITY) {
            Packet.writePacket(packet, output);
        } else {
            ScopedValue.where(ACTIVE, this).call(() -> {
                Packet.writePacket(packet, output);
                return null;
            });
        }
    }

    public void process(Packet packet, NetHandler handler) {
        if (incoming == null || incoming == ConnectionIds.IDENTITY) packet.processPacket(handler);
        else ScopedValue.where(ACTIVE, this).run(() -> packet.processPacket(handler));
    }

    // Convert plain fields only on the freshly decoded client copy, never a shared server packet.
    private static void translate(Packet packet, ConnectionIds ids) {
        if (packet instanceof Packet53BlockChange change) {
            change.type = ids.block(change.type);
        } else if (packet instanceof Packet54PlayNoteBlock note) {
            note.blockId = ids.block(note.blockId);
        } else if (packet instanceof Packet24MobSpawn mob) {
            mob.type = ids.entityType(mob.type);
        } else if (packet instanceof Packet23VehicleSpawn spawn) {
            if (spawn.type == EntitySpawn.CATEGORY) {
                spawn.throwerEntityId = ids.entityType(spawn.throwerEntityId);
            } else if (spawn.type == 70) {
                spawn.throwerEntityId = (spawn.throwerEntityId & 0xffff0000) | ids.block(spawn.throwerEntityId & 65535);
            } else if (spawn.type == 60 && spawn.throwerEntityId > 0) {
                spawn.arrow_in_tile = ids.block(spawn.arrow_in_tile);
                spawn.arrow_item_id = ids.item(spawn.arrow_item_id);
            }
        } else if (packet instanceof Packet20NamedEntitySpawn player && player.currentItem > 0) {
            player.currentItem = ids.item(player.currentItem);
        } else if (packet instanceof Packet131MapData map && map.itemID >= 0) {
            map.itemID = (short) ids.item(map.itemID);
        } else if (packet instanceof Packet200Statistic stat) {
            stat.statisticId = ids.stat(stat.statisticId);
        } else if (packet instanceof Packet61DoorChange effect && effect.sfxID == 2001) {
            effect.auxData = (effect.auxData & ~4095) | ids.block(effect.auxData & 4095);
        }
    }
}
