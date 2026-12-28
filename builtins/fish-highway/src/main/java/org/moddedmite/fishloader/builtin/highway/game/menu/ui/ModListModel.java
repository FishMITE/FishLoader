package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import org.moddedmite.fishloader.config.ConfigAccess;
import net.xiaoyu233.fml.config.ConfigRegistry;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.api.event.ModEvents;

final class ModListModel {
    enum Order { DEFAULT, ASCENDING, DESCENDING }
    record FileInfo(String name, String scope, ConfigRegistry registry, ModConfigSpec spec) {
        boolean active() { return registry != null; }
    }

    record Entry(ModContainer mod, String authors, boolean builtin) {
        Entry(ModContainer mod) {
            this(mod, mod.getMetadata().getAuthors().stream().map(Person::getName).collect(Collectors.joining(", ")),
                    "builtin".equals(mod.getMetadata().getType()) && !"fishloader".equals(mod.getMetadata().getId()));
        }

        ModMetadata metadata() { return mod.getMetadata(); }
        String id() { return metadata().getId(); }
        String name() { return metadata().getName(); }
        String version() { return metadata().getVersion().getFriendlyString(); }

        boolean matches(String query) {
            return name().toLowerCase(Locale.ROOT).contains(query) || id().contains(query)
                    || authors.toLowerCase(Locale.ROOT).contains(query);
        }

        URI link(String key) {
            String url = metadata().getContact().get(key).orElse("");
            try {
                var uri = URI.create(url);
                if (uri.getHost() != null && uri.getUserInfo() == null
                        && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())))
                    return uri;
            } catch (IllegalArgumentException ignored) {
                // Invalid optional metadata must not prevent opening the mod list.
            }
            return null;
        }

        List<String> dependencies() {
            return metadata().getDependencies().stream().filter(d -> d.getKind() == ModDependency.Kind.DEPENDS)
                    .map(d -> d.getModId() + " " + d.getVersionRequirements().stream()
                            .map(Object::toString).collect(Collectors.joining(" | "))).toList();
        }

        List<FileInfo> files() {
            var files = new java.util.ArrayList<FileInfo>();
            for (var config : ModEvents.container(id()).getConfigs()) {
                files.add(new FileInfo(config.getFileName(), config.getType().name(), ConfigAccess.clientFile(config.getSpec()).orElse(null), config.getSpec()));
            }
            for (var legacy : ConfigAccess.legacyFiles(id())) {
                var path = legacy.getPathToConfigFile().toPath().normalize();
                files.add(new FileInfo(path.getNameCount() > 1 && path.startsWith("config") ? path.subpath(1, path.getNameCount()).toString()
                        : path.getFileName().toString(), "LEGACY", legacy, null));
            }
            return List.copyOf(files);
        }
    }

    final List<Entry> all = Loader.getInstance().getAllMods().stream().map(Entry::new).toList();
    final long builtins = all.stream().filter(Entry::builtin).count();
    Order order = Order.DEFAULT;
    boolean expanded;

    List<Entry> filter(String search) {
        var query = search.strip().toLowerCase(Locale.ROOT);
        var entries = all.stream().filter(e -> query.isEmpty() ? expanded || !e.builtin() : e.matches(query));
        var byName = Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id);
        if (order != Order.DEFAULT) entries = entries.sorted(order == Order.ASCENDING ? byName : byName.reversed());
        return entries.toList();
    }
}
