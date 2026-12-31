package org.moddedmite.fishloader.builtin.highway.game.client.model;

import com.google.gson.*;
import java.util.*;
import net.minecraft.client.resources.model.sprite.Material;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent.*;

final class Meshes {
    private record Fixed(List<Quad> faces) implements Geometry {
        @Override public List<Quad> quads(net.minecraft.world.level.block.state.BlockState state,
                net.neoforged.neoforge.model.data.ModelData data,boolean inventory) { return faces; }
    }

    static final List<String> ATTRIBUTES = List.of("render_type","ambientocclusion","light_emission","alpha","double_sided","shade","tintindex");
    static void inherit(JsonObject target, JsonObject source) {
        for (var key : ATTRIBUTES) if (!target.has(key) && source.has(key)) target.add(key,source.get(key));
    }

    static Quad material(Quad q,JsonObject json) {
        var m = q.material();
        var layer = json.has("render_type") ? RenderLayer.valueOf(json.get("render_type").getAsString()
                .replace("minecraft:","").toUpperCase(Locale.ROOT)) : m.layer();
        return new Quad(q.texture(),q.cullFace(),json.has("tintindex")?json.get("tintindex").getAsInt():q.tint(),
                json.has("shade")?json.get("shade").getAsBoolean():q.shade(),q.vertices(),
                new RenderMaterial(layer,
                        json.has("ambientocclusion")?json.get("ambientocclusion").getAsBoolean():m.ambientOcclusion(),
                        json.has("light_emission")?json.get("light_emission").getAsInt():m.emission(),
                        json.has("alpha")?json.get("alpha").getAsFloat():m.alpha(),
                        json.has("double_sided")?json.get("double_sided").getAsBoolean():m.doubleSided()));
    }

    static Geometry flat(int layers) {
        var faces=new ArrayList<Quad>();
        for (int i=0;i<layers;i++) {
            float z=8+i*.01f;
            faces.add(new Quad(i,-1,i,false,List.of(new Vertex(0,0,z,0,16),new Vertex(16,0,z,16,16),
                    new Vertex(16,16,z,16,0),new Vertex(0,16,z,0,0))));
        }
        return fixed(faces);
    }

    static Geometry fixed(List<Quad> quads) { return new Fixed(List.copyOf(quads)); }

    static Geometry map(Geometry mesh,Function<Quad,Quad> transform) {
        if (mesh instanceof Fixed f) return fixed(f.faces.stream().map(transform).toList());
        return (s,d,i)->mesh.quads(s,d,i).stream().map(transform).toList();
    }

    private static final List<String> SIDES = List.of("down","up","north","south","west","east");
    // Corner bits select high X, Y and Z respectively.
    private static final int[][] CORNERS = {{4,0,1,5},{2,6,7,3},{3,1,0,2},{6,4,5,7},{2,0,4,6},{7,5,1,3}};
    private static final int[] RX = {2,3,1,0,4,5}, RY = {0,1,5,4,2,3}, RZ = {4,5,2,3,1,0};

    static int turns(JsonObject object, String key) {
        if (!object.has(key)) return 0;
        return switch (object.get(key).toString()) {
            case "0" -> 0;
            case "90" -> 1;
            case "180" -> 2;
            case "270" -> 3;
            default -> throw new IllegalArgumentException("Invalid rotation " + key);
        };
    }

    private static int side(String name) {
        int index = SIDES.indexOf(name);
        if (index < 0) throw new IllegalArgumentException("Bad face " + name);
        return index;
    }

    static float[] vector(JsonArray values, int size) {
        if (values.size() != size) throw new IllegalArgumentException("Expected vector length " + size);
        float[] result = new float[size];
        for (int i = 0; i < size; i++) result[i] = values.get(i).getAsFloat();
        return result;
    }

    static List<Vertex> vertices(float[] lo, float[] hi, int side, float[] uv, int turns) {
        if (uv == null) uv = switch (side) {
            case 0 -> new float[]{lo[0],16-hi[2],hi[0],16-lo[2]};
            case 1 -> new float[]{lo[0],lo[2],hi[0],hi[2]};
            case 2 -> new float[]{16-hi[0],16-hi[1],16-lo[0],16-lo[1]};
            case 3 -> new float[]{lo[0],16-hi[1],hi[0],16-lo[1]};
            case 4 -> new float[]{lo[2],16-hi[1],hi[2],16-lo[1]};
            default -> new float[]{16-hi[2],16-hi[1],16-lo[2],16-lo[1]};
        };
        var vertices = new ArrayList<Vertex>();
        for (int i = 0; i < 4; i++) {
            int c = CORNERS[side][i], t = (i + turns) % 4;
            vertices.add(new Vertex((c&1)==0 ? lo[0] : hi[0], (c&2)==0 ? lo[1] : hi[1], (c&4)==0 ? lo[2] : hi[2],
                    uv[t < 2 ? 0 : 2], uv[t == 0 || t == 3 ? 1 : 3]));
        }
        return vertices;
    }

