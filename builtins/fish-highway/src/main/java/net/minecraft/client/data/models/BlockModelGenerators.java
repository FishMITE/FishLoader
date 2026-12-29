package net.minecraft.client.data.models;

import com.google.gson.*;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;

public final class BlockModelGenerators {
    private final ModelProvider output;

    BlockModelGenerators(ModelProvider output) { this.output = output; }

    public void createTrivialCube(Identifier block) {
        var model = block.withPrefix("block/");
        cube(model, model);
        variants(block, Map.of("", new Variant(model, 0)), model);
    }

    public void cube(Identifier model, Identifier texture) {
        output.model(model, "block/cube_all", Map.of("all", texture));
    }

    public void cubeColumn(Identifier model, Identifier end, Identifier side) {
        output.model(model, "block/cube_column", Map.of("end", end, "side", side));
    }

    public void createPillar(Identifier block, Identifier end, Identifier side) {
        var vertical = block.withPrefix("block/");
        var horizontal = vertical.withSuffix("_horizontal");
        cubeColumn(vertical, end, side);
        output.model(horizontal, "block/cube_column_horizontal", Map.of("end", end, "side", side));
        var map = new LinkedHashMap<String, Variant>();
        map.put("axis=y", new Variant(vertical, 0, 0, false));
        map.put("axis=z", new Variant(horizontal, 90, 0, false));
        map.put("axis=x", new Variant(horizontal, 90, 90, false));
        variants(block, map, vertical);
    }

    public void createCrossBlock(Identifier block) {
        createCrossBlock(block, block.withPrefix("block/"));
    }

    public void createCrossBlock(Identifier block, Identifier texture) {
        var model = block.withPrefix("block/");
        output.model(model, "block/cross", Map.of("cross", texture));
        variants(block, Map.of("", new Variant(model, 0)), model);
    }

    public void createHorizontalFacingBlock(Identifier block, Identifier front, Identifier side, Identifier top) {
        var model = block.withPrefix("block/");
        output.model(model, "block/orientable", Map.of("front", front, "side", side, "top", top));
        variants(block, Map.of("facing=north", new Variant(model, 0), "facing=east", new Variant(model, 90),
                "facing=south", new Variant(model, 180), "facing=west", new Variant(model, 270)), model);
    }

    public void createOrientableBlock(Identifier block, Identifier front, Identifier side, Identifier top, Identifier bottom) {
        var model = block.withPrefix("block/");
        output.model(model, "block/orientable_with_bottom", Map.of("front", front, "side", side, "top", top, "bottom", bottom));
        variants(block, Map.of("facing=north", new Variant(model, 0), "facing=east", new Variant(model, 90),
                "facing=south", new Variant(model, 180), "facing=west", new Variant(model, 270)), model);
    }

    public void createSlab(Identifier block, Identifier fullBlockModel, Identifier bottom, Identifier top, Identifier side) {
        var slab = block.withPrefix("block/");
        var slabTop = slab.withSuffix("_top");
        var textures = Map.of("bottom", bottom, "top", top, "side", side);
        output.model(slab, "block/slab", textures);
        output.model(slabTop, "block/slab_top", textures);
        var map = new LinkedHashMap<String, Variant>();
        map.put("type=bottom", new Variant(slab, 0));
        map.put("type=top", new Variant(slabTop, 0));
        map.put("type=double", new Variant(fullBlockModel, 0));
        variants(block, map, slab);
    }

