package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.events.TickBudget;
import net.minecraft.*;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(WorldServer.class)
public abstract class LevelEvents {
    @Unique private java.util.function.BooleanSupplier fish$budget() {
        var server = ((WorldServer)(Object)this).getMinecraftServer();
        return ((TickBudget)server).highway$budget();
    }

    @Inject(method="tick", at=@At("HEAD"))
    private void fish$pre(CallbackInfo ci) {
        EVENT_BUS.post(new LevelTickEvent.Pre(fish$budget(), (World)(Object)this));
    }

    @Inject(method="tick", at=@At("RETURN"))
    private void fish$post(CallbackInfo ci) {
        EVENT_BUS.post(new LevelTickEvent.Post(fish$budget(), (World)(Object)this));
    }

    @Inject(method="saveAllChunks", at=@At(value="INVOKE", target="Lnet/minecraft/WorldServer;saveLevel()V"))
    private void fish$save(CallbackInfo ci) {
        EVENT_BUS.post(new LevelEvent.Save((World)(Object)this));
    }

    @Inject(method="newExplosion", at=@At(value="INVOKE", target="Lnet/minecraft/Explosion;doExplosionA()V"),
            cancellable=true)
    private void fish$explode(CallbackInfoReturnable<Explosion> ci, @Local Explosion explosion) {
        if (EVENT_BUS.post(new ExplosionEvent.Start((World)(Object)this,explosion)).isCanceled())
            ci.setReturnValue(explosion);
    }

    @Inject(method = "createSpawnPosition", at = @At("HEAD"), cancellable = true)
    private void highway$spawnPosition(WorldSettings settings, CallbackInfo ci) {
        var world = (WorldServer)(Object)this;
        if (EVENT_BUS.post(new LevelEvent.CreateSpawnPosition(world, world.getWorldInfo())).isCanceled()) ci.cancel();
    }

    // R196 may retry its weighted selection sixteen times for one location.
    @WrapOperation(method = "getSuitableCreature", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/IChunkProvider;getPossibleCreatures(Lnet/minecraft/EnumCreatureType;III)Ljava/util/List;"))
    private List<SpawnListEntry> highway$spawns(IChunkProvider provider, EnumCreatureType type, int x, int y, int z,
            Operation<List<SpawnListEntry>> lookup, @Share("choices") LocalRef<List<SpawnListEntry>> choices) {
        if (choices.get() == null) {
            var initial = lookup.call(provider, type, x, y, z);
            var event = EVENT_BUS.post(new LevelEvent.PotentialSpawns((WorldServer)(Object)this, type,
                    new BlockPos(x, y, z), initial == null ? List.of() : initial));
            choices.set(event.isCanceled() ? List.of() : event.getSpawnerDataList());
        }
        return choices.get();
    }
}
