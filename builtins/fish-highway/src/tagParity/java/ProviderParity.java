import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.data.tags.BlockItemTagsProvider;
import net.minecraft.data.tags.TagAppender;
import net.minecraft.references.BlockItemId;
import net.minecraft.tags.BlockItemTagId;
import net.minecraft.tags.TagBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

public class ProviderParity {
    static final ResourceKey<Registry<String>> TYPE = ResourceKey.createRegistryKey(Identifier.parse("minecraft:sample"));
    static final TagKey<String> PARENT = TagKey.create(TYPE, Identifier.parse("demo:parent"));
    static final TagKey<String> CHILD = TagKey.create(TYPE, Identifier.parse("demo:child"));

    private static final class Pair extends BlockItemTagsProvider {
        Pair(java.util.function.Function<BlockItemTagId, CombinedAppender> supplier) { super(supplier); }
        protected void run() {
            var element = BlockItemId.create("ore", "ingot");
            var nested = BlockItemTagId.create("rocks", "metals");
            tag(BlockItemTagId.create("blocks", "items")).replace().add(element)
                    .addOptionalTag(nested).addAllOptional(java.util.List.of(BlockItemId.create("stone", "dust")))
                    .remove(element, BlockItemId.create("air")).removeTag(nested);
        }
    }

    private static String paired(boolean blocks) {
        var builder = TagBuilder.create();
        var ids = new java.util.ArrayList<Identifier>();
        new Pair(id -> {
            ids.add(blocks ? id.block().location() : id.item().location());
            return blocks ? BlockItemTagsProvider.wrapForBlocks(TagAppender.forBuilder(builder))
                    : BlockItemTagsProvider.wrapForItems(TagAppender.forBuilder(builder));
        }).run();
        return ids + " " + builder.shouldReplace() + " " + builder.build() + " " + builder.getRemoveEntries().toList();
    }

    private static void readOtherOutput(Path path) throws Exception {
        var pack = TagParity.resource("generated", Files.readString(path));
        var parent = TagParity.resource("base", "{\"values\":[\"demo:entry\"]}");
        var manager = (net.minecraft.server.packs.resources.ResourceManager) java.lang.reflect.Proxy.newProxyInstance(
                ProviderParity.class.getClassLoader(), new Class[]{net.minecraft.server.packs.resources.ResourceManager.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("listResourceStacks")) throw new AssertionError(method);
                    return java.util.Map.of(
                            Identifier.parse("demo:tags/sample/parent.json"), java.util.List.of(parent),
                            Identifier.parse("demo:tags/sample/child.json"), java.util.List.of(pack));
                });
        var loader = new net.minecraft.tags.TagLoader<Identifier>((id, required) ->
                id.getPath().equals("optional") ? java.util.Optional.empty() : java.util.Optional.of(id), "tags/sample");
        var result = loader.build(loader.load(manager));
        if (!java.util.List.of(Identifier.parse("other:allowed")).equals(result.get(CHILD.location())))
            throw new AssertionError(result);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 1) {
            readOtherOutput(Path.of(args[0]));
            return;
        }
        var registry = new MappedRegistry<>(TYPE, com.mojang.serialization.Lifecycle.stable());
        var entry = ResourceKey.create(TYPE, Identifier.parse("demo:entry"));
        registry.register(entry, "entry", RegistrationInfo.BUILT_IN);
        registry.freeze();
        var lookup = CompletableFuture.completedFuture(HolderLookup.Provider.create(Stream.of(registry)));
        var output = new PackOutput(Path.of("generated")).withModId("demo");
        if (!output.getModIdOrThrow().equals("demo")) throw new AssertionError("Lost mod ID");
        var parent = new TagsProvider<String>(output, TYPE, lookup) {
            protected void addTags(HolderLookup.Provider registries) { tag(PARENT).add(entry); }
            protected Path getPath(Identifier id) { return null; }
        };
        var child = new TagsProvider<String>(output, TYPE, lookup, parent.contentsGetter()) {
            protected void addTags(HolderLookup.Provider registries) {
                tag(CHILD, true).addTag(PARENT).addOptional(ResourceKey.create(TYPE, Identifier.parse("demo:optional")))
                        .add(ResourceKey.create(TYPE, Identifier.parse("other:allowed"))).remove(entry).remove(PARENT);
            }
        };
        var future = child.run(CachedOutput.NO_CACHE);
        if (future.isDone()) throw new AssertionError("parent not ready");
        parent.run(CachedOutput.NO_CACHE).join();
        future.join();
        var paths = output.createRegistryTagsPathProvider(TYPE);
        if (Files.exists(paths.json(PARENT.location()))) throw new AssertionError("wrote parent");
        var path = paths.json(CHILD.location());
        var json = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        try (var out = Files.newBufferedWriter(Path.of("results.txt"), java.nio.file.StandardOpenOption.APPEND)) {
            out.write(paired(true) + "\n" + paired(false) + "\n");
            out.write(output.getOutputFolder().relativize(path) + " " + new java.util.TreeMap<>(json.asMap()) + "\n");
            for (boolean remove : new boolean[]{false, true}) {
                var invalid = new TagsProvider<String>(output, TYPE, lookup) {
                    protected void addTags(HolderLookup.Provider registries) {
                        var missing = ResourceKey.create(TYPE, Identifier.parse("demo:missing"));
                        if (remove) tag(CHILD).remove(missing);
                        else tag(CHILD).add(missing);
                    }
                    protected Path getPath(Identifier id) { return null; }
                };
                try {
                    invalid.run(CachedOutput.NO_CACHE).join();
                    throw new AssertionError("accepted missing same-namespace entry");
                } catch (CompletionException expected) {
                    if (!(expected.getCause() instanceof IllegalArgumentException)) throw expected;
                    out.write(expected.getCause().toString() + "\n");
                }
            }
        }
    }
}
