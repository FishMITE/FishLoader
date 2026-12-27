package org.moddedmite.fishloader.builtin.highway.game.network;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.Packet;
import net.minecraft.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.moddedmite.fishloader.builtin.highway.api.PayloadDiagnostics;

/** Counters use local registration keys only. Never retain message bodies, exceptions or players. */
public final class PayloadReport {
    private PayloadReport() {}

    static final class Traffic {
        private final Map<String, LongAdder> counters = new ConcurrentHashMap<>();

        void count(String key, long value) {
            counters.computeIfAbsent(key, ignored -> new LongAdder()).add(value);
        }

        Map<String, Long> snapshot() {
            var result = new TreeMap<String, Long>();
            counters.forEach((key, counter) -> result.put(key, counter.sum()));
            return result;
        }
    }

    static final Traffic failures = new Traffic();

    public static void install() {
        PayloadDiagnostics.of(Packet.class).bind(PayloadReport::query);
    }

    private record Channel(String protocol, String id, String owner, String version, String direction,
                           boolean optional, boolean large, String serverThread, String clientThread) {
        String summary() {
            return protocol + " " + id + " " + direction + " v" + version + " " + owner
                    + (optional ? " optional" : " required") + (large ? " large" : "");
        }
    }

    private static List<Channel> channels() {
        var rows = new ArrayList<Channel>();
        for (String protocol : List.of("CONFIGURATION", "PLAY")) {
            var table = protocol.equals("PLAY") ? NetworkRegistry.play() : NetworkRegistry.configuration();
            table.forEach((id, r) -> rows.add(new Channel(protocol, id.toString(), r.owner(), r.version(),
                    r.direction().name(), r.optional(), r.largeClientbound(),
                    r.server() == null ? "-" : r.serverThread().name(),
                    r.client() == null ? "-" : r.clientThread().name())));
        }
        return rows;
    }

    record Connection(String phase, Set<String> enabled, Map<String,Long> traffic, int queuedBytes) {}

    private static Connection connection(ServerPlayer player) {
        if (player == null || player.playerNetServerHandler == null)
            throw new IllegalArgumentException("No active player connection");
        return PayloadSession.of(player.playerNetServerHandler.netManager).snapshot();
    }

    private static List<String> query(String action, Object target) throws IOException {
        var channels = channels();
        if ("list".equals(action)) return channels.stream().map(Channel::summary).toList();
        if ("inspect".equals(action)) {
            var id = Identifier.parse((String) target).toString();
            var result = channels.stream().filter(c -> c.id.equals(id)).map(c -> c.summary()
                    + " server=" + c.serverThread + " client=" + c.clientThread).toList();
            if (result.isEmpty()) throw new IllegalArgumentException("Unknown payload " + id);
            return result;
        }
        if ("connection".equals(action)) {
            var info = connection((ServerPlayer) target);
            var lines = new ArrayList<String>();
            lines.add(info.phase + " queuedBytes=" + info.queuedBytes);
            for (var c : channels) {
                String key = c.protocol + " " + c.id;
                lines.add(key + (info.enabled.contains(key) ? " enabled" : " disabled")
                        + " sent=" + info.traffic.getOrDefault(key + " sent", 0L)
                        + " received=" + info.traffic.getOrDefault(key + " received", 0L));
            }
            return lines;
        }
        if (!"dump".equals(action)) throw new IllegalArgumentException(action);
        var dir = Files.createDirectories(Path.of(System.getProperty("fish.payload.reportDir", "debug/payload")));
        var gson = new GsonBuilder().setPrettyPrinting().create();
        var connections = new TreeMap<String,Connection>();
        for (Object value : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            if (value instanceof ServerPlayer player && player.playerNetServerHandler != null)
                connections.put(player.getCommandSenderName(), connection(player));
        }
        Files.writeString(dir.resolve("channels.json"), gson.toJson(channels));
        Files.writeString(dir.resolve("connections.json"), gson.toJson(connections));
        Files.writeString(dir.resolve("failures.json"), gson.toJson(failures.snapshot()));
        return List.of("Payload reports " + dir);
    }
}
