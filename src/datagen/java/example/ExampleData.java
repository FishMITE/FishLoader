package example;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import org.moddedmite.fishloader.builtin.datagen.game.DataEntrypoint;

public final class ExampleData implements DataEntrypoint {
    private record Alias(Holder<String> target) {}
    private static final ResourceKey<Registry<String>> VALUES = ResourceKey.createRegistryKey(Identifier.parse("example:values"));
    private static final ResourceKey<Registry<Alias>> LINKS = ResourceKey.createRegistryKey(Identifier.parse("example:links"));
    private static final ResourceKey<String> VALUE = ResourceKey.create(VALUES,Identifier.parse("example:base"));
    private static final ResourceKey<Alias> LINK = ResourceKey.create(LINKS,Identifier.parse("example:alias"));

    public String modId() { return "example"; }
    public void bootstrap(RegistrySetBuilder builder) {
        WorldgenData.bootstrap(builder);
        builder.add(LINKS,ctx -> ctx.register(LINK,new Alias(ctx.lookup(VALUES).getOrThrow(VALUE))))
                .add(VALUES,ctx -> ctx.register(VALUE,"base"));
    }
    public void gatherData(GatherDataEvent.Server event) {
        WorldgenData.gather(event);
        var lookup = event.getLookupProvider().join();
        var target = lookup.lookupOrThrow(LINKS).getOrThrow(LINK).value().target();
        var json = new JsonObject();
        json.add("target",RegistryFixedCodec.create(VALUES).encodeStart(lookup.jsonOps(),target).getOrThrow());
        event.createProvider(out -> new FileProvider(out.createPathProvider(PackOutput.Target.DATA_PACK,"links")
                .json(LINK.identifier()),json));
    }
    public void gatherData(GatherDataEvent.Client event) {
        var json = new JsonObject();
        json.addProperty("example.base","Base");
        event.createProvider(out -> new FileProvider(out.createPathProvider(PackOutput.Target.RESOURCE_PACK,"lang")
                .json(Identifier.parse("example:en_us")),json));
    }
    private record FileProvider(Path path, JsonObject json) implements DataProvider {
        public String getName() { return "example"; }
        public CompletableFuture<?> run(CachedOutput output) { return DataProvider.saveStable(output,json,path); }
    }
}
