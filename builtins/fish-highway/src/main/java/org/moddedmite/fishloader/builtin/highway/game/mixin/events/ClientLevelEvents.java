package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.WorldClient;
import net.minecraft.Entity;
import org.moddedmite.fishloader.builtin.highway.game.events.JoinAdmission;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(WorldClient.class)
public abstract class ClientLevelEvents {
    @org.spongepowered.asm.mixin.Unique
    private final java.util.Map<Integer,Entity> highway$parts = new java.util.HashMap<>();

    @Inject(method="onEntityAdded", at=@At("HEAD"))
    private void highway$addParts(Entity parent, CallbackInfo ci) {
        var parts = parent.getParts();
        if (parts != null) for (var part : parts) highway$parts.put(part.entityId,part);
    }

    @Inject(method="onEntityRemoved", at=@At("HEAD"))
    private void highway$removeParts(Entity parent, CallbackInfo ci) {
        var parts = parent.getParts();
        if (parts != null) for (var part : parts)
            if (highway$parts.get(part.entityId) == part) highway$parts.remove(part.entityId);
    }

    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="getEntityByID", at=@At("RETURN"))
    private Entity highway$findPart(Entity found, int id) {
        return found == null ? highway$parts.get(id) : found;
    }

    @WrapMethod(method="addEntityToWorld")
    private void fish$track(int id, Entity entity, Operation<Void> original) {
        var admission = new JoinAdmission();
        int previousId = entity.entityId;
        entity.entityId = id;
        if (!admission.admit(entity, (WorldClient)(Object)this)) {
            entity.entityId = previousId;
            return;
        }
        ScopedValue.where(JoinAdmission.CURRENT, admission).run(() -> original.call(id, entity));
    }

    @WrapMethod(method="spawnEntityInWorld")
    private boolean fish$spawn(Entity entity, Operation<Boolean> original) {
        var level = (WorldClient)(Object)this;
        if (JoinAdmission.approved(entity, level)) return original.call(entity);
        var admission = new JoinAdmission();
        return admission.admit(entity, level) && ScopedValue.where(JoinAdmission.CURRENT, admission)
                .call(() -> original.call(entity));
    }

    @Inject(method="<init>", at=@At("RETURN"))
    private void fish$load(CallbackInfo ci) {
        EVENT_BUS.post(new LevelEvent.Load((WorldClient)(Object)this));
    }

    @Inject(method="tick", at=@At("HEAD"))
    private void fish$pre(CallbackInfo ci) {
        EVENT_BUS.post(new LevelTickEvent.Pre(() -> true, (WorldClient)(Object)this));
    }

    @Inject(method="tick", at=@At("RETURN"))
    private void fish$post(CallbackInfo ci) {
        EVENT_BUS.post(new LevelTickEvent.Post(() -> true, (WorldClient)(Object)this));
    }
}
