package org.moddedmite.fishloader.builtin.highway.game.client.model;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.client.particle.*;
import net.neoforged.neoforge.client.event.*;
import org.moddedmite.fishloader.api.event.ModEvents;
import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import net.minecraft.world.level.block.state.StateDefinition;
import static net.minecraft.core.registries.BuiltInRegistries.*;

public final class ClientModels {
    private record Cube(List<List<Icon>> states, List<Icon> inventory) {}
    private static volatile Map<Block, Cube> blocks = Map.of();
    private static volatile Map<Item, List<Icon>> pulls = Map.of();

    public static Icon bowFrame(Item bow, int stage) {
        var frames = pulls.get(bow);
        return frames == null || stage < 0 || stage >= frames.size() ? null : frames.get(stage);
    }

    public static int bowStage(float pull) {
        return pull >= 0.9F ? 2 : pull >= 0.65F ? 1 : pull > 0 ? 0 : -1;
    }

    private static volatile Map<Item, Icon> items = Map.of();

    private static final Map<Identifier,List<Icon>> extra = new HashMap<>();
    public static List<Icon> standalone(Identifier id) { return extra.getOrDefault(id, List.of()); }
    private ClientModels() {}

    public static Icon world(Block block, IBlockAccess view, int x, int y, int z, int side) {
        var cube = blocks.get(block);
        if (cube == null || side < 0 || side >= 6) return null;
        var state = Highway.getBlockState(view, x, y, z);
        if (state.getBlock() != block) return null;
        int index = cube.states.size() == 1 ? 0 : state.getStateIndex();
        return cube.states.get(index).get(side);
    }

    public static Icon inventory(Block block, int side) {
        var cube = blocks.get(block);
        return cube == null || cube.inventory.isEmpty() || side < 0 || side >= 6 ? null : cube.inventory.get(side);
    }

    public static Icon item(Item item) { return items.get(item); }

