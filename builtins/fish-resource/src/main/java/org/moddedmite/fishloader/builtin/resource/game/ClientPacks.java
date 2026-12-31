package org.moddedmite.fishloader.builtin.resource.game;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.DefaultResourcePack;
import net.minecraft.Minecraft;
import net.minecraft.ResourcePack;
import net.minecraft.ResourcePackRepository;
import net.minecraft.ResourcePackRepositoryEntry;
import net.minecraft.server.packs.FixedPathPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.flag.FeatureFlagSet;
import org.moddedmite.fishloader.builtin.resource.game.mixin.FolderPackAccess;

/** The chooser and native reload use the same sources, IDs and priority rules. */
public final class ClientPacks {
    private static final PackSelectionConfig FIXED = new PackSelectionConfig(true, Pack.Position.BOTTOM, true);
    private static final PackSelectionConfig USER = new PackSelectionConfig(false, Pack.Position.TOP, false);

    public static PackRepository create(ResourcePackRepository host) {
        var packs = new ClientPacks(host.rprDefaultResourcePack, Minecraft.MITE_resource_pack);
        return packs.repository(() -> {
            var files = new ArrayList<ResourcePack>();
            for (var entry : host.getRepositoryEntriesAll())
                files.add(((ResourcePackRepositoryEntry) entry).getResourcePack());
            return files;
        });
    }

    public static List<ResourcePack> resolve(ResourcePack base, ResourcePack mite, List<ResourcePack> selected) {
        var packs = new ClientPacks(base, mite);
        var repository = packs.repository(() -> selected);
        repository.reload();
        repository.setSelected(selected.stream().filter(packs::isUser).map(pack -> "file/" + pack.getPackName()).toList());
        var result = new ArrayList<ResourcePack>();
        for (var pack : repository.getSelectedPacks()) result.addAll(packs.layers.get(pack.getId()));
        return result;
    }

    private final ResourcePack base;
    private final ResourcePack mite;
    private final Map<String, List<ResourcePack>> layers = new LinkedHashMap<>();
    private final Pack mods;

    private ClientPacks(ResourcePack base, ResourcePack mite) {
        this.base = base;
        this.mite = mite;
        var groups = new LinkedHashMap<String, List<ResourcePack>>();
        for (var mod : ModResourcePack.discover())
            groups.computeIfAbsent("mod/" + mod.getPackName(), ignored -> new ArrayList<>()).add(mod);
        var children = new ArrayList<Pack>();
        groups.forEach((id, roots) -> children.add(pack(id, roots, FIXED)));
        mods = pack("mod_resources", List.of(), FIXED).withChildren(children);
    }

    private boolean isUser(ResourcePack pack) {
        if (pack == base || pack == mite || pack instanceof DefaultResourcePack || pack instanceof ModResourcePack) return false;
        // The repository entry and Minecraft.MITE_resource_pack are separate objects for the same file.
        return !(mite instanceof FolderPackAccess active && pack instanceof FolderPackAccess candidate
                && active.fishloader$packFile().toPath().toAbsolutePath().normalize()
                        .equals(candidate.fishloader$packFile().toPath().toAbsolutePath().normalize()));
    }

    private PackRepository repository(Supplier<List<ResourcePack>> files) {
        return new PackRepository(
                accept -> accept.accept(pack("vanilla", List.of(base), FIXED)),
                accept -> accept.accept(mods),
                accept -> { if (mite != null) accept.accept(pack("mite", List.of(mite), FIXED)); },
                accept -> {
                    layers.keySet().removeIf(id -> id.startsWith("file/"));
                    for (var file : files.get()) {
                        if (isUser(file)) accept.accept(pack("file/" + file.getPackName(), List.of(file), USER));
                    }
                });
    }

    private Pack pack(String id, List<ResourcePack> packs, PackSelectionConfig config) {
        layers.put(id, packs);
        var description = new Dynamic<>(JsonOps.INSTANCE, JsonOps.INSTANCE.createString(id));
        // R196 already admitted these entries. Its legacy format number is not a 26.4 pack version.
        var metadata = new Pack.Metadata(description, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), false);
        return new Pack(id, new NativeSupplier(packs), metadata, config);
    }

    private record NativeSupplier(List<ResourcePack> packs) implements Pack.ResourcesSupplier {
        @Override
        public PackResources openMetadata(String id) {
            return packs.isEmpty() ? new FixedPathPackResources.Builder().build(id, java.util.Optional.empty())
                    : new ClientPackResources(id, packs.getLast());
        }

        @Override
        public Stream<PackResources> openResources(String id, Pack.Metadata metadata) {
            return packs.stream().map(pack -> new ClientPackResources(id, pack));
        }
    }
}