    public void createStairs(Identifier block, Identifier bottom, Identifier top, Identifier side) {
        var straight = block.withPrefix("block/");
        var inner = straight.withSuffix("_inner");
        var outer = straight.withSuffix("_outer");
        var textures = Map.of("bottom", bottom, "top", top, "side", side);
        output.model(straight, "block/stairs", textures);
        output.model(inner, "block/inner_stairs", textures);
        output.model(outer, "block/outer_stairs", textures);
        var map = new LinkedHashMap<String, Variant>();
        String[] facings = {"east", "west", "south", "north"};
        int[] baseY = {0, 180, 90, 270};
        for (int i = 0; i < facings.length; i++) {
            String f = facings[i];
            int y = baseY[i];
            int leftY = (y + 270) % 360;
            int rightTopY = (y + 90) % 360;
            map.put("facing=" + f + ",half=bottom,shape=straight", new Variant(straight, 0, y, y != 0));
            map.put("facing=" + f + ",half=bottom,shape=outer_right", new Variant(outer, 0, y, y != 0));
            map.put("facing=" + f + ",half=bottom,shape=outer_left", new Variant(outer, 0, leftY, leftY != 0));
            map.put("facing=" + f + ",half=bottom,shape=inner_right", new Variant(inner, 0, y, y != 0));
            map.put("facing=" + f + ",half=bottom,shape=inner_left", new Variant(inner, 0, leftY, leftY != 0));
            map.put("facing=" + f + ",half=top,shape=straight", new Variant(straight, 180, y, true));
            map.put("facing=" + f + ",half=top,shape=outer_right", new Variant(outer, 180, rightTopY, true));
            map.put("facing=" + f + ",half=top,shape=outer_left", new Variant(outer, 180, y, true));
            map.put("facing=" + f + ",half=top,shape=inner_right", new Variant(inner, 180, rightTopY, true));
            map.put("facing=" + f + ",half=top,shape=inner_left", new Variant(inner, 180, y, true));
        }
        variants(block, map, straight);
    }

    public record Variant(Identifier model, int x, int y, boolean uvLock) {
        public Variant(Identifier model, int y) {
            this(model, 0, y, false);
        }

        public Variant(Identifier model, int x, int y) {
            this(model, x, y, false);
        }

        public Variant {
            if (x < 0 || x >= 360 || x % 90 != 0) throw new IllegalArgumentException("Invalid x rotation " + x);
            if (y < 0 || y >= 360 || y % 90 != 0) throw new IllegalArgumentException("Invalid y rotation " + y);
        }
    }

    public record Weighted(Variant variant,int weight) {
        public Weighted {
            if (weight<=0) throw new IllegalArgumentException("Non-positive model weight");
        }
    }

    public record Part(JsonObject when,List<Weighted> apply) {
        public Part { apply=List.copyOf(apply); }
    }

    private JsonElement choices(Identifier block,List<Weighted> entries) {
        if (entries.isEmpty()) throw new IllegalArgumentException("No variants for "+block);
        var array=new JsonArray();
        for (var entry:entries) {
            var v=entry.variant();
            output.reference(block,"variant.model",v.model(),false);
            var json=new JsonObject();
            json.addProperty("model",v.model().toString());
            if (v.x()!=0) json.addProperty("x",v.x());
            if (v.y()!=0) json.addProperty("y",v.y());
            if (v.uvLock()) json.addProperty("uvlock",true);
            if (entry.weight()!=1) json.addProperty("weight",entry.weight());
            array.add(json);
        }
        return array.size()==1 ? array.get(0) : array;
    }

    public void variants(Identifier block, Map<String, Variant> choices, Identifier inventory) {
        var rows=new LinkedHashMap<String,List<Weighted>>();
        choices.forEach((key,value)->rows.put(key,List.of(new Weighted(value,1))));
        weightedVariants(block,rows,inventory);
    }

    public void weightedVariants(Identifier block,Map<String,List<Weighted>> rows,Identifier inventory) {
        if (rows.isEmpty()) throw new IllegalArgumentException("No variants for "+block);
        var variants=new JsonObject();
        rows.forEach((key,row)->variants.add(key,choices(block,row)));
        var json=new JsonObject();
        json.add("variants",variants);
        output.write("blockstates",block,json);
        if (inventory!=null) output.item(block,inventory);
    }

    public void multipart(Identifier block,List<Part> parts,Identifier inventory) {
        var rows=new JsonArray();
        for (var part:parts) {
            var row=new JsonObject();
            if (part.when()!=null) row.add("when",part.when().deepCopy());
            row.add("apply",choices(block,part.apply()));
            rows.add(row);
        }
        var json=new JsonObject();
        json.add("multipart",rows);
        output.write("blockstates",block,json);
        if (inventory!=null) output.item(block,inventory);
    }

    public void cubeBottomTop(Identifier model, Identifier bottom, Identifier top, Identifier side) {
        output.model(model, "block/cube_bottom_top", Map.of("bottom", bottom, "top", top, "side", side));
    }
}
