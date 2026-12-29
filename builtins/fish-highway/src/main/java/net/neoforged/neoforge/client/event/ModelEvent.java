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
    /** Positions and UVs are in model units (0..16). Vertices wind counterclockwise from outside. */
    public record Vertex(float x, float y, float z, float u, float v) {
        public Vertex {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)
                    || !Float.isFinite(u) || !Float.isFinite(v)) throw new IllegalArgumentException("Non-finite vertex");
        }
    }

    public enum RenderLayer { DEFAULT, SOLID, CUTOUT, CUTOUT_MIPPED, TRANSLUCENT }

    public record RenderMaterial(RenderLayer layer, boolean ambientOcclusion, int emission,
                                 float alpha, boolean doubleSided) {
        public static final RenderMaterial DEFAULT = new RenderMaterial(RenderLayer.DEFAULT,true,0,1,false);
        public RenderMaterial {
            Objects.requireNonNull(layer);
            if (emission < 0 || emission > 15 || !(alpha >= 0 && alpha <= 1))
                throw new IllegalArgumentException("Invalid material");
        }
        public boolean translucent(int nativePass) {
            return alpha < 1 || layer == RenderLayer.TRANSLUCENT || layer == RenderLayer.DEFAULT && nativePass == 1;
        }
    }

    /** Texture indexes address this model's stitched sprites. -1 disables culling or tint. */
    public record Quad(int texture, int cullFace, int tint, boolean shade, List<Vertex> vertices, RenderMaterial material) {
        public Quad(int texture,int cullFace,int tint,boolean shade,List<Vertex> vertices) {
            this(texture,cullFace,tint,shade,vertices,RenderMaterial.DEFAULT);
        }
        public Quad {
            Objects.requireNonNull(material);
            vertices = List.copyOf(vertices);
            if (vertices.size() != 4 || texture < 0 || cullFace < -1 || cullFace > 5 || tint < -1)
                throw new IllegalArgumentException("Invalid quad");
        }
    }

    @FunctionalInterface
    public interface Geometry {
        List<Quad> quads(net.minecraft.world.level.block.state.BlockState state,
                net.neoforged.neoforge.model.data.ModelData data, boolean inventory);
    }

    /** Without geometry, use six native block faces or ordered generated item layers. */
    public record Model(List<Identifier> textures, Geometry geometry) {
        public Model {
            textures = List.copyOf(textures);
            if (textures.isEmpty() && geometry == null) throw new IllegalArgumentException("Empty model");
        }
        public Model(List<Identifier> textures) { this(textures, null); }
    }

    public interface Loader { Model read(com.google.gson.JsonObject model); }
    public static Loader loader(Identifier id) {
        return net.neoforged.neoforge.client.registries.NeoForgeClientRegistries.UNBAKED_MODEL_LOADER.getValueOrThrow(id);
    }
    public static Map<Identifier,Boolean> standalone() { return Collections.unmodifiableMap(standalone); }
    public record ItemContext(ItemStack stack, EntityLivingBase holder, String display) {}
    @FunctionalInterface public interface ItemProperty {
        Object value(ItemContext context);
    }
    private static final Map<Identifier,ItemProperty> properties = new LinkedHashMap<>();
    public static ItemProperty property(Identifier id) { return properties.get(id); }

    public static final class RegisterStandalone extends ModelEvent {
        public void registerProperty(Identifier id, ItemProperty property) {
            if (properties.putIfAbsent(id,Objects.requireNonNull(property)) != null)
                throw new IllegalArgumentException("Duplicate property " + id);
        }
        public void register(Identifier model, boolean block) {
            if (standalone.putIfAbsent(model, block) != null) throw new IllegalArgumentException(model.toString());
        }
        public void registerSprite(Material material) { material.name(); materials.add(material); }
    }
    public static void prepare(boolean block, IconRegister atlas) {
        for (var m : materials) if (m.block == block) atlas.registerIcon(m.name());
    }
    public static Runnable checkpoint() {
        var oldBlocks=blocks;
        var oldItems=items;
        return () -> { blocks=oldBlocks; items=oldItems; };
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
        private final List<Geometry> geometry;
        public ModifyBakingResult(Identifier key, boolean block, List<List<Icon>> faces, List<Geometry> geometry) {
            this.geometry = geometry;
            this.key = key;
            this.faces = faces;
            this.block = block;
        }
        public Identifier getKey() { return key; }
        public boolean isBlockAtlas() { return block; }
        public List<List<Icon>> getFaces() { return faces; }
        /** Row zero is the inventory model, subsequent rows are indexed by block state + 1. */
        public Geometry getGeometry(int row) { return geometry.get(row); }
        public void setGeometry(int row, Geometry value) {
            if (faces.get(row).isEmpty()) throw new IllegalArgumentException("Missing sprites");
            geometry.set(row, Objects.requireNonNull(value));
        }
    }
    public static final class BakingCompleted extends ModelEvent {
        private final boolean block;
        public BakingCompleted(boolean block) { this.block = block; }
        public boolean isBlockAtlas() { return block; }
    }
    public record ItemPart(List<Icon> sprites, Geometry geometry) {
        public ItemPart { sprites=List.copyOf(sprites); }
    }

    public static List<ItemPart> getItemParts(ItemContext context) {
        return org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels.parts(context);
    }

    public static List<Icon> getItemSprites(ItemContext context) {
        return org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels.selected(
                context.stack(),context.holder(),context.display());
    }
    public static List<Icon> getStandalone(Identifier id) {
        return org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels.standalone(id);
    }

    public static Geometry getStandaloneGeometry(Identifier id) {
        return org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels.standaloneGeometry(id);
    }
}
