package example;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "highway_example")
public final class EventProbe {
    static final class Check extends Event implements ICancellableEvent {}
    private static int calls;
    private static int phase;

    @EventBusSubscriber(net.fabricmc.api.EnvType.CLIENT)
    public static class ClientOnly {
        @SubscribeEvent
        static void onServer(FMLDedicatedServerSetupEvent event) {
            throw new AssertionError("Client subscriber loaded on server");
        }
    }

    static void verify() {
        var local = org.moddedmite.fishloader.api.event.ModEvents.get("highway_example");
        if (local == org.moddedmite.fishloader.api.event.ModEvents.get("fish-highway"))
            throw new AssertionError("Shared mod bus");
        if (!NeoForge.EVENT_BUS.post(new Check()).isCanceled() || calls != 2)
            throw new AssertionError("Game subscriber discovery");
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void cancel(Check event) {
        calls++;
        event.setCanceled(true);
    }

    @SubscribeEvent
    static void skipped(Check event) { throw new AssertionError("Canceled event"); }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    static void audit(Check event) { calls++; }

    @SubscribeEvent
    static void register(RegisterEvent event) {
        phase++;
        event.register(Registries.DATA_COMPONENT_TYPE, Identifier.parse("example:event_probe"),
                () -> DataComponentType.<Integer>builder().persistent(Codec.INT).build());
    }

    @SubscribeEvent
    static void common(FMLCommonSetupEvent event) {
        if (phase++ != 7) throw new AssertionError("Registry events");
    }

    @SubscribeEvent
    static void client(FMLClientSetupEvent event) { phase++; }

    @SubscribeEvent
    static void server(FMLDedicatedServerSetupEvent event) { phase++; }

    @SubscribeEvent
    static void complete(FMLLoadCompleteEvent event) {
        if (phase++ != 9) throw new AssertionError("Setup order");
        System.out.println("EVENT_SETUP_COMPLETE");
    }
}
