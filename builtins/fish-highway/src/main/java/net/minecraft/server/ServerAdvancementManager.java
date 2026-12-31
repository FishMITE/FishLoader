package net.minecraft.server;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMap.Builder;
import java.util.Collection;
import java.util.Map;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;

public class ServerAdvancementManager {
    private static final System.Logger LOGGER = System.getLogger(ServerAdvancementManager.class.getName());
    private final Map<Identifier, AdvancementHolder> advancements;
    private final AdvancementTree tree;

    public ServerAdvancementManager(HolderLookup.Provider registries) {
        HolderLookup.RegistryLookup<Advancement> advancements = registries.lookupOrThrow(Registries.ADVANCEMENT);
        Builder<Identifier, AdvancementHolder> builder = ImmutableMap.builder();
        advancements.listElements().forEach(advancement -> {
            validate((Holder.Reference<Advancement>)advancement);
            builder.put(advancement.key().identifier(), AdvancementHolder.wrap((Holder.Reference<Advancement>)advancement));
        });
        this.advancements = builder.build();
        AdvancementTree tree = new AdvancementTree();
        tree.addAll(this.advancements.values());
        tree.repositionNodes();
        this.tree = tree;
    }

    private static void validate(Holder.Reference<Advancement> advancement) {
        ProblemReporter.Collector problemCollector = new ProblemReporter.Collector();
        advancement.value().validate(problemCollector);
        if (problemCollector.hasAnyProblems()) {
            LOGGER.log(System.Logger.Level.WARNING, "Found validation problems in advancement {0}: \n{1}", advancement.key().identifier(), problemCollector.getReport());
        }
    }

    public AdvancementHolder get(Identifier id) {
        return this.advancements.get(id);
    }

    public AdvancementTree tree() {
        return this.tree;
    }

    public Collection<AdvancementHolder> getAllAdvancements() {
        return this.advancements.values();
    }
}
