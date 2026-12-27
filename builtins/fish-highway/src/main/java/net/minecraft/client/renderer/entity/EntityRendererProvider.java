package net.minecraft.client.renderer.entity;

import net.minecraft.*;
import net.minecraft.resources.Identifier;

public interface EntityRendererProvider<T extends Entity> {
    Render create(Context context);

    record Context(RenderManager manager, Class<?> implementation) {
        public ModelBase bakeLayer(Identifier id) {
            return net.neoforged.neoforge.client.event.EntityRenderersEvent.bake(id);
        }
    }
}
