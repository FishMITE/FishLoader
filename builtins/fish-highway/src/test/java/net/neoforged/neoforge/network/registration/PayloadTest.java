package net.neoforged.neoforge.network.registration;

import java.io.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PayloadTest {
    record Query(int sequence, Identifier key) implements CustomPacketPayload {
        static final Type<Query> TYPE = new Type<>(Identifier.parse("test:query"));
        static final StreamCodec<RegistryFriendlyByteBuf, Query> CODEC = StreamCodec.composite(
                ByteBufCodecs.IO_VAR_INT, Query::sequence, Identifier.IO_CODEC, Query::key, Query::new);
        public Type<Query> type() { return TYPE; }
    }

    @Test void roundTrip() throws IOException {
        var bytes = new ByteArrayOutputStream();
        var value = new Query(300, Query.TYPE.id());
        Query.CODEC.encode(new RegistryFriendlyByteBuf(new DataOutputStream(bytes), HolderLookup.Provider.EMPTY), value);
        var input = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(value, Query.CODEC.decode(new RegistryFriendlyByteBuf(input, HolderLookup.Provider.EMPTY)));
        assertEquals(0, input.available());
        var list = ByteBufCodecs.list(ByteBufCodecs.IO_VAR_INT, 1);
        assertThrows(java.io.UncheckedIOException.class, () -> list.decode(StreamCodec.IO.reading(
                new DataInputStream(new ByteArrayInputStream(new byte[]{2})))));
    }

    @Test void clientBindingAndFreeze() {
        var registry = new NetworkRegistry();
        var event = new RegisterPayloadHandlersEvent(registry.open("test", false));
        assertThrows(IllegalArgumentException.class, () -> event.registrar(" "));
        var registrar = event.registrar("1");
        registrar.optional().versioned("2").playToClient(Query.TYPE, Query.CODEC);
        var other = new CustomPacketPayload.Type<Query>(Identifier.parse("other:query"));
        registrar.playToServer(other, Query.CODEC, (q, c) -> {});
        var client = new RegisterClientPayloadHandlersEvent(registry.open("test", true));
        assertThrows(IllegalStateException.class, () -> registrar.playToClient(other, Query.CODEC));
        assertThrows(IllegalArgumentException.class, () -> client.register(other, (q, c) -> {}));
        client.register(Query.TYPE, (q, c) -> {});
        assertThrows(IllegalArgumentException.class, () -> client.register(Query.TYPE, (q, c) -> {}));
        var entries = registry.freeze(true);
        assertThrows(IllegalStateException.class, () -> client.register(Query.TYPE, (q, c) -> {}));
        assertEquals("2", entries.get(Query.TYPE.id()).version());
        assertTrue(entries.get(Query.TYPE.id()).optional());
        assertFalse(entries.get(other.id()).optional());
        assertEquals("1", entries.get(other.id()).version());
        assertThrows(UnsupportedOperationException.class, entries::clear);
    }

    @Test void commonIsAtomicAndClientBindingCoversBothPhases() {
        var registry = new NetworkRegistry();
        var registrar = new PayloadRegistrar(registry.open("test", false), "1");
        StreamCodec<StreamCodec.IO, Query> codec = StreamCodec.composite(
                ByteBufCodecs.IO_VAR_INT, Query::sequence, Identifier.IO_CODEC, Query::key, Query::new);
        registrar.playToClient(Query.TYPE, codec);
        assertThrows(IllegalArgumentException.class, () -> registrar.commonToClient(Query.TYPE, codec));
        registrar.configurationToClient(Query.TYPE, codec);
        var common = new CustomPacketPayload.Type<Query>(Identifier.parse("test:common"));
        registrar.commonToClient(common, codec);
        assertThrows(IllegalArgumentException.class, () -> registrar.configurationToClient(common, codec));
        assertThrows(IllegalArgumentException.class, () -> registrar.playToClient(common, codec));
        var client = new RegisterClientPayloadHandlersEvent(registry.open("test", true));
        client.register(Query.TYPE, (q, ctx) -> {});
        client.register(common, (q, ctx) -> {});
        assertEquals(2, registry.freeze(true).size());
    }

    @Test void duplicateAndMissingHandler() {
        var registry = new NetworkRegistry();
        new PayloadRegistrar(registry.open("first", false), "1").playToClient(Query.TYPE, Query.CODEC);
        var second = new PayloadRegistrar(registry.open("second", false), "1");
        var ex = assertThrows(IllegalArgumentException.class, () -> second.playToClient(Query.TYPE, Query.CODEC));
        assertTrue(ex.getMessage().contains("first and second"));
        assertEquals(1, registry.freeze(false).size());
        assertThrows(IllegalStateException.class, () -> registry.freeze(true));
    }
}
