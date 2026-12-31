package org.moddedmite.fishloader.builtin.highway.game.client.model;

import org.moddedmite.fishloader.builtin.highway.game.block.state.BlockOverrides;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.Resource;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;
import net.minecraft.data.AtlasIds;
import net.neoforged.neoforge.client.event.ModelEvent.Model;
import net.neoforged.neoforge.client.event.ModelEvent.Geometry;
import net.neoforged.neoforge.client.event.*;
import org.moddedmite.fishloader.api.event.ModEvents;
import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.world.level.block.state.StateDefinition;
import static net.minecraft.core.registries.BuiltInRegistries.*;

public final class ClientModels {
    record Baked(List<Icon> sprites, Geometry geometry) {
        Icon face(int side) { return geometry == null && sprites.size()==6 ? sprites.get(side) : sprites.getFirst(); }
    }
    private static final FileToIdConverter BLOCKSTATES = FileToIdConverter.json("blockstates");
    private static final FileToIdConverter ITEMS = FileToIdConverter.json("items");
    private static final FileToIdConverter MODELS = FileToIdConverter.json("models");
    private static final Baked ABSENT = new Baked(List.of(), null);

    private record Cube(List<Baked> states, Baked inventory, boolean geometry) {}
    static boolean hasGeometry(Block block) {
        var cube = terrain.cubes.get(block);
        return cube != null && cube.geometry;
    }
    static Baked baked(Block block, int index, boolean inventory) {
        var cube = terrain.cubes.get(block);
        if (cube == null) return null;
        return inventory ? cube.inventory : cube.states.get(cube.states.size() == 1 ? 0 : index);
    }

    private static volatile Map<Item, List<Icon>> pulls = Map.of();

    public static Icon bowFrame(Item bow, int stage) {
        var frames = pulls.get(bow);
        return frames == null || stage < 0 || stage >= frames.size() ? null : frames.get(stage);
    }

    public static int bowStage(float pull) {
        return pull >= 0.9F ? 2 : pull >= 0.65F ? 1 : pull > 0 ? 0 : -1;
    }

    private record Models(Map<Block,Cube> cubes, Map<Item,List<Icon>> layers, Map<Identifier,ItemPlan.Baked> plans) {}
    private static volatile Models terrain = new Models(Map.of(),Map.of(),Map.of());
    private static volatile Models objects = terrain;

    static ItemPlan.Baked plan(ItemStack stack) {
        var item = stack.getItem();
        var atlas = item instanceof ItemBlock ? terrain : objects;
        var id = stack.get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
        if (id != null && Boolean.valueOf(item instanceof ItemBlock).equals(ModelEvent.standalone().get(id))) {
            var model = extra.get(id);
            if (model != null) {
                var draw = new ItemPlan.Draw(model.sprites, model.geometry, Map.of());
                return context -> List.of(draw);
            }
        }
        var plan = atlas.plans.get(id == null ? ITEM.getKey(item) : id);
        if (plan != null) return plan;
        var target = id == null ? item : ITEM.getOptional(id).orElse(null);
        if (target != null && (target instanceof ItemBlock) == (item instanceof ItemBlock)) {
            if (target != item || stack.has(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA)) {
                var cube = target instanceof ItemBlock form ? atlas.cubes.get(form.getBlock()) : null;
                var icons = cube == null ? atlas.layers.get(target) : cube.inventory.sprites;
                if (icons != null && !icons.isEmpty()) {
                    var draw = new ItemPlan.Draw(icons, cube == null ? null : cube.inventory.geometry, Map.of());
                    return context -> List.of(draw);
                }
            }
        }
        return atlas.plans.get(ITEM.getKey(item));
    }

    public static List<ModelEvent.ItemPart> parts(ModelEvent.ItemContext context) {
        var plan = plan(context.stack());
        if (plan == null) {
            var icons = selected(context.stack(),context.holder(),context.display());
            if (icons.isEmpty()) return List.of();
            Geometry geometry = null;
            if (context.stack().getItem() instanceof ItemBlock form) {
                var cube = terrain.cubes.get(Block.blocksList[form.getBlockID()]);
                if (cube != null) geometry = cube.inventory.geometry;
            }
            return List.of(new ModelEvent.ItemPart(icons,geometry));
        }
        return plan.select(context).stream().map(d -> new ModelEvent.ItemPart(d.icons(),d.geometry())).toList();
    }

