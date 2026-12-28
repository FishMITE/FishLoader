package net.minecraft.world.level.levelgen.structure.pools;

import java.util.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.*;

public record JigsawPlacement<S>(Map<String,StructureTemplate<S>> templates, Map<String,Pool> pools) {
    /** Repeated entries give a template extra weight. Empty fallback ends the chain. */
    public record Pool(List<String> entries, String fallback) {
        public Pool { entries = List.copyOf(entries); }
    }
    public JigsawPlacement {
        templates = Map.copyOf(templates);
        pools = Map.copyOf(pools);
    }
    private StructureTemplate<S> require(String id) {
        var result = templates.get(id);
        if (result == null) throw new IllegalArgumentException("Missing template " + id);
        return result;
    }
    private record Node<S>(Piece<S> piece, int depth, Connector incoming) {}
    public List<Piece<S>> layout(String root, Pos origin, int depth, int limit, RandomSource random) {
        return layout(root,null,origin,depth,limit,random);
    }
    public List<Piece<S>> layout(String root,String pool,Pos origin,int depth,int limit,RandomSource random) {
        if (depth < 0 || limit < 1) throw new IllegalArgumentException("Layout limits");
        var pieces = new ArrayList<Piece<S>>();
        var queue = new ArrayDeque<Node<S>>();
        pieces.add(require(root).piece(origin,0,false).named(root,pool));
        queue.add(new Node<>(pieces.getFirst(),0,null));
        while (!queue.isEmpty() && pieces.size() < limit) {
            var node = queue.remove();
            if (node.depth >= depth) continue;
            for (var joint : node.piece.connectors()) {
                if (joint == node.incoming || joint.pool().isEmpty()) continue;
                var next = connect(joint,pieces,random,node.depth+1);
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
            var choices = new ArrayList<>(pool.entries);
            while (!choices.isEmpty()) {
                var key = choices.remove(random.nextInt(choices.size()));
                var template = require(key);
                for (int i = 0; i < template.connectors().size(); i++) {
                    var link = template.connectors().get(i);
                    if (!link.name().equals(joint.target())) continue;
                    boolean vertical = joint.face() >= 4;
                    if (vertical ? link.face() != (joint.face() ^ 1) : link.face() >= 4) continue;
                    int first = vertical ? random.nextInt(4) : (joint.face()+2-link.face()) & 3;
                    for (int turn = 0; turn < (vertical ? 4 : 1); turn++) {
                        int rotation = (first+turn) & 3;
                        Pos p = StructureTemplate.transform(link.pos(),rotation,false);
                        var candidate = template.piece(joint.adjacent().offset(-p.x(),-p.y(),-p.z()),rotation,false);
                        if (pieces.stream().noneMatch(old -> old.bounds().intersects(candidate.bounds())))
                            return new Node<>(candidate.named(key,id),depth,candidate.connectors().get(i));
                    }
                }
            }
            id = pool.fallback;
        }
        return null;
    }
}
