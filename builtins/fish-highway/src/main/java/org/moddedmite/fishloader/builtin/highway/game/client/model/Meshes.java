package org.moddedmite.fishloader.builtin.highway.game.client.model;

import com.google.gson.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent.*;

final class Meshes {
    private static final List<String> SIDES = List.of("down","up","north","south","west","east");
    // Corner bits select high X, Y and Z respectively.
    private static final int[][] CORNERS = {{4,0,1,5},{2,6,7,3},{3,1,0,2},{6,4,5,7},{2,0,4,6},{7,5,1,3}};
    private static final int[] RX = {2,3,1,0,4,5}, RY = {0,1,5,4,2,3};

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

    private static float[] vector(JsonArray values, int size) {
        if (values.size() != size) throw new IllegalArgumentException("Expected vector length " + size);
        float[] result = new float[size];
        for (int i = 0; i < size; i++) result[i] = values.get(i).getAsFloat();
        return result;
    }

    private static List<Vertex> vertices(float[] lo, float[] hi, int side, float[] uv, int turns) {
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

    static Model parse(JsonArray elements, Function<String,Identifier> resolve) {
        var textures = new LinkedHashMap<Identifier,Integer>();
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
                quads.add(new Quad(texture, cull, tint, !box.has("shade") || box.get("shade").getAsBoolean(),
                        transform(vertices(lo, hi, side(entry.getKey()), uv, turns(face, "rotation")), rotation)));
            }
        }
        var baked = List.copyOf(quads);
        return new Model(List.copyOf(textures.keySet()), (state,data,item) -> baked);
    }

    private static Geometry geometry(Model model) {
        if (model.geometry() != null) return model.geometry();
        if (model.textures().size() != 6) throw new IllegalArgumentException("Expected cube");
        var cube = new ArrayList<Quad>();
        for (int i = 0; i < 6; i++) cube.add(new Quad(i, i, 0, true,
                vertices(new float[3], new float[]{16,16,16}, i, null, 0)));
        var baked = List.copyOf(cube);
        return (state,data,item) -> baked;
    }

    static Model combine(List<Model> parts) {
        return combine(parts, null);
    }

    static Model combine(List<Model> parts, List<Integer> order) {
        var textures = parts.stream().flatMap(p -> p.textures().stream()).toList();
        var children = parts.stream().map(Meshes::geometry).toList();
        int[] offsets = new int[parts.size() + 1];
        for (int i = 0; i < parts.size(); i++) offsets[i+1] = offsets[i] + parts.get(i).textures().size();
        return new Model(textures, (state,data,item) -> {
            var result = new ArrayList<Quad>();
            boolean ordered = item && order != null;
            for (int j = 0; j < (ordered ? order.size() : children.size()); j++) {
                int i = ordered ? order.get(j) : j;
                int size = offsets[i+1] - offsets[i];
                for (var q : children.get(i).quads(state,data,item)) {
                    result.add(new Quad(offsets[i] + Objects.checkIndex(q.texture(), size), q.cullFace(), q.tint(), q.shade(), q.vertices()));
                }
            }
            return result;
        });
    }

    static Model rotate(Model model, int x, int y) {
        for (int i = 0; i < x; i++) model = turn(model, RX);
        for (int i = 0; i < y; i++) model = turn(model, RY);
        return model;
    }

    private static Model turn(Model model, int[] sides) {
        if (model.geometry() == null) {
            var textures = new ArrayList<>(model.textures());
            for (int i = 0; i < 6; i++) textures.set(sides[i], model.textures().get(i));
            return new Model(textures);
        }
        return new Model(model.textures(), (state,data,item) -> model.geometry().quads(state,data,item).stream()
                .map(q -> new Quad(q.texture(), q.cullFace() < 0 ? -1 : sides[q.cullFace()], q.tint(), q.shade(),
                        q.vertices().stream().map(v -> sides == RX
                                ? new Vertex(v.x(), 16-v.z(), v.y(), v.u(), v.v())
                                : new Vertex(16-v.z(), v.y(), v.x(), v.u(), v.v())).toList())).toList());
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
