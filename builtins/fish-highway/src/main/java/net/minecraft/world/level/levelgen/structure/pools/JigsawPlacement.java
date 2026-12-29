package net.minecraft.world.level.levelgen.structure.pools;

import java.util.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.*;

public record JigsawPlacement<S>(Map<String, StructureTemplate<S>> templates, Map<String, Pool> pools,
                                 Map<String, List<Processor<S>>> elementProcessors) {
    public JigsawPlacement(Map<String, StructureTemplate<S>> templates, Map<String, Pool> pools) {
        this(templates, pools, Map.of());
    }

    public record Entry(String template, boolean empty, boolean terrainMatching, String processors) {
        public Entry(String template) {
            this(template, false, false, "");
        }
    }

    /** Repeated entries give a template extra weight. Empty fallback ends the chain. */
    public record Pool(List<String> entries, List<Entry> elements, String fallback) {
        public Pool(List<String> entries, String fallback) {
            this(List.copyOf(entries), entries.stream().map(Entry::new).toList(), fallback);
        }
        public Pool {
            entries = List.copyOf(entries);
            elements = List.copyOf(elements);
            fallback = fallback == null ? "" : fallback;
        }
    }

    public JigsawPlacement {
        templates = Map.copyOf(templates);
        pools = Map.copyOf(pools);
        elementProcessors = Map.copyOf(elementProcessors);
    }

    private StructureTemplate<S> require(String id) {
        var result = templates.get(id);
        if (result == null) throw new IllegalArgumentException("Missing template " + id);
        return result;
    }

    private List<Processor<S>> processorsFor(Entry entry) {
        if (entry.processors() == null || entry.processors().isEmpty()) return List.of();
        return elementProcessors.getOrDefault(entry.processors(), List.of());
    }

    private record Node<S>(Piece<S> piece, int depth, Connector incoming) {}

    public List<Piece<S>> layout(String root, Pos origin, int depth, int limit, RandomSource random) {
        return layout(root, null, origin, depth, limit, random);
    }

    public List<Piece<S>> layout(String root, String pool, Pos origin, int depth, int limit, RandomSource random) {
        return layout(new Entry(root), pool, origin, depth, limit, random);
    }

    public List<Piece<S>> layout(Entry root, String pool, Pos origin, int depth, int limit, RandomSource random) {
        if (depth < 0 || limit < 1) throw new IllegalArgumentException("Layout limits");
        if (root.empty()) return List.of();
        var pieces = new ArrayList<Piece<S>>();
        var queue = new ArrayDeque<Node<S>>();
        var startPiece = require(root.template()).piece(origin, 0, false)
                .named(root.template(), pool)
                .withPlacement(root.terrainMatching(), processorsFor(root));
        pieces.add(startPiece);
        queue.add(new Node<>(pieces.getFirst(), 0, null));
        while (!queue.isEmpty() && pieces.size() < limit) {
            var node = queue.remove();
            if (node.depth >= depth) continue;
            for (var joint : node.piece.connectors()) {
                if (joint == node.incoming || joint.pool().isEmpty()) continue;
                var next = connect(joint, pieces, random, node.depth + 1);
                if (next == null) continue;
                pieces.add(next.piece);
                queue.add(next);
                if (pieces.size() == limit) break;
            }
        }
        return List.copyOf(pieces);
    }

    private Node<S> connect(Connector joint, List<Piece<S>> pieces, RandomSource random, int depth) {
        var visited = new HashSet<String>();
        String id = joint.pool();
        while (!id.isEmpty()) {
            if (!visited.add(id)) throw new IllegalArgumentException("Pool cycle " + id);
            Pool pool = pools.get(id);
            if (pool == null) throw new IllegalArgumentException("Missing pool " + id);
            var choices = new ArrayList<>(pool.elements);
            while (!choices.isEmpty()) {
                var entry = choices.remove(random.nextInt(choices.size()));
                if (entry.empty()) continue;
                var template = require(entry.template());
                for (int i = 0; i < template.connectors().size(); i++) {
                    var link = template.connectors().get(i);
                    if (!link.name().equals(joint.target())) continue;
                    boolean vertical = joint.face() >= 4;
                    if (vertical ? link.face() != (joint.face() ^ 1) : link.face() >= 4) continue;
                    int first = vertical ? random.nextInt(4) : (joint.face() + 2 - link.face()) & 3;
                    for (int turn = 0; turn < (vertical ? 4 : 1); turn++) {
                        int rotation = (first + turn) & 3;
                        Pos p = StructureTemplate.transform(link.pos(), rotation, false);
                        var candidate = template.piece(joint.adjacent().offset(-p.x(), -p.y(), -p.z()), rotation, false);
                        if (pieces.stream().noneMatch(old -> old.bounds().intersects(candidate.bounds()))) {
                            var placed = candidate.named(entry.template(), id)
                                    .withPlacement(entry.terrainMatching(), processorsFor(entry));
                            return new Node<>(placed, depth, placed.connectors().get(i));
                        }
                    }
                }
            }
            id = pool.fallback;
        }
        return null;
    }
}
