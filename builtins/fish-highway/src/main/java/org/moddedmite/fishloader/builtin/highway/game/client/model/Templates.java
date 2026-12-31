package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.neoforged.neoforge.client.event.ModelEvent.*;

// R196 has no vanilla JSON pack. Supply the parents emitted by BlockModelGenerators.
final class Templates {
    static Model build(String name, TextureSlots slots) {
        var quads = new ArrayList<Quad>();
        if (name.equals("block/cross")) {
            for (int face : new int[]{2,3,4,5}) {
                var vs = Meshes.vertices(new float[3],new float[]{16,16,16},face,null,0);
                quads.add(new Quad(0,-1,0,false,vs.stream().map(v ->
                        new Vertex(face<4 ? v.x() : v.z(),v.y(),face<4 ? v.x() : 16-v.z(),v.u(),v.v())).toList()));
            }
            return Meshes.textured(List.of(ModelResolver.texture(slots,"cross")),Meshes.fixed(quads), false);
        }
        int mask = switch (name) {
            case "block/slab" -> 15;
            case "block/slab_top" -> 240;
            case "block/stairs" -> 175;
            case "block/outer_stairs" -> 143;
            case "block/inner_stairs" -> 239;
            default -> 0;
        };
        if (mask==0) return null;
        // Occupancy in a 2x2x2 grid, with X,Z,Y bits. Drop shared inner faces.
        int[] steps = {-4,4,-2,2,-1,1};
        for (int cell=0;cell<8;cell++) {
            if ((mask & (1<<cell))==0) continue;
            float x=(cell&1)*8, y=(cell&4)*2, z=(cell&2)*4;
            for (int f=0;f<6;f++) {
                int dir=steps[f];
                boolean outer = ((cell & Math.abs(dir))!=0)==(dir>0);
                if (!outer && (mask & (1<<(cell+dir)))!=0) continue;
                quads.add(new Quad(Math.min(f,2),outer?f:-1,-1,true,
                        Meshes.vertices(new float[]{x,y,z},new float[]{x+8,y+8,z+8},f,null,0)));
            }
        }
        return Meshes.textured(List.of("bottom","top","side").stream().map(k->ModelResolver.texture(slots,k)).toList(),
                Meshes.fixed(quads), false);
    }
}
