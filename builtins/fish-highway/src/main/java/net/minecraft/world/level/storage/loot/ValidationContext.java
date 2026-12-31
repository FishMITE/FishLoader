package net.minecraft.world.level.storage.loot;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.context.ContextKeySet;

public final class ValidationContext {
    private final List<String> problems;
    private final ContextKeySet params;
    private final HolderLookup.Provider resolver;
    private final Set<ResourceKey<?>> visitedElements;
    private final String context;
    private final Map<Identifier, LootTable> inlineTables;

    public ValidationContext(net.minecraft.util.ProblemReporter reporter, ContextKeySet params) {
        this(new ArrayList<>() {
            @Override public boolean add(String message) {
                reporter.reportError(() -> message);
                return super.add(message);
            }
        }, params, HolderLookup.Provider.builtins(), Set.of(), "", Map.of());
    }

    public ValidationContext(ContextKeySet params, HolderLookup.Provider resolver) {
        this(new ArrayList<>(), params, resolver, new LinkedHashSet<>(), "", Map.of());
    }

    public ValidationContext(ContextKeySet params, HolderLookup.Provider resolver, Map<Identifier, LootTable> knownTables) {
        this(new ArrayList<>(), params, resolver, new LinkedHashSet<>(), "", knownTables == null ? Map.of() : knownTables);
    }

    private ValidationContext(List<String> problems, ContextKeySet params, HolderLookup.Provider resolver,
                              Set<ResourceKey<?>> visitedElements, String context, Map<Identifier, LootTable> inlineTables) {
        this.problems = problems;
        this.params = params;
        this.resolver = resolver;
        this.visitedElements = visitedElements;
        this.context = context;
        this.inlineTables = inlineTables;
    }

    public ValidationContext forChild(String suffix) {
        return new ValidationContext(problems, params, resolver, visitedElements, context + suffix, inlineTables);
    }

    public ValidationContext enterElement(String suffix, ResourceKey<?> key) {
        var next = new LinkedHashSet<>(visitedElements);
        next.add(key);
        return new ValidationContext(problems, params, resolver, next, context + suffix, inlineTables);
    }

    public ValidationContext setContextKeySet(ContextKeySet nextParams) {
        return new ValidationContext(problems, nextParams, resolver, visitedElements, context, inlineTables);
    }

    public boolean hasVisitedElement(ResourceKey<?> key) { return visitedElements.contains(key); }
    public int depth() { return visitedElements.size(); }
    public Optional<LootTable> lookupTable(ResourceKey<LootTable> key) {
        var known = inlineTables.get(key.identifier());
        if (known != null) return Optional.of(known);
        return Optional.empty();
    }

    public void reportProblem(String problem) {
        problems.add((context.isEmpty() ? "" : context + ": ") + problem);
    }

    public void validateContextUsage(LootContextUser user) {
        var missing = new LinkedHashSet<>(user.getReferencedContextParams());
        missing.removeAll(params.allowed());
        if (!missing.isEmpty()) {
            reportProblem("Parameters " + missing + " are not provided in this context (" + params + ")");
        }
    }

    public boolean hasErrors() { return !problems.isEmpty(); }
    public List<String> getProblems() { return Collections.unmodifiableList(problems); }
    public HolderLookup.Provider resolver() { return resolver; }
    public String getReport() { return String.join("; ", problems); }
}
