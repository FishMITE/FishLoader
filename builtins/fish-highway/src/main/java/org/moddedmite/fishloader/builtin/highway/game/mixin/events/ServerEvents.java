package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import java.util.function.BooleanSupplier;
import org.moddedmite.fishloader.builtin.highway.game.events.TickBudget;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(MinecraftServer.class)
public abstract class ServerEvents implements TickBudget {
    @Unique private BooleanSupplier fish$budget = () -> false;
    @Override public BooleanSupplier highway$budget() { return fish$budget; }

    @Unique private boolean fish$stopping;

    @Inject(method="run", at=@At("HEAD"))
    private void fish$before(CallbackInfo ci) {
        EVENT_BUS.post(new ServerAboutToStartEvent((MinecraftServer)(Object)this));
    }

    @Unique private WorldServer[] fish$loaded;

    @Inject(method="initialWorldChunkLoad", at=@At("HEAD"))
    private void fish$levels(CallbackInfo ci) {
        fish$loaded = ((MinecraftServer)(Object)this).worldServers.clone();
        for (WorldServer level : fish$loaded)
            if (level != null) EVENT_BUS.post(new LevelEvent.Load(level));
    }

    @Inject(method="initialWorldChunkLoad", at=@At("RETURN"))
    private void fish$starting(CallbackInfo ci) {
        EVENT_BUS.post(new ServerStartingEvent((MinecraftServer)(Object)this));
    }

    @Inject(method="run", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/server/MinecraftServer;getSystemTimeMillis()J"))
    private void fish$started(CallbackInfo ci) {
        EVENT_BUS.post(new ServerStartedEvent((MinecraftServer)(Object)this));
    }

    @Unique private boolean fish$stopped;

    @Inject(method="stopServer", at=@At("HEAD"))
    private void fish$stopping(CallbackInfo ci) {
        if (fish$stopping) return;
        fish$stopping = true;
        EVENT_BUS.post(new ServerStoppingEvent((MinecraftServer)(Object)this));
    }

    @Inject(method="stopServer", at=@At("RETURN"))
    private void fish$stopped(CallbackInfo ci) {
        if (fish$stopped) return;
        fish$stopped = true;
        if (fish$loaded != null) {
            for (WorldServer level : fish$loaded)
                if (level != null) EVENT_BUS.post(new LevelEvent.Unload(level));
            fish$loaded = null;
        }
        EVENT_BUS.post(new ServerStoppedEvent((MinecraftServer)(Object)this));
    }

    @Inject(method="tick", at=@At("HEAD"))
    private void fish$pre(CallbackInfo ci) {
        long deadline = System.nanoTime() + 50_000_000L;
        fish$budget = () -> deadline - System.nanoTime() > 0;
        org.moddedmite.fishloader.config.ConfigAccess.tick(true);
        net.neoforged.fml.config.ModConfig.tick(true);
        EVENT_BUS.post(new ServerTickEvent.Pre(fish$budget, (MinecraftServer)(Object)this));
    }

    @Inject(method="tick", at=@At("RETURN"))
    private void fish$post(CallbackInfo ci) {
        EVENT_BUS.post(new ServerTickEvent.Post(fish$budget, (MinecraftServer)(Object)this));
    }
}
