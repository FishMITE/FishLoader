package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfig.Snapshot;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** A connection owns its acknowledgement and last transmitted revision. */
final class ConfigSync {
    private record Update(long epoch, long version, long base, int prefix, int suffix,
                          int checksum, byte[] bytes) implements CustomPacketPayload {
        static int checksum(byte[] bytes) {
            var crc = new java.util.zip.CRC32C();
            crc.update(bytes);
            return (int)crc.getValue();
        }
        static Update between(Snapshot previous, Snapshot next) {
            var data = next.bytes();
            int prefix = 0, suffix = 0;
            if (previous != null) {
                var old = previous.bytes();
                int length = Math.min(old.length, data.length);
                while (prefix < length && old[prefix] == data[prefix]) prefix++;
                while (suffix < length - prefix && old[old.length - 1 - suffix] == data[data.length - 1 - suffix]) suffix++;
            }
            return new Update(next.epoch(), next.version(), previous == null ? 0 : previous.version(),
                    prefix, suffix, checksum(data), java.util.Arrays.copyOfRange(data, prefix, data.length - suffix));
        }
        Snapshot apply(Snapshot previous) {
            byte[] old = previous == null ? new byte[0] : previous.bytes();
            if (base != 0 && (previous == null || epoch != previous.epoch() || base != previous.version())
                    || version <= base || prefix + suffix > old.length || prefix + suffix + bytes.length > 28000
                    || base == 0 && prefix + suffix != 0)
                throw new IllegalStateException("Invalid config delta");
            byte[] result = new byte[prefix + suffix + bytes.length];
            System.arraycopy(old, 0, result, 0, prefix);
            System.arraycopy(bytes, 0, result, prefix, bytes.length);
            System.arraycopy(old, old.length - suffix, result, prefix + bytes.length, suffix);
            if (checksum(result) != checksum) throw new IllegalStateException("Config checksum mismatch");
            return new Snapshot(epoch, version, result);
        }
        static final Type<Update> ID = new Type<>(Identifier.parse("fish:settings"));
        public Type<Update> type() { return ID; }
    }
    private record Ack(long epoch, long version) implements CustomPacketPayload {
        static final Type<Ack> ID = new Type<>(Identifier.parse("fish:settings_ack"));
        public Type<Ack> type() { return ID; }
    }

    static void register(PayloadRegistrar registrar) {
        if (!ModConfig.needsSync()) return;
        StreamCodec<StreamCodec.IO, Update> codec = StreamCodec.ofIO((out, message) -> {
            out.writeLong(message.epoch);
            out.writeLong(message.version);
            out.writeLong(message.base);
            out.writeShort(message.prefix);
            out.writeShort(message.suffix);
            out.writeInt(message.checksum);
            out.writeInt(message.bytes.length);
            out.write(message.bytes);
        }, in -> {
            long epoch = in.readLong(), version = in.readLong(), base = in.readLong();
            int prefix = in.readUnsignedShort(), suffix = in.readUnsignedShort(), checksum = in.readInt();
            int size = in.readInt();
            if (size < 0 || size > 28000) throw new IOException("Invalid config size");
            byte[] bytes = new byte[size];
            in.readFully(bytes);
            return new Update(epoch, version, base, prefix, suffix, checksum, bytes);
        });
        registrar.commonToClient(Update.ID, codec, (msg, ctx) -> {
            boolean login = ctx.protocol() == net.minecraft.network.ConnectionProtocol.CONFIGURATION;
            var sync = ((PayloadSession.Context)ctx).settings();
            if (login != (msg.base == 0)) throw new IllegalStateException("Unexpected configuration phase");
            var data = msg.apply(sync.received);
            ModConfig.receive(sync, data, login);
            sync.received = data;
            if (login) ctx.reply(new Ack(data.epoch(), data.version()));
        });
        registrar.configurationToServer(Ack.ID, StreamCodec.composite(ByteBufCodecs.LONG, Ack::epoch,
                ByteBufCodecs.LONG, Ack::version, Ack::new), (ack, ctx) -> {
            var sync = ((PayloadSession.Context)ctx).settings();
            if (!ack.equals(sync.pending)) throw new IllegalStateException("Unexpected config acknowledgement");
            ctx.finishCurrentTask(sync.task);
            sync.pending = null;
        });
    }

    private Ack pending;
    private ConfigurationTask.Type task;
    private Snapshot sent, received;

    boolean behind() { return sent != null && ModConfig.current().version() != sent.version(); }

    ConfigurationTask login() {
        return new ConfigurationTask() {
            private final Type id = new Type("fish:settings/" + ModConfig.current().version());
            public Type type() { return id; }
            public void start(Consumer<CustomPacketPayload> sender) {
                var data = ModConfig.current();
                task = id;
                sent = data;
                pending = new Ack(data.epoch(), sent.version());
                sender.accept(Update.between(null, data));
            }
        };
    }

    void tick(PayloadSession session) {
        if (!behind()) return;
        var data = ModConfig.current();
        session.send(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, Update.between(sent, data));
        sent = data;
    }
}
