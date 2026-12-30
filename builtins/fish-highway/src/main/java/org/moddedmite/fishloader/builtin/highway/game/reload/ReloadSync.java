package org.moddedmite.fishloader.builtin.highway.game.reload;

import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.network.*;

public final class ReloadSync {
    private ReloadSync() {}
    public static final String DATA = "fish:reload", ACK = "fish:reload_ack", PROGRESS = "fish:progress";
    public static final String LOCAL_TAGS = "fish:local_tags";
    private static final Map<INetworkManager, Transfer> pending = Collections.synchronizedMap(new WeakHashMap<>());
    private static final class Transfer {
        final ReloadWire.Snapshot data;
        int offset, ticks;
        Transfer(ReloadWire.Snapshot data) { this.data = data; }
    }
    public static boolean supported(INetworkManager net) {
        var session = PayloadSession.of(net);
        return List.of(DATA, ACK, PROGRESS).stream().allMatch(name -> session.hasChannel(Identifier.parse(name)));
    }
    static boolean start(INetworkManager net) {
        if (!supported(net) || HighwayResourceReload.wire() == null) return false;
        pending.put(net, new Transfer(HighwayResourceReload.wire()));
        return true;
    }
    public static boolean waiting(INetworkManager net) { return pending.containsKey(net); }
    public static void disconnect(INetworkManager net) { pending.remove(net); }
    static void clear() { pending.clear(); }
    static int count() { return pending.size(); }
    public static void acknowledge(INetworkManager net, byte[] token) {
        var transfer = pending.get(net);
        if (transfer != null && transfer.offset == transfer.data.body().length &&
                Arrays.equals(transfer.data.version().token(),token)) pending.remove(net, transfer);
    }
    public static boolean tick(ServerPlayer player) {
        var handler = player.playerNetServerHandler;
        var net = handler.netManager;
        var transfer = pending.get(net);
        if (transfer == null) return false;
        if (++transfer.ticks > 1200) {
            pending.remove(net);
            handler.kickPlayerFromServer("Server data sync timeout");
            return true;
        }
        for (int i = 0; i < 2 && transfer.offset < transfer.data.body().length; i++) {
            var frame = transfer.data.frame(transfer.offset);
            if (!BuiltinPayload.send(PayloadSession.of(net),DATA,frame)) break;
            transfer.offset += frame.length - 64;
        }
        return true;
    }
    public static boolean progress(INetworkManager net, byte[] bytes) {
        if (!(net instanceof TcpConnection) || !supported(net) || HighwayResourceReload.wire() == null) return false;
        var token = HighwayResourceReload.wire().version().token();
        return BuiltinPayload.send(PayloadSession.of(net), PROGRESS,
                java.nio.ByteBuffer.allocate(56 + bytes.length).put(token).put(bytes).array());
    }
}
