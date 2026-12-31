package net.minecraft.server.packs.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.server.packs.PackResources;
import net.minecraft.world.flag.FeatureFlagSet;

public class PackRepository {
    private final Set<RepositorySource> sources;
    private Map<String, Pack> available = Map.of();
    private List<Pack> selected = List.of();

    public PackRepository(RepositorySource... sources) {
        // Neo: This needs to be a mutable set, so that we can add to it later on.
        this.sources = new LinkedHashSet<>(List.of(sources));
    }

    public static String displayPackList(Collection<Pack> packs) {
        return packs.stream().map(pack -> pack.getId() + (pack.getCompatibility().isCompatible() ? "" : " (incompatible)")).collect(Collectors.joining(", "));
    }

    public void reload() {
        List<String> currentlySelectedNames = this.selected.stream().map(Pack::getId).toList();
        this.available = this.discoverAvailable();
        this.selected = this.rebuildSelected(currentlySelectedNames);
    }

    private Map<String, Pack> discoverAvailable() {
        // Neo: sort packs within a source by name, between sources according to source order
        Map<String, Pack> discovered = new LinkedHashMap<>();

        for (RepositorySource source : this.sources) {
            Map<String, Pack> sourceMap = new TreeMap<>();
            source.loadPacks(pack -> pack.streamSelfAndChildren().forEach(p -> sourceMap.put(p.getId(), p)));
            discovered.putAll(sourceMap);
        }

        return Collections.unmodifiableMap(discovered);
    }

    public boolean isAbleToClearAnyPack() {
        List<Pack> newSelected = this.rebuildSelected(List.of());
        return !this.selected.equals(newSelected);
    }

    public void setSelected(Collection<String> packs) {
        this.selected = this.rebuildSelected(packs);
    }

    public boolean addPack(String packId) {
        Pack pack = this.available.get(packId);
        if (pack != null && !this.selected.contains(pack)) {
            List<Pack> selectedCopy = new ArrayList<>(this.selected);
            selectedCopy.add(pack);
            this.selected = selectedCopy;
            return true;
        } else {
            return false;
        }
    }

    public boolean removePack(String packId) {
        Pack pack = this.available.get(packId);
        if (pack != null && this.selected.contains(pack)) {
            List<Pack> selectedCopy = new ArrayList<>(this.selected);
            selectedCopy.remove(pack);
            this.selected = selectedCopy;
            return true;
        } else {
            return false;
        }
    }

    public List<Pack> rebuildSelected(Collection<String> selectedNames) {
        List<Pack> selectedAndPresent = expandAndRemoveRootChildren(this.getAvailablePacks(selectedNames), this.available.values());

        for (Pack pack : this.available.values()) {
            if (pack.isRequired() && !selectedAndPresent.contains(pack)) {
                int i = pack.getDefaultPosition().insert(selectedAndPresent, pack, Pack::selectionConfig, false);
                selectedAndPresent.addAll(i + 1, pack.getChildren());
            }
        }

        return List.copyOf(selectedAndPresent);
    }

    // NeoForge ResourcePackLoader selection rule, kept here to avoid depending on the game loader.
    private static List<Pack> expandAndRemoveRootChildren(Stream<Pack> packs, Collection<Pack> availablePacks) {
        Set<Pack> hiddenSubPacks = new java.util.HashSet<>();
        for (var pack : availablePacks) {
            if (pack.isRequired()) {
                // Remove all children of required packs -- as these will always be present but may not be added till after this method is called
                hiddenSubPacks.addAll(pack.getChildren());
            }
        }
        LinkedHashSet<Pack> orderedPackSet = new LinkedHashSet<>();
        var iterator = packs.iterator();
        // We iterate the root packs
        while (iterator.hasNext()) {
            var rootPack = iterator.next();
            if (rootPack.isHidden()) {
                // If we've already found this as a child, remove it
                if (orderedPackSet.contains(rootPack) || hiddenSubPacks.contains(rootPack)) {
                    continue;
                }
            }
            // Now we actually add the pack and its children, moving them to the end of the ordering so that if a hidden pack was added earlier, it is moved
            orderedPackSet.addLast(rootPack);
            for (var pack : rootPack.getChildren()) {
                orderedPackSet.addLast(pack);
            }
        }

        return new ArrayList<>(orderedPackSet);
    }

    private Stream<Pack> getAvailablePacks(Collection<String> ids) {
        return ids.stream().map(this.available::get).filter(Objects::nonNull);
    }

    private static Set<String> visibleIds(Collection<Pack> packs) {
        var ids = new LinkedHashSet<String>();
        for (var pack : packs) if (!pack.isHidden()) ids.add(pack.getId());
        return Collections.unmodifiableSet(ids);
    }

    public Collection<String> getAvailableIds() {
        // Neo: exclude hidden packs
        return visibleIds(this.available.values());
    }

    public Collection<Pack> getAvailablePacks() {
        return this.available.values();
    }

    public Collection<String> getSelectedIds() {
        // Neo: exclude hidden packs
        return visibleIds(this.selected);
    }

    public FeatureFlagSet getRequestedFeatureFlags() {
        return this.getSelectedPacks().stream().map(Pack::getRequestedFeatures).reduce(FeatureFlagSet::join).orElse(FeatureFlagSet.of());
    }

    public Collection<Pack> getSelectedPacks() {
        return this.selected;
    }

    public Pack getPack(String id) {
        return this.available.get(id);
    }

    public boolean isAvailable(String id) {
        return this.available.containsKey(id);
    }

    public List<PackResources> openAllSelected() {
        return this.selected.stream().flatMap(Pack::open).toList();
    }

    /// Neo: add the given source to this repository
    public synchronized void addPackFinder(RepositorySource packFinder) {
        this.sources.add(packFinder);
    }
}