    static Model parse(JsonArray elements, Function<String,Material> resolve) {
        var textures = new LinkedHashMap<Material,Integer>();
        var quads = new ArrayList<Quad>();
        for (var element : elements) {
            var box = element.getAsJsonObject();
            var lo = vector(box.getAsJsonArray("from"), 3);
            var hi = vector(box.getAsJsonArray("to"), 3);
            var rotation = box.getAsJsonObject("rotation");
            for (var entry : box.getAsJsonObject("faces").entrySet()) {
                var face = entry.getValue().getAsJsonObject();
                int texture = textures.computeIfAbsent(resolve.apply(face.get("texture").getAsString()), k -> textures.size());
                int cull = face.has("cullface") ? side(face.get("cullface").getAsString()) : -1;
                int tint = face.has("tintindex") ? face.get("tintindex").getAsInt() : -1;
                var uv = face.has("uv") ? vector(face.getAsJsonArray("uv"), 4) : null;
                var attrs=face.deepCopy();
                inherit(attrs,box);
                quads.add(material(new Quad(texture, cull, tint, !box.has("shade") || box.get("shade").getAsBoolean(),
                        transform(vertices(lo, hi, side(entry.getKey()), uv, turns(face, "rotation")), rotation)),attrs));
            }
        }
        return textured(List.copyOf(textures.keySet()), fixed(quads), false);
    }

    // Resolve slots before collapsing to R196 icon names. Two slots may share a sprite but use different passes.
    static Model textured(List<Material> materials, Geometry mesh, boolean flatItem) {
        var textures = materials.stream().map(Material::sprite).toList();
        var model = new Model(textures, mesh);
        if (materials.stream().noneMatch(Material::forceTranslucent)) return model;
        var geometry = flatItem ? flat(materials.size()) : geometry(model);
        return new Model(textures, map(geometry, quad -> {
            if (!materials.get(quad.texture()).forceTranslucent()) return quad;
            var m = quad.material();
            return new Quad(quad.texture(), quad.cullFace(), quad.tint(), quad.shade(), quad.vertices(),
                    new RenderMaterial(RenderLayer.TRANSLUCENT, m.ambientOcclusion(), m.emission(), m.alpha(), m.doubleSided()));
        }));
    }

    static Geometry geometry(Model model) {
        if (model.geometry() != null) return model.geometry();
        if (model.textures().size() != 6) throw new IllegalArgumentException("Expected cube");
        var cube = new ArrayList<Quad>();
        for (int i = 0; i < 6; i++) cube.add(new Quad(i, i, 0, true,
                vertices(new float[3], new float[]{16,16,16}, i, null, 0)));
        return fixed(cube);
    }

    static Model combine(List<Model> parts) {
        return combine(parts, null);
    }

    static Model combine(List<Model> parts, List<Integer> order) {
        var textures = parts.stream().flatMap(p -> p.textures().stream()).toList();
        var children = parts.stream().map(Meshes::geometry).toList();
        int[] offsets = new int[parts.size() + 1];
        for (int i = 0; i < parts.size(); i++) offsets[i+1] = offsets[i] + parts.get(i).textures().size();
        if (order == null && parts.size()==1) return new Model(textures,children.getFirst());
        Geometry combined = (state,data,item) -> {
            var result = new ArrayList<Quad>();
            boolean ordered = item && order != null;
            for (int j = 0; j < (ordered ? order.size() : children.size()); j++) {
                int i = ordered ? order.get(j) : j;
                int size = offsets[i+1] - offsets[i];
                for (var q : children.get(i).quads(state,data,item)) {
                    result.add(new Quad(offsets[i] + Objects.checkIndex(q.texture(), size), q.cullFace(), q.tint(), q.shade(), q.vertices(),q.material()));
                }
            }
            return result;
        };
        if (order == null && children.stream().allMatch(Fixed.class::isInstance))
            combined = fixed(combined.quads(null,null,false));
        return new Model(textures,combined);
    }

    static final ScopedValue<Long> SEED = ScopedValue.newInstance();

    static Model empty() { return new Model(List.of(), (s,d,i) -> List.of()); }

