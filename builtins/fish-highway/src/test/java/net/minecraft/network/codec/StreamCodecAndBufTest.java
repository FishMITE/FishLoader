package net.minecraft.network.codec;

import net.minecraft.network.VarInt;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.ChunkCoordIntPair;
import net.minecraft.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.server.packs.repository.KnownPack;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StreamCodecAndBufTest {
    private static <T> T roundTrip(StreamCodec<StreamCodec.IO, T> codec, T value) throws IOException {
        var bytes = new ByteArrayOutputStream();
        codec.encode(StreamCodec.IO.writing(new DataOutputStream(bytes)), value);
        var in = new ByteArrayInputStream(bytes.toByteArray());
        T decoded = codec.decode(StreamCodec.IO.reading(new DataInputStream(in)));
        assertEquals(0, in.available(), "Unread trailing bytes");
        return decoded;
    }

    private static <T> T roundTripRaw(StreamCodec<StreamCodec.IO, T> codec, byte[] raw) throws IOException {
        var in = new ByteArrayInputStream(raw);
        return codec.decode(StreamCodec.IO.reading(new DataInputStream(in)));
    }

    private static <T> T roundTripRegistry(
            StreamCodec<RegistryFriendlyByteBuf, T> codec, HolderLookup.Provider provider, T value) throws IOException {
        var bytes = new ByteArrayOutputStream();
        codec.encode(new RegistryFriendlyByteBuf(new DataOutputStream(bytes), provider), value);
        var in = new ByteArrayInputStream(bytes.toByteArray());
        T decoded = codec.decode(new RegistryFriendlyByteBuf(new DataInputStream(in), provider));
        assertEquals(0, in.available(), "Unread trailing bytes");
        return decoded;
    }

    @Test
    void resourceIdentifiersUseLengthPrefixedUtf8() throws IOException {
        var name = Identifier.parse("test:file");
        assertEquals(name, roundTrip(Identifier.STREAM_CODEC, name));
        var pack = new KnownPack("test", "π", "1");
        assertEquals(pack, roundTrip(KnownPack.STREAM_CODEC, pack));
        assertEquals(pack, roundTripRaw(KnownPack.STREAM_CODEC,
                new byte[]{4, 't', 'e', 's', 't', 2, (byte) 0xcf, (byte) 0x80, 1, '1'}));
        assertThrows(IOException.class, () -> roundTripRaw(Identifier.STREAM_CODEC, new byte[]{(byte) 128, 0}));
        assertThrows(IOException.class, () -> roundTripRaw(Identifier.STREAM_CODEC, new byte[]{1, (byte) 0xff}));
    }

    private record Node(int value, Optional<Node> next) {}

    private sealed interface Msg permits Msg.Text, Msg.Num {
        String kind();
        record Text(String value) implements Msg { public String kind() { return "text"; } }
        record Num(int value) implements Msg { public String kind() { return "num"; } }
    }

    private record Tuple7(int a, int b, int c, int d, int e, int f, int g) {}
    private record Tuple12(int a, int b, int c, int d, int e, int f, int g, int h, int i, int j, int k, int l) {}

    @Test void streamCodecUnitRecursiveDispatchApplyCastAndComposite() throws IOException {
        var unit = StreamCodec.<StreamCodec.IO, String>unit("ok");
        var unitBytes = new ByteArrayOutputStream();
        unit.encode(StreamCodec.IO.writing(new DataOutputStream(unitBytes)), "ok");
        assertEquals(0, unitBytes.size());
        assertEquals("ok", unit.decode(StreamCodec.IO.reading(new DataInputStream(new ByteArrayInputStream(new byte[0])))));
        assertThrows(IOException.class, () -> unit.encode(StreamCodec.IO.writing(new DataOutputStream(new ByteArrayOutputStream())), "bad"));

        StreamCodec<StreamCodec.IO, Node> nodeCodec = StreamCodec.recursive(self -> StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Node::value,
                self.apply(ByteBufCodecs.optional()), Node::next,
                Node::new));
        var chain = new Node(1, Optional.of(new Node(2, Optional.of(new Node(3, Optional.empty())))));
        assertEquals(chain, roundTrip(nodeCodec, chain));

        StreamCodec<StreamCodec.IO, Msg> msgCodec = ByteBufCodecs.STRING_UTF8.dispatch(Msg::kind, key -> switch (key) {
            case "text" -> ByteBufCodecs.STRING_UTF8.map(Msg.Text::new, Msg.Text::value);
            case "num" -> ByteBufCodecs.VAR_INT.map(Msg.Num::new, Msg.Num::value);
            default -> null;
        });
        assertEquals(new Msg.Text("hi"), roundTrip(msgCodec, new Msg.Text("hi")));
        assertEquals(new Msg.Num(42), roundTrip(msgCodec, new Msg.Num(42)));
        var badKey = new ByteArrayOutputStream();
        ByteBufCodecs.STRING_UTF8.encode(StreamCodec.IO.writing(new DataOutputStream(badKey)), "unknown");
        assertThrows(IOException.class, () -> roundTripRaw(msgCodec, badKey.toByteArray()));

        StreamCodec<FriendlyByteBuf, Integer> cast = ByteBufCodecs.VAR_INT.cast();
        var bufBytes = new ByteArrayOutputStream();
        cast.encode(new FriendlyByteBuf(new DataOutputStream(bufBytes)), 99);
        assertEquals(99, cast.decode(new FriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(bufBytes.toByteArray())))));

        StreamCodec<StreamCodec.IO, Tuple7> c7 = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Tuple7::a, ByteBufCodecs.VAR_INT, Tuple7::b,
                ByteBufCodecs.VAR_INT, Tuple7::c, ByteBufCodecs.VAR_INT, Tuple7::d,
                ByteBufCodecs.VAR_INT, Tuple7::e, ByteBufCodecs.VAR_INT, Tuple7::f,
                ByteBufCodecs.VAR_INT, Tuple7::g, Tuple7::new);
        var v7 = new Tuple7(1, 2, 3, 4, 5, 6, 7);
        assertEquals(v7, roundTrip(c7, v7));

        StreamCodec<StreamCodec.IO, Tuple12> c12 = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Tuple12::a, ByteBufCodecs.VAR_INT, Tuple12::b,
                ByteBufCodecs.VAR_INT, Tuple12::c, ByteBufCodecs.VAR_INT, Tuple12::d,
                ByteBufCodecs.VAR_INT, Tuple12::e, ByteBufCodecs.VAR_INT, Tuple12::f,
                ByteBufCodecs.VAR_INT, Tuple12::g, ByteBufCodecs.VAR_INT, Tuple12::h,
                ByteBufCodecs.VAR_INT, Tuple12::i, ByteBufCodecs.VAR_INT, Tuple12::j,
                ByteBufCodecs.VAR_INT, Tuple12::k, ByteBufCodecs.VAR_INT, Tuple12::l,
                Tuple12::new);
        var v12 = new Tuple12(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        assertEquals(v12, roundTrip(c12, v12));
    }

    @Test void byteBufCodecsPrimitivesAndBounds() throws IOException {
        assertEquals((byte) -42, roundTrip(ByteBufCodecs.BYTE, (byte) -42));
        assertEquals((short) -12345, roundTrip(ByteBufCodecs.SHORT, (short) -12345));
        assertEquals(0, roundTrip(ByteBufCodecs.UNSIGNED_SHORT, 0));
        assertEquals(65535, roundTrip(ByteBufCodecs.UNSIGNED_SHORT, 65535));
        assertThrows(IOException.class, () -> roundTrip(ByteBufCodecs.UNSIGNED_SHORT, -1));
        assertThrows(IOException.class, () -> roundTrip(ByteBufCodecs.UNSIGNED_SHORT, 65536));

        for (long sample : new long[]{0L, 1L, 127L, 128L, -1L, Long.MIN_VALUE, Long.MAX_VALUE}) {
            assertEquals(sample, roundTrip(ByteBufCodecs.VAR_LONG, sample));
        }
        // Overlong VarLong: 0x80, 0x00
        assertThrows(IOException.class, () -> roundTripRaw(ByteBufCodecs.VAR_LONG, new byte[]{(byte) 0x80, 0x00}));
        // Overflow VarLong: 9 continuation bytes + 0x02 at shift 63
        assertThrows(IOException.class, () -> roundTripRaw(ByteBufCodecs.VAR_LONG,
                new byte[]{(byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80,
                        (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x02}));

        assertEquals(OptionalInt.empty(), roundTrip(ByteBufCodecs.OPTIONAL_VAR_INT, OptionalInt.empty()));
        assertEquals(OptionalInt.of(0), roundTrip(ByteBufCodecs.OPTIONAL_VAR_INT, OptionalInt.of(0)));
        assertEquals(OptionalInt.of(12345), roundTrip(ByteBufCodecs.OPTIONAL_VAR_INT, OptionalInt.of(12345)));
        assertThrows(IOException.class, () -> roundTrip(ByteBufCodecs.OPTIONAL_VAR_INT, OptionalInt.of(-1)));
        assertThrows(IOException.class, () -> roundTrip(ByteBufCodecs.OPTIONAL_VAR_INT, OptionalInt.of(Integer.MAX_VALUE)));

        assertEquals(3.25f, roundTrip(ByteBufCodecs.FLOAT, 3.25f));
        assertEquals(-9.5d, roundTrip(ByteBufCodecs.DOUBLE, -9.5d));

        byte[] data = {1, 2, 3, 4};
        assertArrayEquals(data, roundTrip(ByteBufCodecs.BYTE_ARRAY, data));
        var tiny = ByteBufCodecs.byteArray(2);
        assertThrows(IOException.class, () -> roundTrip(tiny, data));
        var badLen = new ByteArrayOutputStream();
        VarInt.write(new DataOutputStream(badLen), 3);
        assertThrows(IOException.class, () -> roundTripRaw(tiny, badLen.toByteArray()));
    }

    @Test void byteBufCodecsCombinatorsAndLengthPrefixed() throws IOException {
        assertEquals(Optional.of(5), roundTrip(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.optional()), Optional.of(5)));
        assertEquals(Optional.empty(), roundTrip(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.optional()), Optional.empty()));

        var listCodec = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list());
        assertEquals(List.of(1, 2, 3), roundTrip(listCodec, List.of(1, 2, 3)));
        var boundedList = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(2));
        assertThrows(IOException.class, () -> roundTrip(boundedList, List.of(1, 2, 3)));

        var setCodec = ByteBufCodecs.collection(LinkedHashSet::new, ByteBufCodecs.STRING_UTF8, 4);
        assertEquals(new LinkedHashSet<>(List.of("a", "b")), roundTrip(setCodec, new LinkedHashSet<>(List.of("a", "b"))));

        var mapCodec = ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT, 4);
        var map = new LinkedHashMap<String, Integer>();
        map.put("one", 1);
        map.put("two", 2);
        assertEquals(map, roundTrip(mapCodec, map));

        var eitherCodec = ByteBufCodecs.either(ByteBufCodecs.VAR_INT, ByteBufCodecs.STRING_UTF8);
        assertEquals(Either.left(7), roundTrip(eitherCodec, Either.left(7)));
        assertEquals(Either.right("seven"), roundTrip(eitherCodec, Either.right("seven")));

        var dirs = Direction.values();
        var mapper = ByteBufCodecs.idMapper(id -> id >= 0 && id < dirs.length ? dirs[id] : null, Direction::ordinal);
        assertEquals(Direction.WEST, roundTrip(mapper, Direction.WEST));
        var badId = new ByteArrayOutputStream();
        VarInt.write(new DataOutputStream(badId), 99);
        assertThrows(IOException.class, () -> roundTripRaw(mapper, badId.toByteArray()));

        var prefixed = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.lengthPrefixed(16));
        assertEquals("hello", roundTrip(prefixed, "hello"));
        assertThrows(IOException.class, () -> roundTrip(prefixed, "12345678901234567"));

        // Inner IllegalArgumentException must propagate instead of being swallowed as IOException.
        StreamCodec<StreamCodec.IO, String> throwing = StreamCodec.of(
                (buf, s) -> { throw new IllegalArgumentException("inner bug"); },
                buf -> "");
        var wrappedThrowing = throwing.apply(ByteBufCodecs.lengthPrefixed(16));
        var thrown = assertThrows(IllegalArgumentException.class, () -> roundTrip(wrappedThrowing, "x"));
        assertEquals("inner bug", thrown.getMessage());

        // Trailing bytes inside length-prefixed frame must fail.
        var trailing = new ByteArrayOutputStream();
        var inner = new ByteArrayOutputStream();
        ByteBufCodecs.STRING_UTF8.encode(StreamCodec.IO.writing(new DataOutputStream(inner)), "ok");
        inner.write(0x7F);
        VarInt.write(new DataOutputStream(trailing), inner.size());
        trailing.write(inner.toByteArray());
        assertThrows(IOException.class, () -> roundTripRaw(prefixed, trailing.toByteArray()));

        // FriendlyByteBuf subtype preservation.
        StreamCodec<FriendlyByteBuf, String> fbbCodec = StreamCodec.of(
                (buf, s) -> buf.writeUtf(s), FriendlyByteBuf::readUtf);
        var fbbPrefixed = fbbCodec.apply(ByteBufCodecs.lengthPrefixed(32));
        var fbbBytes = new ByteArrayOutputStream();
        fbbPrefixed.encode(new FriendlyByteBuf(new DataOutputStream(fbbBytes)), "friendly");
        assertEquals("friendly", fbbPrefixed.decode(
                new FriendlyByteBuf(new DataInputStream(new ByteArrayInputStream(fbbBytes.toByteArray())))));

        // fromCodec JSON fallback.
        var jsonCodec = ByteBufCodecs.fromCodec(Codec.INT);
        assertEquals(2026, roundTrip(jsonCodec, 2026));
    }

    @Test void byteBufCodecsRegistryHolderAndLengthPrefixedRegistryAccess() throws IOException {
        ResourceKey<Registry<String>> regKey = ResourceKey.createRegistryKey(Identifier.parse("test:things"));
        var reg = new MappedRegistry<>(regKey);
        var otherReg = new MappedRegistry<>(regKey);
        Identifier alphaId = Identifier.parse("test:alpha");
        Identifier betaId = Identifier.parse("test:beta");
        Registry.register(reg, alphaId, "ALPHA");
        Registry.register(reg, betaId, "BETA");
        Registry.register(otherReg, alphaId, "ALPHA");
        reg.freeze();
        otherReg.freeze();

        var provider = HolderLookup.Provider.create(reg);
        var alphaHolder = reg.get(alphaId).orElseThrow();
        var foreignHolder = otherReg.get(alphaId).orElseThrow();

        var regCodec = ByteBufCodecs.registry(regKey);
        assertEquals("ALPHA", roundTripRegistry(regCodec, provider, "ALPHA"));
        assertThrows(IOException.class, () -> roundTripRegistry(regCodec, provider, "MISSING"));

        var holderRegCodec = ByteBufCodecs.holderRegistry(regKey);
        assertSame(alphaHolder, roundTripRegistry(holderRegCodec, provider, alphaHolder));
        assertThrows(IOException.class, () -> roundTripRegistry(holderRegCodec, provider, Holder.direct("DIRECT")));
        assertThrows(IOException.class, () -> roundTripRegistry(holderRegCodec, provider, foreignHolder));

        var holderCodec = ByteBufCodecs.holder(regKey, ByteBufCodecs.STRING_UTF8);
        assertSame(alphaHolder, roundTripRegistry(holderCodec, provider, alphaHolder));
        Holder<String> direct = roundTripRegistry(holderCodec, provider, Holder.direct("INLINE"));
        assertEquals(Holder.Kind.DIRECT, direct.kind());
        assertEquals("INLINE", direct.value());
        assertThrows(IOException.class, () -> roundTripRegistry(holderCodec, provider, foreignHolder));

        // lengthPrefixed preserves RegistryFriendlyByteBuf and its registryAccess().
        var prefixedHolder = holderRegCodec.apply(ByteBufCodecs.lengthPrefixed(64));
        assertSame(alphaHolder, roundTripRegistry(prefixedHolder, provider, alphaHolder));
    }

    @Test void uuidResourceKeyAndTagKeyCodecs() throws IOException {
        UUID uuid = UUID.fromString("12345678-9abc-4def-8012-3456789abcde");
        assertEquals(uuid, roundTrip(UUIDUtil.STREAM_CODEC, uuid));
        assertArrayEquals(uuid.toString().getBytes(),
                UUIDUtil.STRING_CODEC.encodeStart(JsonOps.INSTANCE, uuid).getOrThrow().getAsString().getBytes());
        assertEquals(uuid, UUIDUtil.CODEC.parse(JsonOps.INSTANCE,
                UUIDUtil.CODEC.encodeStart(JsonOps.INSTANCE, uuid).getOrThrow()).getOrThrow());
        assertEquals(uuid, UUIDUtil.LENIENT_CODEC.parse(JsonOps.INSTANCE,
                UUIDUtil.STRING_CODEC.encodeStart(JsonOps.INSTANCE, uuid).getOrThrow()).getOrThrow());
        assertTrue(UUIDUtil.STRING_CODEC.parse(JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("\"not-a-uuid\"")).error().isPresent());
        assertEquals(uuid, UUIDUtil.uuidFromIntArray(UUIDUtil.uuidToIntArray(uuid)));

        ResourceKey<Registry<String>> regA = ResourceKey.createRegistryKey(Identifier.parse("test:a"));
        ResourceKey<Registry<String>> regB = ResourceKey.createRegistryKey(Identifier.parse("test:b"));
        ResourceKey<String> keyA = ResourceKey.create(regA, Identifier.parse("test:one"));
        ResourceKey<String> keyB = ResourceKey.create(regB, Identifier.parse("test:one"));
        assertEquals(keyA, roundTrip(ResourceKey.streamCodec(regA), keyA));
        assertThrows(IOException.class, () -> roundTrip(ResourceKey.streamCodec(regA), keyB));

        TagKey<String> tagA = TagKey.create(regA, Identifier.parse("test:group"));
        TagKey<String> tagB = TagKey.create(regB, Identifier.parse("test:group"));
        assertEquals(tagA, roundTrip(TagKey.streamCodec(regA), tagA));
        assertThrows(IOException.class, () -> roundTrip(TagKey.streamCodec(regA), tagB));
    }

    @Test void friendlyByteBufHelpersAndWrongDirection() throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new FriendlyByteBuf(new DataOutputStream(bytes));
        ResourceKey<Registry<String>> regKey = ResourceKey.createRegistryKey(Identifier.parse("test:r"));
        UUID uuid = UUID.randomUUID();
        Instant now = Instant.ofEpochMilli(1700000000123L);
        BitSet bits = BitSet.valueOf(new long[]{0x10101L, 0xFFL});

        out.writeBoolean(true);
        out.writeByte(-5);
        out.writeShort(-123);
        out.writeInt(456789);
        out.writeLong(-9876543210L);
        out.writeFloat(1.5f);
        out.writeDouble(2.75d);
        out.writeVarLong(-77L);
        out.writeUtf("abc", 10);
        out.writeByteArray(new byte[]{9, 8, 7});
        out.writeVarIntArray(new int[]{10, 20, 30});
        out.writeLongArray(new long[]{100L, -200L});
        out.writeBitSet(bits);
        out.writeUUID(uuid);
        out.writeInstant(now);
        out.writeEnum(Direction.NORTH);
        out.writeResourceKey(ResourceKey.create(regKey, Identifier.parse("test:item")));
        out.writeOptional(Optional.of("opt"), (b, s) -> b.writeUtf(s));
        out.writeOptional(Optional.<String>empty(), (b, s) -> b.writeUtf(s));
        out.writeNullable("nn", (b, s) -> b.writeUtf(s));
        out.writeNullable((String) null, (b, s) -> b.writeUtf(s));
        out.writeCollection(List.of("x", "y"), (b, s) -> b.writeUtf(s));
        var map = new LinkedHashMap<String, Integer>();
        map.put("k", 9);
        out.writeMap(map, (b, s) -> b.writeUtf(s), FriendlyByteBuf::writeVarInt);
        out.writeEither(Either.right("r"), FriendlyByteBuf::writeVarInt, (b, s) -> b.writeUtf(s));

        var raw = new ByteArrayInputStream(bytes.toByteArray());
        var in = new FriendlyByteBuf(new DataInputStream(raw));
        assertTrue(in.readBoolean());
        assertEquals((byte) -5, in.readByte());
        assertEquals((short) -123, in.readShort());
        assertEquals(456789, in.readInt());
        assertEquals(-9876543210L, in.readLong());
        assertEquals(1.5f, in.readFloat());
        assertEquals(2.75d, in.readDouble());
        assertEquals(-77L, in.readVarLong());
        assertEquals("abc", in.readUtf(10));
        assertArrayEquals(new byte[]{9, 8, 7}, in.readByteArray());
        assertArrayEquals(new int[]{10, 20, 30}, in.readVarIntArray());
        assertArrayEquals(new long[]{100L, -200L}, in.readLongArray());
        assertEquals(bits, in.readBitSet());
        assertEquals(uuid, in.readUUID());
        assertEquals(now, in.readInstant());
        assertEquals(Direction.NORTH, in.readEnum(Direction.class));
        assertEquals(ResourceKey.create(regKey, Identifier.parse("test:item")), in.readResourceKey(regKey));
        assertEquals(Optional.of("opt"), in.readOptional(FriendlyByteBuf::readUtf));
        assertEquals(Optional.empty(), in.readOptional(FriendlyByteBuf::readUtf));
        assertEquals("nn", in.readNullable(FriendlyByteBuf::readUtf));
        assertNull(in.readNullable(FriendlyByteBuf::readUtf));
        assertEquals(List.of("x", "y"), in.readList(FriendlyByteBuf::readUtf));
        assertEquals(map, in.readMap(LinkedHashMap::new, FriendlyByteBuf::readUtf, FriendlyByteBuf::readVarInt));
        assertEquals(Either.right("r"), in.readEither(FriendlyByteBuf::readVarInt, FriendlyByteBuf::readUtf));
        assertEquals(0, raw.available());

        // Wrong direction throws IOException, never NPE.
        assertThrows(IOException.class, out::readInt);
        assertThrows(IOException.class, () -> in.writeInt(1));
        assertThrows(IOException.class, () -> out.writeUtf("12345", 3));
    }

    @Test void gameAndNeoForgeStreamCodecs() throws IOException {
        assertSame(Unit.INSTANCE, roundTrip(Unit.STREAM_CODEC, Unit.INSTANCE));
        assertSame(Unit.INSTANCE, roundTrip(NeoForgeStreamCodecs.UNIT, Unit.INSTANCE));

        var pos = new BlockPos(-1234, 64, 5678);
        assertEquals(pos, roundTrip(BlockPos.STREAM_CODEC, pos));

        var sec = new SectionPos(-12, 3, 45);
        assertEquals(sec, roundTrip(SectionPos.STREAM_CODEC, sec));

        var gpos = new GlobalPos(Identifier.parse("minecraft:overworld"), pos);
        assertEquals(gpos, roundTrip(GlobalPos.STREAM_CODEC, gpos));
        var gposJson = GlobalPos.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, gpos).getOrThrow().getAsJsonObject();
        assertTrue(gposJson.get("pos").isJsonArray());
        assertEquals(3, gposJson.getAsJsonArray("pos").size());
        assertEquals(gpos, GlobalPos.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, gposJson).getOrThrow());

        for (Direction dir : Direction.values()) {
            assertEquals(dir, roundTrip(Direction.STREAM_CODEC, dir));
        }
        var badDir = new ByteArrayOutputStream();
        VarInt.write(new DataOutputStream(badDir), 6);
        assertThrows(IOException.class, () -> roundTripRaw(Direction.STREAM_CODEC, badDir.toByteArray()));

        var chunk = new ChunkCoordIntPair(-7, 42);
        assertEquals(chunk, roundTrip(NeoForgeStreamCodecs.CHUNK_POS, chunk));

        var tag = new NBTTagCompound();
        tag.setString("name", "fish");
        tag.setInteger("count", 196);
        NBTTagCompound readTag = roundTrip(NeoForgeStreamCodecs.COMPOUND_TAG, tag);
        assertEquals("fish", readTag.getString("name"));
        assertEquals(196, readTag.getInteger("count"));
        assertTrue(roundTrip(NeoForgeStreamCodecs.OPTIONAL_COMPOUND_TAG, Optional.of(tag)).isPresent());
        assertTrue(roundTrip(NeoForgeStreamCodecs.OPTIONAL_COMPOUND_TAG, Optional.empty()).isEmpty());

        var tinyTag = NeoForgeStreamCodecs.compoundTag(4);
        assertThrows(IOException.class, () -> roundTrip(tinyTag, tag));

        var enumCodec = NeoForgeStreamCodecs.enumCodec(Direction.class);
        assertEquals(Direction.SOUTH, roundTrip(enumCodec, Direction.SOUTH));
        assertThrows(IOException.class, () -> roundTripRaw(enumCodec, badDir.toByteArray()));

        var calls = new AtomicInteger();
        var lazy = NeoForgeStreamCodecs.lazy(() -> {
            calls.incrementAndGet();
            return ByteBufCodecs.VAR_INT;
        });
        assertEquals(0, calls.get());
        assertEquals(77, roundTrip(lazy, 77));
        assertEquals(78, roundTrip(lazy, 78));
        assertEquals(1, calls.get());

        var unchecked = NeoForgeStreamCodecs.<StreamCodec.IO, String>uncheckedUnit("default");
        var uBytes = new ByteArrayOutputStream();
        unchecked.encode(StreamCodec.IO.writing(new DataOutputStream(uBytes)), "ignored");
        assertEquals(0, uBytes.size());
        assertEquals("default", roundTripRaw(unchecked, new byte[0]));

        var nfEither = NeoForgeStreamCodecs.either(ByteBufCodecs.VAR_INT, ByteBufCodecs.STRING_UTF8);
        assertEquals(Either.left(12), roundTrip(nfEither, Either.left(12)));

        var nf7 = NeoForgeStreamCodecs.composite(
                ByteBufCodecs.VAR_INT, Tuple7::a, ByteBufCodecs.VAR_INT, Tuple7::b,
                ByteBufCodecs.VAR_INT, Tuple7::c, ByteBufCodecs.VAR_INT, Tuple7::d,
                ByteBufCodecs.VAR_INT, Tuple7::e, ByteBufCodecs.VAR_INT, Tuple7::f,
                ByteBufCodecs.VAR_INT, Tuple7::g, Tuple7::new);
        assertEquals(new Tuple7(7, 6, 5, 4, 3, 2, 1), roundTrip(nf7, new Tuple7(7, 6, 5, 4, 3, 2, 1)));
    }
}
