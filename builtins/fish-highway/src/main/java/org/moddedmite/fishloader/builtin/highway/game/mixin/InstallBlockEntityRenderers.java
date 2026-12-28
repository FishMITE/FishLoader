package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import java.util.Map;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.*;
import static net.minecraft.core.registries.BuiltInRegistries.*;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;

@Mixin(value = TileEntityRenderer.class, priority = 800)
public abstract class InstallBlockEntityRenderers {
    @Shadow private Map<Class<?>, TileEntitySpecialRenderer> specialRendererMap;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fish$install(CallbackInfo ci) {
        var manager = (TileEntityRenderer)(Object)this;
        for (var id : BLOCK_ENTITY_RENDERER.keySet()) {
            var type = EntityBindings.renderClass(BLOCK_ENTITY_TYPE.getValueOrThrow(id));
            var renderer = BLOCK_ENTITY_RENDERER.getValueOrThrow(id).create(
                    new BlockEntityRendererProvider.Context(manager, type));
            if (specialRendererMap.putIfAbsent(type, java.util.Objects.requireNonNull(renderer)) != null)
                throw new IllegalStateException("Renderer already bound for " + id + " " + type);
            renderer.setTileEntityRenderer(manager);
        }
    }
}