    public static List<Icon> selected(ItemStack stack, EntityLivingBase holder, String display) {
        var plan = plan(stack);
        if (plan == null) {
            if (stack.getItem() instanceof ItemBlock form) {
                var cube = terrain.cubes.get(Block.blocksList[form.getBlockID()]);
                if (cube != null) return cube.inventory.sprites;
            }
            return layers(stack.getItem());
        }
        return plan.select(new ModelEvent.ItemContext(stack,holder,display)).stream()
                .flatMap(draw -> draw.icons().stream()).toList();
    }

    private static volatile Map<Identifier, Baked> extra = Map.of();
    public static List<Icon> standalone(Identifier id) {
        var model = extra.get(id);
        return model == null ? List.of() : model.sprites;
    }
    public static Geometry standaloneGeometry(Identifier id) {
        var model = extra.get(id);
        return model == null ? null : model.geometry;
    }
    public static Geometry geometry(net.minecraft.world.level.block.state.BlockState state, boolean inventory) {
        if (state.isAir()) return null;
        var model = baked(state.block(), state.getStateIndex(), inventory);
        return model == null ? null : model.geometry;
    }
    private ClientModels() {}

    static List<ModelEvent.Quad> quads(Geometry geometry, net.minecraft.world.level.block.state.BlockState state,
            net.neoforged.neoforge.model.data.ModelData data, boolean item,int x,int y,int z) {
        long seed = x*3129871L ^ z*116129781L ^ y;
        return ScopedValue.where(Meshes.SEED,seed).call(() -> geometry.quads(state,data,item));
    }

    public static Icon world(Block block, IBlockAccess view, int x, int y, int z, int side) {
        var cube = terrain.cubes.get(block);
        if (side < 0 || side >= 6 || cube == null && !BlockOverrides.of(block).appearance()) return null;
        var state = org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement.renderState(block, view, x, y, z);
        if (state.getBlock() != block) return null;
        var pos = new net.minecraft.core.BlockPos(x,y,z);
        var face = EnumFace.get(side);
        if (BlockOverrides.of(block).appearance()) {
            var queryPos = new net.minecraft.core.BlockPos(face.getNeighborX(x),face.getNeighborY(y),face.getNeighborZ(z));
            var query = Highway.getBlockState(view,queryPos.getX(),queryPos.getY(),queryPos.getZ());
            state = state.getAppearance(view,pos,face,query,queryPos);
            if (state.isAir()) return null;
        }
        var data = state.getModelData(view, pos);
        state = ((net.neoforged.neoforge.common.extensions.IBlockExtension)state.block()).getModelState(state, data, face);
        if (state.isAir()) return null;
        cube = terrain.cubes.get(state.block());
        if (cube == null) return state.block() == block ? null : state.block().getIcon(side,state.metadata());
        int index = cube.states.size() == 1 ? 0 : state.getStateIndex();
        var baked = cube.states.get(index);
        if (baked.sprites.isEmpty()) return null;
        if (baked.geometry != null) for (var quad : quads(baked.geometry,state,data,false,x,y,z))
            if (quad.cullFace() == side || Meshes.normal(quad.vertices()) == side) return baked.sprites.get(quad.texture());
        return baked.face(side);
    }

    public static Icon inventory(Block block, int side) {
        var cube = terrain.cubes.get(block);
        return cube == null || cube.inventory.sprites.isEmpty() || side < 0 || side >= 6 ? null : cube.inventory.face(side);
    }

    public static List<Icon> layers(Item item) { return objects.layers.getOrDefault(item, List.of()); }
    public static Icon item(Item item) { return layers(item).isEmpty() ? null : layers(item).getFirst(); }

