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
    private record Update(Snapshot data) implements CustomPacketPayload {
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
            var data = message.data;
            out.writeLong(data.epoch());
            out.writeLong(data.version());
            out.writeInt(data.bytes().length);
            out.write(data.bytes());
        }, in -> {
            long epoch = in.readLong(), version = in.readLong();
            int size = in.readInt();
            if (size < 0 || size > 28000) throw new IOException("Invalid config size");
            byte[] bytes = new byte[size];
            in.readFully(bytes);
            return new Update(new Snapshot(epoch, version, bytes));
        });
        registrar.commonToClient(Update.ID, codec, (msg, ctx) -> {
            boolean login = ctx.protocol() == net.minecraft.network.ConnectionProtocol.CONFIGURATION;
            ModConfig.receive(((PayloadSession.Context)ctx).settings(), msg.data, login);
            if (login) ctx.reply(new Ack(msg.data.epoch(), msg.data.version()));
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
    private long sent;

    boolean behind() { return sent != 0 && ModConfig.current().version() != sent; }

    ConfigurationTask login() {
        return new ConfigurationTask() {
            private final Type id = new Type("fish:settings/" + ModConfig.current().version());
            public Type type() { return id; }
            public void start(Consumer<CustomPacketPayload> sender) {
                var data = ModConfig.current();
                task = id;
                sent = data.version();
                pending = new Ack(data.epoch(), sent);
                sender.accept(new Update(data));
            }
        };
    }

    void tick(PayloadSession session) {
        if (!behind()) return;
        var data = ModConfig.current();
        session.send(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, new Update(data));
        sent = data.version();
    }
}
