import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagNetworkSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.holdersets.*;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagBuilder;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.tags.TagLoader.EntryWithSource;

/** Compile and run unchanged against each implementation in a separate JVM. */
public final class TagParity {
    private static Identifier id(String name) {
        return Identifier.parse("demo:" + name);
    }

    private static EntryWithSource add(TagEntry entry) {
        return new EntryWithSource(entry, "base");
    }

    static Resource resource(String name, String json) {
        var pack = (PackResources) java.lang.reflect.Proxy.newProxyInstance(TagParity.class.getClassLoader(),
                new Class[]{PackResources.class}, (proxy, method, args) -> {
                    if (method.getName().equals("packId")) return name;
                    throw new AssertionError(method);
                });
        return new Resource(pack, () -> new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static ResourceManager stack(Resource... layers) {
        return (ResourceManager) java.lang.reflect.Proxy.newProxyInstance(TagParity.class.getClassLoader(),
                new Class[]{ResourceManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("listResourceStacks"))
                        return Map.of(id(args[0] + "/group.json"), List.of(layers));
                    throw new AssertionError(method);
                });
    }

    private static void bindings(java.io.PrintStream report) throws java.io.IOException {
        var name = ResourceKey.<String>createRegistryKey(id("registry"));
        var registry = ParityBuffer.registry(name);
        var key = TagKey.create(name, id("group"));
        var runtime = TagKey.create(name, id("runtime"));
        var pre = registry.createRegistrationLookup().getOrThrow(key);
        var first = registry.register(ResourceKey.create(name, id("a")), "a", RegistrationInfo.BUILT_IN);
        var second = registry.register(ResourceKey.create(name, id("b")), "b", RegistrationInfo.BUILT_IN);
        report.println("unbound=" + !pre.isBound());
        registry.bindTags(Map.of(key, List.of(first)));
        registry.freeze();
        var pending = registry.prepareTagReload(new TagLoader.LoadResult<>(name,
                Map.of(key, List.of(second), runtime, List.of(first))));
        var retained = pending.lookup().getOrThrow(runtime);
        report.println("prepare=" + (pre == pending.lookup().getOrThrow(key)) + "/" + first.is(key)
                + "/" + retained.isBound() + "/" + registry.get(runtime).isEmpty());
        pre.addInvalidationListener(() -> report.println("invalidate=" + pre.get(0).value() + "/" + first.is(key)));
        pending.apply();
        report.println("apply=" + pre.get(0).value() + "/" + first.is(key) + "/" + first.is(runtime));
        registry.prepareTagReload(new TagLoader.LoadResult<>(name, Map.of(runtime, List.of(second)))).apply();
        report.println("retained=" + (retained != registry.getOrThrow(runtime)) + "/" + retained.get(0).value()
                + "/" + retained.contains(second) + "/" + registry.get(key).isEmpty());
        report.println("empty=" + TagLoader.loadTagsForExistingRegistries(ResourceManager.Empty.INSTANCE,
                new RegistryAccess.ImmutableRegistryAccess(List.of(registry))).size());
        var foreign = new MappedRegistry<>(name, com.mojang.serialization.Lifecycle.stable());
        foreign.freeze();
        try {
            foreign.prepareTagReload(new TagLoader.LoadResult<>(name, Map.of(key, List.of(first)))).apply();
            throw new AssertionError("Foreign holder accepted");
        } catch (IllegalStateException expected) {
            report.println("foreign=" + expected.getClass().getSimpleName());
        }
        var access = new RegistryAccess.ImmutableRegistryAccess(List.of(registry));
        var codec = TagKey.streamCodec(name);
        var sets = ByteBufCodecs.holderSet(name);
        var payload = new TagNetworkSerialization.NetworkPayload(Map.of(id("group"), IntList.of(1, 130, 0)));
        var packet = new ClientboundUpdateTagsPacket(Map.of(name, payload));
        var nested = new AndHolderSet<>(registry.getCompleteHolderSetOrThrow(),
                new OrHolderSet<>(new NotHolderSet<>(registry, HolderSet.direct(first)), registry.getOrThrow(runtime)));
        var file = Path.of("packet.bin");
        try (var out = new ParityBuffer(access, new byte[0], ConnectionType.NEOFORGE)) {
            codec.encode(out.buffer, key);
            TagNetworkSerialization.NetworkPayload.STREAM_CODEC.encode(out.buffer, payload);
            ClientboundUpdateTagsPacket.STREAM_CODEC.encode(out.buffer, packet);
            sets.encode(out.buffer, HolderSet.empty());
            sets.encode(out.buffer, HolderSet.direct(second, first));
            sets.encode(out.buffer, registry.getOrThrow(runtime));
            sets.encode(out.buffer, nested);
            report.println(java.util.HexFormat.of().formatHex(out.bytes()));
            if (!Files.exists(file)) Files.write(file, out.bytes());
        }
        try (var in = new ParityBuffer(access, Files.readAllBytes(file), ConnectionType.NEOFORGE)) {
            report.println("interned=" + (key == codec.decode(in.buffer)));
            var decoded = TagNetworkSerialization.NetworkPayload.STREAM_CODEC.decode(in.buffer);
            report.println(decoded.resolve(registry).tags().get(key).stream().map(Holder::value).toList());
            var received = ClientboundUpdateTagsPacket.STREAM_CODEC.decode(in.buffer);
            if (!payload.equals(received.tags().get(name))) throw new AssertionError("Packet mismatch");
            report.println("packet=" + received.tags().get(name).resolve(registry).tags().get(key).stream().map(Holder::value).toList());
            if (sets.decode(in.buffer).size() != 0
                    || !sets.decode(in.buffer).stream().toList().equals(List.of(second, first))
                    || sets.decode(in.buffer) != registry.getOrThrow(runtime)) throw new AssertionError("Holder set mismatch");
            var read = sets.decode(in.buffer);
            if (!(read instanceof AndHolderSet<String> and) || !and.stream().toList().equals(List.of(second))
                    || !(and.getComponents().get(0) instanceof AnyHolderSet<?>)
                    || !(and.getComponents().get(1) instanceof OrHolderSet<String> or)
                    || !(or.getComponents().get(0) instanceof NotHolderSet<?>)
                    || or.getComponents().get(1) != registry.getOrThrow(runtime)
                    || in.remaining() != 0) throw new AssertionError("Custom holder set mismatch");
        }
        try (var out = new ParityBuffer(access, new byte[0], ConnectionType.OTHER)) {
            sets.encode(out.buffer, nested);
            if (!java.util.Arrays.equals(out.bytes(), new byte[]{2, 1})) throw new AssertionError("Vanilla projection");
        }
    }

    public static void main(String[] args) throws java.io.IOException {
        var report = new java.io.PrintStream(args[0], java.nio.charset.StandardCharsets.UTF_8);
        for (var type : List.of(TagKey.class, TagEntry.class, TagBuilder.class, TagFile.class, TagLoader.class, Identifier.class, MappedRegistry.class, HolderSet.class, Resource.class, TagNetworkSerialization.class,
                ByteBufCodecs.class, AnyHolderSet.class, AndHolderSet.class, OrHolderSet.class, NotHolderSet.class)) {
            System.err.println(type.getName() + " " + type.getProtectionDomain().getCodeSource().getLocation());
        }
        var registry = ResourceKey.createRegistryKey(id("registry"));
        var key = TagKey.create(registry, id("group"));
        report.println(key + " interned=" + (key == TagKey.create(registry, key.location())));
        var builder = TagBuilder.create().replace().addElement(id("a")).addOptionalElement(id("b"))
                .addTag(id("child")).addOptionalTag(id("missing")).removeElement(id("a")).removeTag(id("child"));
        var file = new TagFile(builder.build(), builder.shouldReplace(), builder.getRemoveEntries().toList());
        var json = TagFile.CODEC.encodeStart(JsonOps.INSTANCE, file).getOrThrow();
        report.println(json);
        report.println(TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());

        var loader = new TagLoader<Identifier>((name, required) ->
                name.equals(id("missing")) ? Optional.empty() : Optional.of(name), "tags/demo/registry");
        var entries = new HashMap<Identifier, List<EntryWithSource>>();
        var a = add(TagEntry.element(id("a")));
        var b = add(TagEntry.element(id("b")));
        entries.put(id("child"), List.of(a, b, a));
        entries.put(id("group"), List.of(add(TagEntry.tag(id("child"))),
                new EntryWithSource(TagEntry.optionalElement(id("a")), "remove", true), a));
        entries.put(id("bad"), List.of(add(TagEntry.element(id("missing")))));
        entries.put(id("self"), List.of(add(TagEntry.optionalTag(id("self"))), a));
        entries.put(id("first"), List.of(add(TagEntry.tag(id("second"))), b));
        entries.put(id("second"), List.of(add(TagEntry.optionalTag(id("first"))), a));
        entries.put(id("left"), List.of(add(TagEntry.tag(id("right")))));
        entries.put(id("right"), List.of(add(TagEntry.tag(id("left")))));
        report.println(new TreeMap<>(loader.build(entries)));
        var stack = stack(resource("low", "{\"values\":[\"demo:a\"]}"),
                resource("middle", "{\"replace\":true,\"values\":[\"demo:b\",\"demo:a\"]}"),
                resource("top", "{\"values\":[],\"remove\":[\"demo:b\",\"demo:missing\"]}"));
        var layers = loader.load(stack);
        report.println(layers);
        report.println(loader.build(layers));
        bindings(report);
        report.close();
    }
}
