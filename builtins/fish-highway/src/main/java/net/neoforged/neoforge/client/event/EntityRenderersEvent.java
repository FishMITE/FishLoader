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