    private static JsonObject read(Resource resource, Identifier path) {
        try (var reader = new JsonReader(resource.openAsReader())) {
            reader.setStrictness(Strictness.STRICT);
            var result = object(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing data");
            return result;
        } catch (Exception e) {
            throw new IllegalArgumentException(path + " in " + resource.sourcePackId() + ": " + e.getMessage(), e);
        }
    }

    private static JsonObject object(JsonReader reader, int depth) throws IOException {
        if (depth > 32) throw new IOException("Model nesting too deep");
        var result = new JsonObject();
        reader.beginObject();
        while (reader.hasNext()) {
            String key = reader.nextName();
            if (result.has(key)) throw new IOException("Duplicate key " + key);
            result.add(key, value(reader, depth + 1));
        }
        reader.endObject();
        return result;
    }

    private static JsonElement value(JsonReader reader, int depth) throws IOException {
        if (depth > 32) throw new IOException("Model nesting too deep");
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> object(reader, depth);
            case BEGIN_ARRAY -> {
                var array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) array.add(value(reader, depth + 1));
                reader.endArray();
                yield array;
            }
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            case NUMBER -> new JsonPrimitive(new java.math.BigDecimal(reader.nextString()));
            case STRING -> new JsonPrimitive(reader.nextString());
            default -> throw new IOException("Unsupported value at " + reader.getPath());
        };
    }

    private static String sprite(Identifier texture, boolean block) {
        return AtlasSprites.physicalName(block ? AtlasIds.BLOCKS : AtlasIds.ITEMS, texture);
    }

    /** Register before stitching, then publish only sprites present in the finished atlas. */
    public interface SpriteState {
        Runnable highway$checkpoint();
        void highway$animation(AnimationMetadataSection animation);
    }
    public static final class SpriteCopy extends TextureAtlasSprite {
        public SpriteCopy(TextureAtlasSprite sprite) { super(sprite.getIconName()); copyFrom(sprite); }
    }

    public static Runnable checkpoint() {
        var previousTerrain=terrain;
        var previousObjects=objects;
        var previousExtra=extra;
        var previousPulls=pulls;
        var icons=ModelEvent.checkpoint();
        return () -> {
            terrain=previousTerrain;
            objects=previousObjects;
            extra=previousExtra;
            pulls=previousPulls;
            icons.run();
        };
    }

    public static Runnable prepare(ResourceManager manager, boolean block, IconRegister atlas, Function<String, Icon> lookup) {
        ModelEvent.prepare(block, atlas);
        var bows = new IdentityHashMap<Item, List<String>>();
        if (!block) ModelBindings.bows().forEach((bow, directory) -> {
            String base = directory + "/pulling_";
            var names = List.of(base + "0", base + "1", base + "2");
            names.forEach(atlas::registerIcon);
            bows.put(bow, names);
        });
        var resources = ClientResources.of(manager);
        var resolver = new ModelResolver(id -> {
            var file = MODELS.idToFile(id);
            return resources.getResource(file).map(resource -> read(resource, file));
        }, id -> {
            try {
                return resources.getResourceOrThrow(id).readAllAsString();
            } catch (IOException e) { throw new IllegalArgumentException("Cannot read " + id, e); }
        });
        var independent = new HashMap<Identifier,List<String>>();
        ModelEvent.standalone().forEach((id, kind) -> {
            if (kind != block) return;
            try {
                var names = resolver.resolve(id).textures().stream().map(t -> sprite(t, block)).toList();
                independent.put(id, names);
            } catch (RuntimeException e) { warn(id, e); }
        });
        // The inventory definition is keyed by the item, which need not share its block's name.
        record Pending(List<Model> models, ItemPlan plan, Item item, Block owner) {}
        var pending = new TreeMap<Identifier, Pending>();
        if (block) BLOCKSTATES.listMatchingResourceStacks(resources).forEach((file, stack) -> {
            var id = BLOCKSTATES.fileToId(file);
            var owner = BLOCK.getOptional(id).orElse(null);
            if (owner == null) return;
            var definition = StateDefinition.forBlock(owner);
            if (definition == null) return;
            if (definition.getStateCount() > 65536) {
                warn(id, new IllegalArgumentException("Too many model states"));
                return;
            }
            var rows = new ArrayList<Model>(Collections.nCopies(definition.getStateCount() + 1, null));
            for (var resource : stack) {
                try {
                    var layer = resolver.variants(read(resource, file), definition);
                    for (int i = 0; i < layer.size(); i++)
                        if (layer.get(i) != null) rows.set(i + 1, layer.get(i));
                } catch (RuntimeException error) {
                    var message = error.getCause() instanceof IOException ? error.getMessage()
                            : file + " in " + resource.sourcePackId() + ": " + error.getMessage();
                    System.err.println("[Highway] Ignoring " + message);
                }
            }
            pending.put(id, new Pending(rows, null, null, owner));
        });
        ITEMS.listMatchingResources(resources).forEach((file, resource) -> {
            var id = ITEMS.fileToId(file);
            var item = ITEM.getOptional(id).orElse(null);
            if (item != null && (item instanceof ItemBlock) != block) return;
            try {
                var definition = read(resource, file);
                var plan = new ItemPlan(resolver, definition, item instanceof ItemBlock);
                var inventory = plan.inventory();
                var previous = pending.get(id);
                var rows = previous == null ? new ArrayList<Model>(Collections.singletonList(null)) : previous.models;
                rows.set(0, inventory);
                pending.put(id, new Pending(rows, plan, item, previous == null ? null : previous.owner));
            } catch (RuntimeException e) { warn(id, e); }
        });
        return () -> {
            ModelEvent.publish(block, lookup);
            ModEvents.broadcast(() -> new TextureAtlasStitchedEvent(block, lookup));
            var next = new HashMap<>(extra);
            ModelEvent.standalone().forEach((id, kind) -> { if (kind == block) next.remove(id); });
            independent.forEach((id, names) -> {
                var icons = names.stream().map(lookup).toList();
                for (int i = 0; i < names.size(); i++)
                    if (icons.get(i) == null || !names.get(i).equals(icons.get(i).getIconName())) return;
                next.put(id, new Baked(icons, resolver.resolve(id).geometry()));
            });
            extra = Map.copyOf(next);
            var world = new IdentityHashMap<Block, List<Baked>>();
            var inventories = new IdentityHashMap<Block, Baked>();
            var flat = new IdentityHashMap<Item, List<Icon>>();
            var plans = new HashMap<Identifier,ItemPlan.Baked>();
            pending.forEach((id, rows) -> {
                try {
                    var icons = new ArrayList<List<Icon>>();
                    for (var model : rows.models) {
                        var row = new ArrayList<Icon>();
                        if (model != null) for (var texture : model.textures()) {
                            String name = sprite(texture, block);
                            var icon = lookup.apply(name);
                            if (icon == null || !name.equals(icon.getIconName())) {
                                row.clear();
                                break;
                            }
                            row.add(icon);
                        }
                        icons.add(List.copyOf(row));
                    }
                    var edited = new ArrayList<>(icons);
                    var geometry = new ArrayList<Geometry>();
                    for (int i = 0; i < rows.models.size(); i++) {
                        var model = rows.models.get(i);
                        geometry.add(model == null || icons.get(i).size() != model.textures().size() ? null : model.geometry());
                    }
                    ModEvents.broadcast(() -> new ModelEvent.ModifyBakingResult(id, block, edited, geometry));
                    if (edited.size() != icons.size()) throw new IllegalArgumentException("Changed state count");
                    for (int i = 0; i < edited.size(); i++) {
                        var row = List.copyOf(edited.get(i));
                        if (row.size() != icons.get(i).size() || row.stream().anyMatch(icon -> lookup.apply(icon.getIconName()) != icon))
                            throw new IllegalArgumentException("Invalid model replacement");
                        edited.set(i, row);
                    }
                    if (rows.owner != null) {
                        var baked = new ArrayList<Baked>();
                        for (int i = 1; i < edited.size(); i++) baked.add(new Baked(edited.get(i), geometry.get(i)));
                        world.put(rows.owner, List.copyOf(baked));
                    }
                    if (rows.plan != null && edited.getFirst().size() == rows.models.getFirst().textures().size()) {
                        var original = rows.models.getFirst().geometry();
                        var inventory = new Baked(edited.getFirst(), geometry.getFirst());
                        var plan = rows.plan.bake(inventory.sprites, original == inventory.geometry ? null : inventory.geometry);
                        if (plan != null) plans.put(id, plan);
                        if (rows.item instanceof ItemBlock form) inventories.put(form.getBlock(), inventory);
                        else if (rows.item != null) flat.put(rows.item, inventory.sprites);
                        else if (plan == null) {
                            var draw = new ItemPlan.Draw(inventory.sprites, inventory.geometry, Map.of());
                            plans.put(id, context -> List.of(draw));
                        }
                    }
                } catch (RuntimeException e) { warn(id, e); }
            });
            if (block) {
                var cubes = new IdentityHashMap<Block, Cube>();
                inventories.keySet().forEach(owner -> world.putIfAbsent(owner, List.of(ABSENT)));
                world.forEach((owner, states) -> {
                    var inventory = inventories.getOrDefault(owner, ABSENT);
                    cubes.put(owner, new Cube(states, inventory, inventory.geometry != null
                            || states.stream().anyMatch(row -> row.geometry != null)));
                });
                terrain = new Models(cubes, Map.of(), plans);
            } else {
                var frames = new IdentityHashMap<Item, List<Icon>>();
                bows.forEach((bow, names) -> {
                    var icons = names.stream().map(lookup).toList();
                    for (int i = 0; i < names.size(); i++)
                        if (icons.get(i) == null || !names.get(i).equals(icons.get(i).getIconName())) return;
                    frames.put(bow, icons);
                });
                pulls = frames;
                objects = new Models(Map.of(),flat,plans);
            }
            ModEvents.broadcast(() -> new ModelEvent.BakingCompleted(block));
            if (block) TerrainFaces.reload();
        };
    }

    private static void warn(Identifier id, RuntimeException error) {
        System.err.println("[Highway] Using original icons for " + id + ": " + error.getMessage());
    }
}
