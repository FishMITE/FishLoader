package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import java.util.*;
import java.util.function.*;

public abstract class EntityRenderersEvent extends Event implements IModBusEvent {

    private static final Map<Identifier,Supplier<? extends ModelBase>> models = new HashMap<>();
    public static ModelBase bake(Identifier id) {
        return Objects.requireNonNull(models.get(id), id.toString()).get();
    }
    public static final class RegisterLayerDefinitions extends EntityRenderersEvent {
        public void registerLayerDefinition(Identifier id, Supplier<? extends ModelBase> factory) {
            if (models.putIfAbsent(id, Objects.requireNonNull(factory)) != null)
                throw new IllegalArgumentException("Duplicate layer " + id);
        }
    }
    /** Types 0 through 4 have built-in skins. R196 saves the type as a signed byte. */
    public static final class CreateSkullModels extends EntityRenderersEvent {
        private static final Map<Integer, ModelSkeletonHead> heads = new HashMap<>();
        private static final Map<Integer, ResourceLocation> textures = new HashMap<>();

        public void registerSkullModel(int type, Identifier layer, Identifier texture) {
            registerSkullModel(type, () -> (ModelSkeletonHead)bake(layer), texture);
        }

        public void registerSkullModel(int type, Supplier<? extends ModelSkeletonHead> factory, Identifier texture) {
            if (type < 5 || type > Byte.MAX_VALUE || heads.containsKey(type))
                throw new IllegalArgumentException("Invalid or occupied skull type " + type);
            var model = Objects.requireNonNull(factory.get());
            if (texture != null) textures.put(type, new ResourceLocation(texture.getNamespace(), texture.getPath(), false));
            heads.put(type, model);
        }

        public static ModelSkeletonHead model(int type, ModelSkeletonHead fallback) {
            return heads.getOrDefault(type, fallback);
        }
        public static ResourceLocation texture(int type, ResourceLocation fallback) {
            return textures.getOrDefault(type, fallback);
        }
    }

    public interface Layer {
        void render(RendererLivingEntity renderer, EntityLivingBase entity, float partial);
    }
    private record Binding(Class<? extends EntityLivingBase> target, Layer layer) {}
    private static final List<Binding> layers = new ArrayList<>();
    public static final class AddLayers extends EntityRenderersEvent {
        public void addLayer(Class<? extends EntityLivingBase> type, Layer layer) {
            layers.add(new Binding(type, layer));
        }
    }
    public static void draw(RendererLivingEntity renderer, EntityLivingBase entity, float partial) {
        if (layers.isEmpty() || entity.isInvisible()) return;
        for (var b : layers) if (b.target.isInstance(entity)) {
            org.lwjgl.opengl.GL11.glPushAttrib(0xfffff);
            org.lwjgl.opengl.GL11.glPushMatrix();
            try { b.layer.render(renderer, entity, partial); }
            finally {
                org.lwjgl.opengl.GL11.glPopMatrix();
                org.lwjgl.opengl.GL11.glPopAttrib();
            }
        }
    }
}
