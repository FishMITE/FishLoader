package net.minecraft.data;

import java.io.IOException;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import java.util.LinkedHashMap;
import java.util.Map;

public final class DataGenerator {
    private final PackOutput output;
    private final Map<String,DataProvider> providers = new LinkedHashMap<>();
    private final ExistingFileHelper existing;
    public DataGenerator(PackOutput output) { this(output,new ExistingFileHelper(java.util.List.of())); }
    public DataGenerator(PackOutput output, ExistingFileHelper existing) {
        this.output = output;
        this.existing = existing;
    }
    public ExistingFileHelper getExistingFileHelper() { return existing; }
    public PackOutput getPackOutput() { return output; }
    public <T extends DataProvider> T addProvider(String scope,T provider) {
        String id = scope+"/"+provider.getName();
        if (providers.putIfAbsent(id,provider) != null) throw new IllegalArgumentException("Duplicate provider " + id);
        return provider;
    }
    public void run(boolean check) throws IOException {
        var cache = new HashCache(output);
        providers.forEach((id,provider) -> provider.run(cache.forProvider(id)).join());
        existing.validate(output,cache.generated());
        cache.finish(providers.keySet(),check);
    }
}
