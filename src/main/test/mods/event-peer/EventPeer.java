package peer;

import net.neoforged.bus.api.EventPriority;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;

@EventBusSubscriber(modid = "event_peer")
public final class EventPeer implements net.fabricmc.api.ModInitializer {
    private static final net.neoforged.neoforge.registries.DeferredRegister.Items ITEMS =
            net.neoforged.neoforge.registries.DeferredRegister.createItems("event_peer");
    private static net.neoforged.neoforge.registries.DeferredItem<net.minecraft.Item> self;

    @Override public void onInitialize() {
        var bus = org.moddedmite.fishloader.api.event.ModEvents.get("event_peer");
        switch (System.getProperty("probe.registryFailure", "")) {
            case "duplicate" -> {
                var duplicate = net.neoforged.neoforge.registries.DeferredRegister.createItems("example");
                duplicate.register("deferred_chip", () -> { throw new AssertionError("Preflight missed duplicate"); });
                duplicate.register(bus);
            }
            case "cycle" -> self = ITEMS.register("loop", () -> self.get());
            case "orphan" -> {
                var blocks = net.neoforged.neoforge.registries.DeferredRegister.createBlocks("event_peer");
                ITEMS.registerSimpleBlockItem(blocks.registerSimpleBlock("orphan"));
            }
            default -> ITEMS.registerSimpleItem("token");
        }
        ITEMS.register(bus);
        org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.enable("event_peer");
    }

    private static final ResourceKey<Registry<String>> MAGIC =
            ResourceKey.createRegistryKey(Identifier.parse("example:magic"));

    @SubscribeEvent(priority = EventPriority.LOW)
    static void afterIndex(net.neoforged.neoforge.event.AddServerReloadListenersEvent event) {
        if (System.getProperty("probe.packRoot") == null) return;
        var index = Identifier.parse("example:reload_index");
        var check = Identifier.parse("event_peer:check");
        var candidate = event.getServerResources();
        var expected = event.getRegistry().get(index);
        event.addListener(check, manager -> {
            if (candidate.getListener(net.neoforged.neoforge.resource.ListenerKey.create(index)) != expected)
                throw new AssertionError("Peer index missing");
            if (manager.getResource(Identifier.parse("probe:reject.json")).isPresent())
                throw new java.io.IOException("Peer rejected candidate");
            System.out.println("Peer reload dependency verified");
        });
        event.addDependency(index, check);
        event.addDependency(net.neoforged.neoforge.resource.NeoForgeReloadListeners.DATA_MAPS, check);
    }

    @SubscribeEvent
    static void spells(RegisterEvent event) {
        event.register(MAGIC, Identifier.parse("event_peer:ice"), () -> "ice");
    }

    @SubscribeEvent
    static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        var label = net.neoforged.neoforge.capabilities.ItemCapability.createVoid(
                Identifier.parse("example:probe"), String.class);
        var chip = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValueOrThrow(
                Identifier.parse("example:deferred_chip"));
        boolean first = !event.isItemRegistered(label, chip);
        event.registerItem(label, (stack, context) -> first ? null : "fallback", chip);
    }

    private static int ordinary, audited, completed;

    @SubscribeEvent
    static void ordinary(CommandEvent event) {
        if (!event.getException().getMessage().equals("first") || !event.getParseResults().commandString().equals("probe pass"))
            throw new AssertionError("Unexpected command dispatch");
        ordinary++;
        event.setException(null);
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    static void audit(CommandEvent event) {
        if ((event.getException() != null) != event.isCanceled())
            throw new AssertionError("Shared command exception lost");
        audited++;
    }

    @SubscribeEvent
    static void complete(FMLLoadCompleteEvent event) {
        var registry = HolderLookup.Provider.builtins().registryOrThrow(MAGIC);
        if (!registry.getValueOrThrow(Identifier.parse("event_peer:ice")).equals("ice")
                || !registry.getValueOrThrow(Identifier.parse("example:fire")).equals("fire"))
            throw new AssertionError("Custom registry cross-mod lookup");
        if (++completed != 1) throw new AssertionError("Duplicate mod lifecycle");
        var source = net.minecraft.commands.CommandSourceStack.from(null, null, true);
        var context = net.minecraft.commands.ParseContext.of(source);
        var parser = new net.minecraft.commands.Commands(net.minecraft.commands.CommandBuildContext.builtin(), d -> {}).parseBox();
        var denied = NeoForge.EVENT_BUS.post(new CommandEvent(source, parser.parse("probe deny", context)));
        var passed = NeoForge.EVENT_BUS.post(new CommandEvent(source, parser.parse("probe pass", context)));
        if (!denied.isCanceled() || passed.isCanceled() || ordinary != 1 || audited != 2)
            throw new AssertionError("Cross-mod cancellation or listener duplication");
        System.out.println("EVENT_PEER_VERIFIED");
    }
}
