package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import static org.moddedmite.fishloader.builtin.highway.game.network.ChunkSubscriptions.Kind.*;
import static org.moddedmite.fishloader.builtin.highway.game.network.ChunkSubscriptions.Result.*;
import java.util.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorldgenPayloadTest {
    private final byte[] registry = new byte[32];
    private static WorldgenLayout table(int size) {
        var range = new HeightRange(-64,384);
        var layout = new Layout(range,range,384,true,false,63,"test:noise",1,2,"ab".repeat(32));
        var biomes = new TreeMap<Identifier,Integer>();
        for (int i=0;i<size;i++) biomes.put(Identifier.parse("test:biome_"+i),i%3);
        return new WorldgenLayout(Map.of(2,new WorldgenLayout.Entry(Identifier.parse("test:a"),layout,biomes)));
    }

    private static WorldgenSync.Page wire(WorldgenSync.Page page) throws IOException {
        var bytes = new ByteArrayOutputStream();
        WorldgenSync.CODEC.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)),page);
        return WorldgenSync.CODEC.decode(StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
    }

    @Test void separateConnectionsAndEpochs() throws Exception {
        var table = table(4000);
        var bytes = table.encode(registry);
        var server = new WorldgenSync();
        var client = new WorldgenSync();
        var other = new WorldgenSync();
        var page = server.begin(1,table,bytes);
        assertTrue(page.count()>1);
        other.receive(wire(new WorldgenSync().begin(2,table,bytes)),registry);
        while (page!=null) {
            assertNull(client.layout());
            var received = wire(page);
            assertThrows(IllegalStateException.class,() -> other.receive(received,registry));
            var ack = client.receive(received,registry);
            page = server.acknowledge(ack);
            assertThrows(IllegalStateException.class,() -> server.acknowledge(ack));
            assertThrows(IllegalStateException.class,() -> client.receive(received,registry));
        }
        assertNull(other.layout());
        assertEquals(table,client.layout());
        var first = server.switchTo(2);
        var ready = client.install(first,2);
        server.confirm(ready);
        var second = server.switchTo(0);
        assertNull(client.install(first,0));
        assertNull(client.install(new WorldgenSync.Switch(2,9,0),0));
        server.confirm(ready);
        server.confirm(client.install(second,0));
        client.clear();
        assertNull(client.layout());
        assertNull(client.install(second,0));
    }

    @Test void rejectCorruptionBeforePublication() throws Exception {
        var table = table(2);
        var bytes = table.encode(registry);
        var client = new WorldgenSync();
        var page = wire(new WorldgenSync().begin(1,table,bytes));
        page.body()[0]++;
        assertThrows(IllegalStateException.class,() -> client.receive(page,registry));
        assertNull(client.layout());
        assertThrows(IOException.class,() -> WorldgenLayout.decode(Arrays.copyOf(bytes,bytes.length+1),registry));
        bytes[bytes.length-1] = -1;
        assertThrows(IOException.class,() -> WorldgenLayout.decode(bytes,registry));
        registry[0]++;
        assertThrows(IOException.class,() -> WorldgenLayout.decode(bytes,registry));
        assertThrows(IllegalArgumentException.class,() -> new WorldgenSync.Page(1,0,1,PayloadParts.LIMIT+1,registry,bytes));
    }

    private static ChunkSubscriptions.Header header(ChunkSubscriptions.Kind kind,long watch,long seq) {
        return new ChunkSubscriptions.Header(kind,1,1,2,-1,-1,watch,seq,kind==FULL || kind==DROP ? 0 : seq-1);
    }

    @Test void longJourneyRetiresCoordinatesWithoutLosingOldActiveWatches() {
        var chunks = new ChunkSubscriptions();
        chunks.reset(new WorldgenSync.Ready(1,1,2));
        java.util.function.Supplier<Runnable> publish = () -> () -> {};
        assertEquals(APPLIED,chunks.apply(header(FULL,1,1),publish));
        for (int x=0;x<100000;x++) {
            var full = new ChunkSubscriptions.Header(FULL,1,1,2,x,0,x+2,1,0);
            var drop = new ChunkSubscriptions.Header(DROP,1,1,2,x,0,x+2,2,0);
            assertEquals(APPLIED,chunks.apply(full,publish));
            assertEquals(APPLIED,chunks.apply(drop,publish));
            assertEquals(IGNORED,chunks.apply(full,publish));
        }
        assertEquals(1,chunks.size());
        assertEquals(APPLIED,chunks.apply(header(DELTA,1,2),publish));
        assertEquals(APPLIED,chunks.apply(header(DROP,1,3),publish));
        assertEquals(IGNORED,chunks.apply(header(FULL,100002,1),() -> {
            assertEquals(APPLIED,chunks.apply(header(DROP,100002,2),publish));
            return () -> fail("Retired chunk was published");
        }));
        assertEquals(0,chunks.size());
        assertEquals(APPLIED,chunks.apply(header(FULL,100003,1),publish));
    }

    @Test void gapsDropsAndReentrantValidation() {
        var chunks = new ChunkSubscriptions();
        chunks.reset(new WorldgenSync.Ready(1,1,2));
        var published = new ArrayList<Integer>();
        java.util.function.Supplier<Runnable> update = () -> () -> published.add(1);
        assertEquals(APPLIED,chunks.apply(header(FULL,1,1),update));
        assertEquals(RESYNC,chunks.apply(header(LIGHT,1,3),update));
        assertEquals(IGNORED,chunks.apply(header(DELTA,1,2),update));
        assertEquals(IGNORED,chunks.apply(header(BIOMES,1,4),update));
        assertEquals(APPLIED,chunks.apply(header(FULL,1,5),update));
        assertEquals(APPLIED,chunks.apply(header(DELTA,1,6),update));
        assertEquals(IGNORED,chunks.apply(header(FULL,1,7),() -> {
            assertEquals(APPLIED,chunks.apply(header(DROP,1,9),update));
            return update.get();
        }));
        assertEquals(IGNORED,chunks.apply(header(FULL,1,10),update));
        assertThrows(IllegalArgumentException.class,() -> chunks.apply(header(FULL,2,1),() -> {
            throw new IllegalArgumentException("Invalid body");
        }));
        assertEquals(APPLIED,chunks.apply(header(FULL,2,1),update));
        assertEquals(IGNORED,chunks.apply(header(DROP,1,11),update));
        assertEquals(IGNORED,chunks.apply(header(DELTA,2,2),() -> {
            chunks.reset(new WorldgenSync.Ready(1,2,0));
            return update.get();
        }));
        assertEquals(IGNORED,chunks.apply(header(FULL,3,1),update));
        assertEquals(5,published.size());
    }

    @Test void playFramesEnforceKindLengthAndIdentity() throws Exception {
        for (var kind : ChunkSubscriptions.Kind.values()) {
            byte[] body = kind==DROP ? new byte[0] : new byte[]{1,2,3};
            var source = new WorldgenStream.Column(header(kind,3,5),body);
            var bytes = new ByteArrayOutputStream();
            WorldgenStream.CHUNK.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)),source);
            var frame = bytes.toByteArray();
            var decoded = (WorldgenStream.Column)WorldgenStream.CHUNK.decode(input(frame));
            assertEquals(source.header(),decoded.header());
            assertArrayEquals(body,decoded.body());
            assertThrows(java.io.UncheckedIOException.class,() -> WorldgenStream.CHUNK.decode(input(Arrays.copyOf(frame,frame.length-1))));
            frame[0] = (byte)(kind==DROP ? 1 : 5);
            assertThrows(java.io.UncheckedIOException.class,() -> WorldgenStream.CHUNK.decode(input(frame)));
            frame[0] = 99;
            assertThrows(java.io.UncheckedIOException.class,() -> WorldgenStream.CHUNK.decode(input(frame)));
        }
        for (boolean applied : new boolean[]{false,true}) {
            var request = new WorldgenStream.Request(applied,1,1,2,-1,-1,3,5);
            var bytes = new ByteArrayOutputStream();
            WorldgenStream.REQUEST.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)),request);
            assertEquals(applied ? 3 : 1,bytes.toByteArray()[0]);
            assertEquals(request,WorldgenStream.REQUEST.decode(input(bytes.toByteArray())));
        }
    }

    private static StreamCodec.IO input(byte[] bytes) {
        return StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    @Test void bothPhasesRequired() throws Exception {
        var config = Set.of(WorldgenSync.Page.ID.id(),WorldgenSync.Ack.ID.id());
        var play = Set.of(WorldgenSync.Switch.ID.id(),WorldgenSync.Ready.ID.id());
        WorldgenSync.requireChannels(config,play);
        for (var id : play) assertThrows(IOException.class,() -> WorldgenSync.requireChannels(config,Set.of(id)));
        for (var id : config) assertThrows(IOException.class,() -> WorldgenSync.requireChannels(Set.of(id),play));
    }
}
