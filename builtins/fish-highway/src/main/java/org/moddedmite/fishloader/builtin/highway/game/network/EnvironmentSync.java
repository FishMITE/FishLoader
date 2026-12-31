package org.moddedmite.fishloader.builtin.highway.game.network;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.ServerPlayer;
import net.minecraft.World;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.clock.ClockNetworkState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;

/** R196 already sends world time and weather. Registry definitions travel in ReloadSync.
 * Send the selected layers after its ACK, then periodically correct the running clocks. */
public record EnvironmentSync(int dimension, String attributes, boolean weather, List<Identifier> timelines,
                              Map<Identifier, ClockNetworkState> clocks) implements CustomPacketPayload {
    private static final Type<EnvironmentSync> ID = new Type<>(Identifier.parse("fish:environment"));
    @Override public Type<EnvironmentSync> type() { return ID; }

    static final StreamCodec<StreamCodec.IO, EnvironmentSync> CODEC = StreamCodec.ofIO((out, msg) -> {
        out.writeInt(msg.dimension);
        out.writeBoolean(msg.attributes != null);
        if (msg.attributes != null) {
            byte[] bytes = msg.attributes.getBytes(StandardCharsets.UTF_8);
            out.writeInt(bytes.length);
            out.write(bytes);
            out.writeBoolean(msg.weather);
            out.writeInt(msg.timelines.size());
            for (var id : msg.timelines) out.writeUTF(id.toString());
        }
        out.writeInt(msg.clocks.size());
        var io = StreamCodec.IO.writing(out);
        for (var entry : msg.clocks.entrySet()) {
            out.writeUTF(entry.getKey().toString());
            ClockNetworkState.STREAM_CODEC.encode(io, entry.getValue());
        }
    }, in -> {
        int dimension = in.readInt();
        String attributes = null;
        boolean weather = false;
        var ids = new ArrayList<Identifier>();
        if (in.readBoolean()) {
            int length = in.readInt();
            if (length < 0 || length > PayloadParts.LIMIT) throw new IOException("Invalid environment length");
            byte[] bytes = new byte[length];
            in.readFully(bytes);
            attributes = new String(bytes, StandardCharsets.UTF_8);
            weather = in.readBoolean();
            for (int count = count(in.readInt()); count > 0; count--) ids.add(Identifier.parse(in.readUTF()));
        }
        var clocks = new LinkedHashMap<Identifier, ClockNetworkState>();
        var io = StreamCodec.IO.reading(in);
        for (int count = count(in.readInt()); count > 0; count--) {
            var key = Identifier.parse(in.readUTF());
            if (clocks.put(key, ClockNetworkState.STREAM_CODEC.decode(io)) != null) throw new IOException("Duplicate clock " + key);
        }
        return new EnvironmentSync(dimension, attributes, weather, List.copyOf(ids), Map.copyOf(clocks));
    });

    private static int count(int size) throws IOException {
        if (size < 0 || size > 65535) throw new IOException("Invalid environment entry count");
        return size;
    }

    static void register(PayloadRegistrar registrar) {
        registrar.largeClientbound().playToClient(ID, CODEC, (msg, ctx) -> {
            var player = ctx.player();
            if (player.dimension == msg.dimension) msg.apply(player.worldObj);
        });
    }

    void apply(World world) {
        var base = attributes == null ? null : EnvironmentAttributeMap.NETWORK_CODEC.parse(
                HighwayResourceReload.currentRegistries().jsonOps(), JsonParser.parseString(attributes)).getOrThrow();
        var instances = new HashMap<Identifier, ClockInstance>();
        long start = world.getTotalWorldTime();
        clocks.forEach((id, state) -> instances.put(id, new RemoteClock(state, start, world::getTotalWorldTime)));
        ((TimelineReload.Access)world).highway$timelines().receive(base, timelines, weather, instances);
    }

    record RemoteClock(ClockNetworkState state, long start, java.util.function.LongSupplier time) implements ClockInstance {
        private double elapsed() { return state.partialTick() + (time.getAsLong() - start) * (double)rate(); }
        public long totalTicks() { return state.totalTicks() + (long)Math.floor(elapsed()); }
        public float partialTick() { double ticks = elapsed(); return (float)(ticks - Math.floor(ticks)); }
        public float rate() { return state.rate(); }
        public boolean isPaused() { return rate() == 0; }
    }

    public static final class Sender {
        private TimelineReload previous;
        private long revision;
        private int remaining;

        public void tick(ServerPlayer player) {
            var net = player.playerNetServerHandler.getNetManager();
            if (!(net instanceof PayloadSession.Access access) || !access.highway$payloads().hasChannel(ID.id())) return;
            var layers = ((TimelineReload.Access)player.worldObj).highway$timelines();
            long current = layers.revision();
            boolean full = previous != layers || current != revision;
            if (!full && (layers.activeClocks().isEmpty() || --remaining > 0)) return;
            var clocks = new LinkedHashMap<Identifier, ClockNetworkState>();
            for (var id : layers.activeClocks()) {
                var clock = layers.clock(id);
                clocks.put(id, new ClockNetworkState(clock.totalTicks(), clock.partialTick(), clock.isPaused() ? 0 : clock.rate()));
            }
            String attributes = full ? EnvironmentAttributeMap.NETWORK_CODEC.encodeStart(
                    HighwayResourceReload.currentRegistries().jsonOps(), layers.baseAttributes()).getOrThrow().toString() : null;
            PacketDistributor.sendToPlayer(player, new EnvironmentSync(player.dimension, attributes,
                    full && layers.weather(), full ? layers.timelines() : List.of(), clocks));
            previous = layers;
            revision = current;
            remaining = 20;
        }
    }
}