    private static JsonObject read(ResourceManager manager, String folder, Identifier id) {
        var path = new ResourceLocation(id.getNamespace(), folder + "/" + id.getPath() + ".json", false);
        try (var reader = new JsonReader(new InputStreamReader(manager.getResource(path).getInputStream(), StandardCharsets.UTF_8))) {
            reader.setStrictness(Strictness.STRICT);
            var result = object(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing data");
            return result;
        } catch (Exception e) {
            throw new IllegalArgumentException(path + ": " + e.getMessage(), e);
        }
    }

    private static JsonObject object(JsonReader reader, int depth) throws IOException {
        if (depth > 8) throw new IOException("Model nesting too deep");
        var result = new JsonObject();
        reader.beginObject();
        while (reader.hasNext()) {
            String key = reader.nextName();
            if (result.has(key)) throw new IOException("Duplicate key " + key);
            switch (reader.peek()) {
                case BEGIN_OBJECT -> result.add(key, object(reader, depth + 1));
                case NUMBER -> result.addProperty(key, reader.nextInt());
                case STRING -> result.addProperty(key, reader.nextString());
                default -> throw new IOException("Unsupported value at " + reader.getPath());
            }
        }
        reader.endObject();
        return result;
    }

    private static List<Map<String,String>> states(Block block) {
        var definition = StateDefinition.forBlock(block);
        if (definition == null) return List.of(Map.of());
        if (definition.getStateCount() > 65536) throw new IllegalArgumentException("Too many model states");
        var result = new ArrayList<Map<String,String>>();
        for (int i = 0; i < definition.getStateCount(); i++) {
            var state = definition.state(i);
            var values = new HashMap<String,String>();
            for (var prop : definition.getProperties()) values.put(prop.getName(), BlockItemState.name(state, prop));
            result.add(values);
        }
        return result;
    }

    private static String sprite(Identifier texture, boolean block) {
        String prefix = block ? "block/" : "item/";
        if (!texture.getPath().startsWith(prefix) || texture.getPath().length() == prefix.length())
            throw new IllegalArgumentException("Expected " + prefix + " texture " + texture);
        return texture.getNamespace() + ":" + texture.getPath().substring(prefix.length());
    }

    /** Register before stitching, then publish only sprites present in the finished atlas. */
    public static Runnable prepare(ResourceManager manager, boolean block, IconRegister atlas, Function<String, Icon> lookup) {
        ModelEvent.prepare(block, atlas);
        var bows = new IdentityHashMap<Item, List<String>>();
        if (!block) ModelBindings.bows().forEach((bow, directory) -> {
            String base = directory + "/pulling_";
            var names = List.of(base + "0", base + "1", base + "2");
            names.forEach(atlas::registerIcon);
            bows.put(bow, names);
        });
        Runnable particles = block ? ParticleSprites.prepare(manager, atlas, lookup) : () -> {};
        var resolver = new ModelResolver(id -> read(manager, "models", id));
        var independent = new HashMap<Identifier,List<String>>();
        ModelEvent.standalone().forEach((id, kind) -> {
            if (kind != block) return;
            try {
                var names = resolver.resolve(id).stream().map(t -> sprite(t, block)).toList();
                if (names.size() != (block ? 6 : 1)) throw new IllegalArgumentException("Wrong layout");
                names.forEach(atlas::registerIcon);
                independent.put(id, names);
            } catch (RuntimeException e) { warn(id, e); }
        });
        var pending = new LinkedHashMap<Identifier, List<List<String>>>();
        for (var id : ModelBindings.models(block)) {
            try {
                var rows = new ArrayList<List<Identifier>>();
                if (block && !ITEM.containsKey(id)) rows.add(List.of());
                else rows.add(resolver.item(read(manager, "items", id), block));
                if (block) rows.addAll(resolver.variants(read(manager, "blockstates", id), states(BLOCK.getValueOrThrow(id))));
                else ITEM.getValueOrThrow(id);
                var names = rows.stream().map(row -> row.stream().map(t -> sprite(t, block)).toList()).toList();
                names.stream().flatMap(List::stream).distinct().forEach(atlas::registerIcon);
                pending.put(id, names);
            } catch (RuntimeException e) { warn(id, e); }
        }
        return () -> {
            ModelEvent.publish(block, lookup);
            particles.run();
            ModEvents.broadcast(() -> new TextureAtlasStitchedEvent(block, lookup));
            ModelEvent.standalone().forEach((id, kind) -> { if (kind == block) extra.remove(id); });
            independent.forEach((id, names) -> {
                var icons = names.stream().map(lookup).toList();
                if (icons.stream().noneMatch(Objects::isNull)) extra.put(id, icons);
            });
            var cubes = new IdentityHashMap<Block, Cube>();
            var flat = new IdentityHashMap<Item, Icon>();
            pending.forEach((id, rows) -> {
                try {
                    var icons = rows.stream().map(row -> row.stream().map(name -> {
                        var icon = lookup.apply(name);
                        if (icon == null || !name.equals(icon.getIconName()))
                            throw new IllegalArgumentException("Missing sprite " + name);
                        return icon;
                    }).toList()).toList();
                    var edited = new ArrayList<>(icons);
                    ModEvents.broadcast(() -> new ModelEvent.ModifyBakingResult(id, block, edited));
                    if (edited.size() != icons.size()) throw new IllegalArgumentException("Changed state count");
                    for (int i = 0; i < edited.size(); i++) {
                        var row = List.copyOf(edited.get(i));
                        if (row.size() != icons.get(i).size() || row.stream().anyMatch(icon -> lookup.apply(icon.getIconName()) != icon))
                            throw new IllegalArgumentException("Invalid model replacement");
                        edited.set(i, row);
                    }
                    if (block) cubes.put(BLOCK.getValueOrThrow(id), new Cube(List.copyOf(edited.subList(1, edited.size())), edited.getFirst()));
                    else flat.put(ITEM.getValueOrThrow(id), edited.getFirst().getFirst());
                } catch (RuntimeException e) { warn(id, e); }
            });
            if (block) blocks = cubes;
            else {
                var frames = new IdentityHashMap<Item, List<Icon>>();
                bows.forEach((bow, names) -> {
                    var icons = names.stream().map(lookup).toList();
                    for (int i = 0; i < names.size(); i++)
                        if (icons.get(i) == null || !names.get(i).equals(icons.get(i).getIconName())) return;
                    frames.put(bow, icons);
                });
                pulls = frames;
                items = flat;
            }
            ModEvents.broadcast(() -> new ModelEvent.BakingCompleted(block));
        };
    }

    private static void warn(Identifier id, RuntimeException error) {
        System.err.println("[Highway] Using original icons for " + id + ": " + error.getMessage());
    }
}