    static Model weighted(List<Model> parts, List<Integer> weights, int salt) {
        if (parts.isEmpty()) throw new IllegalArgumentException("Empty variants");
        if (parts.size() == 1) return parts.getFirst();
        int[] ends = new int[parts.size()];
        var textures = new ArrayList<Identifier>();
        var children = new ArrayList<Geometry>();
        for (int i=0; i<parts.size(); i++) {
            ends[i] = Math.addExact(i == 0 ? 0 : ends[i-1], weights.get(i));
            int offset = textures.size();
            children.add(map(geometry(parts.get(i)),q -> new Quad(
                    offset+q.texture(),q.cullFace(),q.tint(),q.shade(),q.vertices(),q.material())));
            textures.addAll(parts.get(i).textures());
        }
        return new Model(textures,(state,data,item) -> {
            long n = SEED.orElse(0L) + 0x9e3779b97f4a7c15L * (salt+1);
            n = (n ^ (n >>> 30)) * 0xbf58476d1ce4e5b9L;
            n = (n ^ (n >>> 27)) * 0x94d049bb133111ebL;
            int pick = Math.floorMod(n ^ (n >>> 31),ends[ends.length-1]);
            int i=0;
            while (pick >= ends[i]) i++;
            return children.get(i).quads(state,data,item);
        });
    }

    static Model rotate(Model model, int x, int y, int z, boolean lock) {
        if (!lock && (x != 0 || y != 0 || z != 0) && model.geometry() == null)
            model = new Model(model.textures(),geometry(model));
        for (int i = 0; i < x; i++) model = turn(model, RX,lock);
        for (int i = 0; i < y; i++) model = turn(model, RY,lock);
        for (int i = 0; i < z; i++) model = turn(model, RZ,lock);
        return model;
    }

    private static Model turn(Model model, int[] sides, boolean lock) {
        if (model.geometry() == null) {
            var textures = new ArrayList<>(model.textures());
            for (int i = 0; i < 6; i++) textures.set(sides[i], model.textures().get(i));
            return new Model(textures);
        }
        return new Model(model.textures(), map(model.geometry(),q -> new Quad(q.texture(), q.cullFace() < 0 ? -1 : sides[q.cullFace()], q.tint(), q.shade(),
                        rotated(q.vertices(),sides,lock),q.material())));
    }

    private static List<Vertex> rotated(List<Vertex> vs,int[] sides,boolean lock) {
        int turns = 0;
        if (lock) {
            int face = normal(vs);
            int corner = CORNERS[face][0];
            int x = corner&1, y = (corner>>1)&1, z = corner>>2;
            int target = sides == RX ? x+2*(1-z)+4*y : sides == RY ? 1-z+2*y+4*x : y+2*(1-x)+4*z;
            while (CORNERS[sides[face]][turns] != target) turns++;
        }
        var result = new ArrayList<Vertex>(4);
        for (var v : vs) {
            float u=v.u(), w=v.v();
            for (int i=0;i<turns;i++) { float old=u; u=w; w=16-old; }
            result.add(sides == RX ? new Vertex(v.x(),16-v.z(),v.y(),u,w)
                    : sides == RY ? new Vertex(16-v.z(),v.y(),v.x(),u,w)
                    : new Vertex(v.y(),16-v.x(),v.z(),u,w));
        }
        return result;
    }

    static int normal(List<Vertex> vs) {
        var a=vs.get(0); var b=vs.get(1); var c=vs.get(2);
        float x=b.x()-a.x(), y=b.y()-a.y(), z=b.z()-a.z();
        float p=c.x()-a.x(), q=c.y()-a.y(), r=c.z()-a.z();
        float i=y*r-z*q, j=z*p-x*r, k=x*q-y*p;
        if (Math.abs(i)>Math.max(Math.abs(j),Math.abs(k))) return i<0 ? 4 : 5;
        return Math.abs(j)>Math.abs(k) ? (j<0 ? 0 : 1) : (k<0 ? 2 : 3);
    }

    private static List<Vertex> transform(List<Vertex> vertices, JsonObject rotation) {
        if (rotation == null) return vertices;
        int axis = switch (rotation.get("axis").getAsString()) {
            case "x" -> 0;
            case "y" -> 1;
            case "z" -> 2;
            default -> throw new IllegalArgumentException("Invalid rotation axis");
        };
        var origin = vector(rotation.getAsJsonArray("origin"), 3);
        double angle = Math.toRadians(rotation.get("angle").getAsDouble());
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double scale = rotation.has("rescale") && rotation.get("rescale").getAsBoolean()
                ? 1 / Math.max(Math.abs(cos), Math.abs(sin)) : 1;
        int a = (axis+1)%3, b = (axis+2)%3;
        return vertices.stream().map(v -> {
            float[] xyz = {v.x(), v.y(), v.z()};
            double u = xyz[a]-origin[a], w = xyz[b]-origin[b];
            xyz[a] = (float)(origin[a] + scale*(cos*u - sin*w));
            xyz[b] = (float)(origin[b] + scale*(sin*u + cos*w));
            return new Vertex(xyz[0],xyz[1],xyz[2],v.u(),v.v());
        }).toList();
    }
}
