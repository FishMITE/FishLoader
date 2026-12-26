package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.resources.Identifier;
import static com.mojang.datafixers.util.Pair.of;

public record AdvancementDefinition(Optional<Identifier> parent, Display display,
        Map<String, Criterion> criteria, List<List<String>> requirements, List<Identifier> recipes) {
    public enum Frame {
        TASK, GOAL, CHALLENGE;

        public String key() { return name().toLowerCase(Locale.ROOT); }
        private static final Codec<Frame> CODEC = Codec.STRING.xmap(name -> switch (name) {
            case "task" -> TASK;
            case "goal" -> GOAL;
            case "challenge" -> CHALLENGE;
            default -> throw new IllegalArgumentException("Unknown advancement frame " + name);
        }, Frame::key);
    }

    /** A texture ID is relative to assets/<namespace>/textures, without the .png extension. */
    public record Display(String title, String description, Optional<Identifier> icon,
                          Optional<Identifier> background, Frame frame, boolean showToast,
                          boolean announceToChat, boolean hidden) {
        public Display {
            if (title.isBlank() || description.isBlank()) throw new IllegalArgumentException("Missing advancement text");
            icon.ifPresent(AdvancementDefinition::checkId);
            background.ifPresent(id -> {
                checkId(id);
                if (id.getPath().startsWith("textures/") || id.getPath().endsWith(".png"))
                    throw new IllegalArgumentException("Use a texture ID without textures/ or .png: " + id);
            });
            Objects.requireNonNull(frame);
        }

        public Display(String title, String description) {
            this(title, description, Optional.empty(), Optional.empty(), Frame.TASK, true, true, false);
        }

        public static final Codec<Display> CODEC = Codec.mapPair(
                Codec.mapPair(Codec.mapPair(Codec.STRING.fieldOf("title"), Codec.STRING.fieldOf("description")),
                        Codec.mapPair(Identifier.CODEC.fieldOf("id").codec().optionalFieldOf("icon"),
                                Identifier.CODEC.optionalFieldOf("background"))),
                Codec.mapPair(Codec.mapPair(Frame.CODEC.optionalFieldOf("frame", Frame.TASK),
                                Codec.BOOL.optionalFieldOf("show_toast", true)),
                        Codec.mapPair(Codec.BOOL.optionalFieldOf("announce_to_chat", true),
                                Codec.BOOL.optionalFieldOf("hidden", false))))
                .codec().xmap(pair -> {
                    var text = pair.getFirst().getFirst();
                    var assets = pair.getFirst().getSecond();
                    var style = pair.getSecond().getFirst();
                    var flags = pair.getSecond().getSecond();
                    return new Display(text.getFirst(), text.getSecond(), assets.getFirst(), assets.getSecond(),
                            style.getFirst(), style.getSecond(), flags.getFirst(), flags.getSecond());
                }, d -> of(of(of(d.title, d.description), of(d.icon, d.background)),
                        of(of(d.frame, d.showToast), of(d.announceToChat, d.hidden))));
    }

    public AdvancementDefinition(Optional<Identifier> parent, String title, String description,
            Map<String,Criterion> criteria, List<List<String>> requirements, List<Identifier> recipes) {
        this(parent, new Display(title, description), criteria, requirements, recipes);
    }

    public String title() { return display.title(); }
    public String description() { return display.description(); }

    public record Criterion(String trigger, Identifier target) {
        public static Criterion inventory(Identifier item) { return new Criterion("minecraft:inventory_changed", item); }
        public static Criterion crafted(Identifier recipe) { return new Criterion("minecraft:recipe_crafted", recipe); }
        public Criterion {
            checkId(target);
            if (!Set.of("minecraft:inventory_changed", "minecraft:recipe_crafted").contains(trigger)) throw new IllegalArgumentException("Invalid criterion " + trigger);
        }
        static final Codec<Criterion> CODEC = Codec.STRING.dispatch("trigger", Criterion::trigger, type -> switch (type) {
            case "minecraft:inventory_changed" -> Identifier.CODEC.fieldOf("items").codec().listOf(1,1)
                    .fieldOf("items").codec().fieldOf("conditions").xmap(l -> inventory(l.getFirst()), c -> List.of(c.target));
            case "minecraft:recipe_crafted" -> Identifier.CODEC.fieldOf("recipe_id").codec().fieldOf("conditions")
                    .xmap(Criterion::crafted, Criterion::target);
            default -> throw new IllegalArgumentException("Unknown trigger " + type);
        });
    }

    public AdvancementDefinition {
        parent.ifPresent(AdvancementDefinition::checkId);
        recipes.forEach(AdvancementDefinition::checkId);
        criteria = Collections.unmodifiableSortedMap(new TreeMap<>(Map.copyOf(criteria)));
        requirements = requirements.stream().map(List::copyOf).toList();
        recipes = List.copyOf(recipes);
        var names = new HashSet<String>();
        for (var group : requirements) {
            if (group.isEmpty() || new HashSet<>(group).size() != group.size())
                throw new IllegalArgumentException("Empty or duplicate requirement " + group);
            names.addAll(group);
        }
        if (parent.isPresent() && display.background().isPresent())
            throw new IllegalArgumentException("Only a root advancement can set a background");
        if (names.isEmpty() || names.stream().anyMatch(String::isBlank)
                || !names.equals(criteria.keySet()) || new HashSet<>(recipes).size() != recipes.size())
            throw new IllegalArgumentException("Invalid advancement " + display.title() + " requirements " + names);
    }

    private static void checkId(Identifier id) {
        for (var part : (id.getNamespace() + "/" + id.getPath()).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("Invalid ID " + id);
    }

    public boolean complete(Set<String> earned) {
        return requirements.stream().allMatch(group -> group.stream().anyMatch(earned::contains));
    }

    public static void validate(Map<Identifier, AdvancementDefinition> definitions) {
        var checked = new HashSet<Identifier>();
        for (var start : definitions.keySet()) {
            checkId(start);
            var visited = new HashSet<Identifier>();
            for (var id = start; id != null && !checked.contains(id);) {
                var value = definitions.get(id);
                if (value == null || !visited.add(id)) throw new IllegalArgumentException("Missing or cyclic parent " + id);
                id = value.parent.orElse(null);
            }
            checked.addAll(visited);
        }
    }

    public static final Codec<AdvancementDefinition> CODEC = Codec.mapPair(
            Codec.mapPair(Identifier.CODEC.optionalFieldOf("parent"),
                    Display.CODEC.fieldOf("display")),
            Codec.mapPair(Codec.unboundedMap(Codec.STRING, Criterion.CODEC).fieldOf("criteria"),
                    Codec.mapPair(Codec.STRING.listOf().listOf().fieldOf("requirements"),
                            Identifier.CODEC.listOf().fieldOf("recipes").codec().optionalFieldOf("rewards", List.of()))))
            .codec().xmap(p -> new AdvancementDefinition(p.getFirst().getFirst(), p.getFirst().getSecond(),
                    p.getSecond().getFirst(), p.getSecond().getSecond().getFirst(),
                    p.getSecond().getSecond().getSecond()),
                    a -> of(of(a.parent, a.display), of(a.criteria, of(a.requirements, a.recipes))));
}
