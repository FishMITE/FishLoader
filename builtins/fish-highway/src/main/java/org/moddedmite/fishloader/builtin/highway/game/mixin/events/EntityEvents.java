package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.Chunk;
import net.minecraft.Entity;
import org.moddedmite.fishloader.builtin.highway.game.events.EntityPoses;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.EntitySizeAccessor;
import net.minecraft.world.entity.EntityDimensions;
import net.neoforged.neoforge.event.entity.EntityEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.SectionMoves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Entity.class)
public abstract class EntityEvents implements org.moddedmite.fishloader.builtin.highway.game.events.LevelMembership {
    @org.spongepowered.asm.mixin.Unique private boolean highway$added;
    @org.spongepowered.asm.mixin.Unique private java.util.Collection<net.minecraft.EntityItem> highway$drops;

    public boolean highway$added() { return highway$added; }
    public void highway$membership(boolean added) {
        if (added == highway$added) return;
        highway$added = added;
        var extension = (net.neoforged.neoforge.common.extensions.IEntityExtension)this;
        if (added) extension.onAddedToLevel();
        else extension.onRemovedFromLevel();
    }

    public java.util.Collection<net.minecraft.EntityItem> highway$drops() { return highway$drops; }
    public java.util.Collection<net.minecraft.EntityItem> highway$drops(java.util.Collection<net.minecraft.EntityItem> drops) {
        var previous = highway$drops;
        highway$drops = drops;
        return previous;
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method="dropItemStack(Lnet/minecraft/ItemStack;F)Lnet/minecraft/EntityItem;",
            at=@At(value="INVOKE", target="Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean highway$capture(net.minecraft.World world, Entity item) {
        if (highway$drops == null) return world.spawnEntityInWorld(item);
        if (org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.captureFor(
                (Entity)(Object)this, (net.minecraft.EntityItem)item)) return true;
        return highway$drops.add((net.minecraft.EntityItem)item);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void highway$constructed(CallbackInfo ci) {
        var self = (Entity)(Object)this;
        // The base constructor assigns width and height directly. Resolve the initial
        // dimensions through the same path as subsequent size requests.
        ((EntitySizeAccessor)self).highway$setSize(self.width, self.height);
        EVENT_BUS.post(new EntityEvent.EntityConstructing(self));
    }

    @WrapMethod(method = "setSize")
    private void highway$size(float width, float height, Operation<Void> original) {
        var self = (Entity)(Object)this;
        var pose = EntityPoses.requested(self);
        var size = EVENT_BUS.post(new EntityEvent.Size(self, pose,
                new EntityDimensions(self.width, self.height), new EntityDimensions(width, height))).getNewSize();
        original.call(size.width(), size.height());
    }

    @WrapMethod(method = "transferToChunk")
    private void highway$transfer(Chunk target, Operation<Void> original) {
        var self = (Entity)(Object)this;
        var previous = target == null ? null : SectionMoves.current(self);
        original.call(target);
        SectionMoves.moved(self, previous);
    }
}
