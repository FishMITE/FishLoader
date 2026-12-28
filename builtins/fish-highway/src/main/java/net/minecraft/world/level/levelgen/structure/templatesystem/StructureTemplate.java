package net.minecraft.world.level.levelgen.structure.templatesystem;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.structure.TemplateNbt;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record StructureTemplate<S>(List<Block<S>> blocks, List<Connector> connectors) {
    public static <S> StructureTemplate<S> load(BiFunction<Identifier,Map<String,String>,S> states,Path path)
            throws IOException {
        return TemplateNbt.read(path,states);
    }

    public static <S> List<Block<S>> processBlockInfos(List<Block<S>> blocks,List<Processor<S>> processors) {
        var result = new ArrayList<Block<S>>();
        for (var block : blocks) {
            S state = block.state;
            for (var processor : processors) {
                state = processor.process(block.pos,state);
                if (state == null) break;
            }
            if (state != null) result.add(new Block<>(block.pos,state));
        }
        return List.copyOf(result);
    }

    public record Block<S>(Pos pos, S state) {}
    /** Faces 0–3 clockwise from north, 4 up, 5 down. */
    public record Connector(Pos pos, int face, String name, String target, String pool) {
        public Connector {
            if (face < 0 || face > 5) throw new IllegalArgumentException("Face");
        }
        public Pos adjacent() {
            return pos.offset(face == 1 ? 1 : face == 3 ? -1 : 0,face == 4 ? 1 : face == 5 ? -1 : 0,face == 2 ? 1 : face == 0 ? -1 : 0);
        }
    }
    public StructureTemplate {
        blocks = List.copyOf(blocks);
        connectors = List.copyOf(connectors);
        if (blocks.isEmpty()) throw new IllegalArgumentException("Empty template");
    }
    public interface Processor<S> { S process(Pos absolute, S state); }
    public record Piece<S>(List<Block<S>> blocks, List<Connector> connectors, BoundingBox bounds,
                           String template, String pool) {
        public Piece(List<Block<S>> blocks,List<Connector> connectors,BoundingBox bounds) {
            this(blocks,connectors,bounds,null,null);
        }
        public Piece<S> named(String template,String pool) {
            return new Piece<>(blocks,connectors,bounds,template,pool);
        }
        public Piece {
            blocks = List.copyOf(blocks);
            connectors = List.copyOf(connectors);
        }
        public boolean placeInWorld(GenerationRegion<S> region, int cx, int cz, List<Processor<S>> processors) {
            var clipped = blocks.stream().filter(block -> (block.pos.x()>>4)==cx && (block.pos.z()>>4)==cz
                    && region.heights().contains(block.pos.y())).toList();
            var processed = processBlockInfos(clipped,processors);
            for (var block : processed) {
                Pos p = block.pos;
                region.set(p.x(),p.y(),p.z(),block.state);
            }
            return !processed.isEmpty();
        }
    }
    public static Pos transform(Pos p, int rotation, boolean mirror) {
        int x = mirror ? -p.x() : p.x(), z = p.z();
        for (int i = 0; i < (rotation & 3); i++) {
            int tmp = x;
            x = -z;
            z = tmp;
        }
        return new Pos(x,p.y(),z);
    }
    private static Pos translate(Pos origin, Pos local) {
        return origin.offset(local.x(),local.y(),local.z());
    }
    public Piece<S> piece(Pos origin, int rotation, boolean mirror) {
        var placed = blocks.stream().map(b -> new Block<>(translate(origin,transform(b.pos,rotation,mirror)),b.state)).toList();
        var joints = connectors.stream().map(c -> new Connector(translate(origin,transform(c.pos,rotation,mirror)),
                c.face >= 4 ? c.face : (rotation+(mirror ? -c.face : c.face)) & 3,c.name,c.target,c.pool)).toList();
        Pos p = placed.getFirst().pos;
        var box = new BoundingBox(p.x(),p.y(),p.z(),p.x(),p.y(),p.z());
        for (var b : placed) box = box.include(b.pos);
        for (var joint : joints) box = box.include(joint.pos);
        return new Piece<>(placed,joints,box);
    }
}
