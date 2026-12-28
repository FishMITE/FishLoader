package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import java.util.Map;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.*;
import static net.minecraft.core.registries.BuiltInRegistries.*;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;

@Mixin(value = RenderManager.class, priority = 800)
public abstract class InstallEntityRenderers {
    @Shadow private Map<Class<?>, Render> entityRenderMap;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fish$install(CallbackInfo ci) {
        var manager = (RenderManager)(Object)this;
        for (var id : ENTITY_RENDERER.keySet()) {
            var type = EntityBindings.renderClass(ENTITY_TYPE.getValueOrThrow(id));
            var renderer = ENTITY_RENDERER.getValueOrThrow(id).create(
                    new EntityRendererProvider.Context(manager, type));
            if (entityRenderMap.putIfAbsent(type, java.util.Objects.requireNonNull(renderer)) != null)
                throw new IllegalStateException("Renderer already bound for " + id + " " + type);
            renderer.setRenderManager(manager);
        }
    }
}
