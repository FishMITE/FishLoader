package net.minecraft.client.renderer.blockentity;

import net.minecraft.*;
import net.minecraft.resources.Identifier;

public interface BlockEntityRendererProvider<T extends TileEntity> {
    TileEntitySpecialRenderer create(Context context);

    record Context(TileEntityRenderer manager, Class<?> implementation) {
        public ModelBase bakeLayer(Identifier id) {
            return net.neoforged.neoforge.client.event.EntityRenderersEvent.bake(id);
        }
    }
}
