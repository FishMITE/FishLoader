package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import java.util.*;
import java.util.function.*;

public abstract class ModelEvent extends Event implements IModBusEvent {

    public record Material(boolean block, Identifier texture) {
        public String name() {
            String prefix = block ? "block/" : "item/";
            if (!texture.getPath().startsWith(prefix)) throw new IllegalArgumentException(texture.toString());
            return texture.getNamespace() + ":" + texture.getPath().substring(prefix.length());
        }
        public Icon sprite() { return (block ? blocks : items).get(name()); }
    }
    private static Map<String,Icon> blocks = Map.of(), items = Map.of();
    private static final Set<Material> materials = new LinkedHashSet<>();
    private static final Map<Identifier,Boolean> standalone = new LinkedHashMap<>();
    public interface Loader { List<Identifier> textures(com.google.gson.JsonObject model); }
    public static Loader loader(Identifier id) {
        return net.neoforged.neoforge.client.registries.NeoForgeClientRegistries.UNBAKED_MODEL_LOADER.getValueOrThrow(id);
    }
    public static Map<Identifier,Boolean> standalone() { return Collections.unmodifiableMap(standalone); }
    public static final class RegisterStandalone extends ModelEvent {
        public void register(Identifier model, boolean block) {
            if (standalone.putIfAbsent(model, block) != null) throw new IllegalArgumentException(model.toString());
        }
        public void registerSprite(Material material) { material.name(); materials.add(material); }
    }
    public static void prepare(boolean block, IconRegister atlas) {
        for (var m : materials) if (m.block == block) atlas.registerIcon(m.name());
    }
    public static void publish(boolean block, Function<String,Icon> lookup) {
        var next = new HashMap<String,Icon>();
        for (var m : materials) if (m.block == block) {
            var icon = lookup.apply(m.name());
            if (icon != null) next.put(m.name(), icon);
        }
        if (block) blocks = Map.copyOf(next); else items = Map.copyOf(next);
    }
    public static final class ModifyBakingResult extends ModelEvent {
        private final Identifier key;
        private final List<List<Icon>> faces;
        private final boolean block;
        public ModifyBakingResult(Identifier key, boolean block, List<List<Icon>> faces) {
            this.key = key;
            this.faces = faces;
            this.block = block;
        }
        public Identifier getKey() { return key; }
        public boolean isBlockAtlas() { return block; }
        public List<List<Icon>> getFaces() { return faces; }
    }
    public static final class BakingCompleted extends ModelEvent {
        private final boolean block;
        public BakingCompleted(boolean block) { this.block = block; }
        public boolean isBlockAtlas() { return block; }
    }
    public static List<Icon> getStandalone(Identifier id) {
        return org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels.standalone(id);
    }
}
