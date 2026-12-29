package org.moddedmite.fishloader.builtin.highway.game.network;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.protocol.PacketFlow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PayloadTerminationTest {
    @Test void disconnectBypassesSaturatedQueue() throws InterruptedException {
        var session = new PayloadSession(null);
        var reasons = new ArrayList<String>();
        var work = new ArrayList<CompletableFuture<Void>>();
        var context = session.new Context(null, PacketFlow.CLIENTBOUND, reasons::add, Thread.currentThread(), null);
        var thread = Thread.startVirtualThread(() -> {
            for (int i=0;i<257;i++) work.add(context.enqueueWork(() -> {}));
            context.disconnect("first");
            context.disconnect("second");
        });
        thread.join();
        assertEquals(257,work.size());
        assertTrue(work.getLast().isCompletedExceptionally());
        session.tick();
        session.tick();
        session.close();
        assertEquals(java.util.List.of("first"),reasons);
        assertTrue(work.stream().limit(256).allMatch(CompletableFuture::isCancelled));
    }
}
