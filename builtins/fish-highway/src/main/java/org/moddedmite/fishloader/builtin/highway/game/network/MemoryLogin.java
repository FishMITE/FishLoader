package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import net.minecraft.*;

/** Temporary server listener until the integrated server installs its player handler. */
public final class MemoryLogin extends NetHandler {
    private final MemoryConnection server;
    private int ticks;
    private boolean failed;

    public MemoryLogin(MemoryConnection server, MemoryConnection client) {
        this.server = server;
        server.setNetHandler(this);
        server.pairWith(client);
    }

    public boolean isServerHandler() { return true; }
    public INetworkManager getNetManager() { return server; }
    public boolean failed() { return failed; }

    private void reject(String reason) {
        failed = true;
        server.networkShutdown("disconnect.genericReason", reason);
    }

    public void handleCustomPayload(Packet250CustomPayload packet) {
        if (!PayloadSession.CHANNEL.equals(packet.channel)) return;
        try {
            PayloadSession.of(server).loginFrame(packet.data, this::reject, this);
        } catch (IOException | RuntimeException ex) {
            reject(ex.getMessage());
        }
    }

    public boolean ready() {
        try {
            if (++ticks > 600) throw new IOException("Integrated configuration timed out");
            server.processReadPackets();
            return !failed && PayloadSession.of(server).begin(true);
        } catch (IOException | RuntimeException ex) {
            reject(ex.getMessage());
            return false;
        }
    }
}
