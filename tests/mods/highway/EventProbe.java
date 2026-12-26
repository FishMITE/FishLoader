package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.game.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.LootPacks;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.EntityContext;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.Item;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import net.minecraft.Block;

import static net.neoforged.neoforge.common.conditions.NeoForgeConditions.*;

@EventBusSubscriber(modid = "highway_example")
public final class EventProbe {
    static final class Check extends Event implements ICancellableEvent {}
    private static final ResourceKey<Registry<String>> MAGIC =
            ResourceKey.createRegistryKey(Identifier.parse("example:magic"));
    private static final DeferredRegister<String> SPELLS = DeferredRegister.create(MAGIC, "example");
    private static final DeferredHolder<String, String> FIRE = SPELLS.register("fire", () -> "fire");
    private static Registry<String> magic;

    @SubscribeEvent
    static void create(NewRegistryEvent event) {
        magic = event.create(new RegistryBuilder<>(MAGIC).maxId(3));
        try {
            event.register(magic);
            throw new AssertionError("Duplicate custom registry");
        } catch (IllegalArgumentException expected) {}
    }

    private static int calls;
    private static int phase;

    @EventBusSubscriber(net.fabricmc.api.EnvType.CLIENT)
    public static class ClientOnly {
        @SubscribeEvent
        static void onServer(FMLDedicatedServerSetupEvent event) {
            throw new AssertionError("Client subscriber loaded on server");
        }
    }

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "example");
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "example");
    private static final DeferredHolder<Block, HighwayMod.CopperOre> ORE =
            BLOCKS.register("deferred_ore", HighwayMod.CopperOre::new);
    private static final DeferredHolder<Item, Item> CHIP = ITEMS.register("deferred_chip", id -> {
        if (ORE.get().blockID <= 0 || !id.equals(chipId())) throw new AssertionError("Deferred order");
        return new Item(new Item.Properties());
    });

    private static Identifier chipId() { return Identifier.parse("example:deferred_chip"); }

    static void verify() {
        var local = org.moddedmite.fishloader.api.event.ModEvents.get("highway_example");
        if (CHIP.isBound() || CHIP.asOptional().isPresent() || !CHIP.getId().equals(chipId()))
            throw new AssertionError("Eager registration");
        try {
            CHIP.get();
            throw new AssertionError("Early read");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("deferred_chip")) throw expected;
        }
        var codecs = DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS, "example");
        codecs.register(SpellRegistered.ID.getPath(), () -> SpellRegistered.CODEC);
        codecs.register(local);
        SPELLS.register(local);
        HighwayMod.deferred(local);
        ITEMS.register(local);
        BLOCKS.register(local);
        try {
            ITEMS.register(local);
            throw new AssertionError("Duplicate attachment");
        } catch (IllegalStateException expected) {}
        try {
            ITEMS.register("deferred_chip", CHIP);
            throw new AssertionError("Duplicate name");
        } catch (IllegalArgumentException expected) {}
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

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void command(CommandEvent event) {
        if (!event.getCommand().startsWith("probe ")) return;
        if (event.getResult() != 0) throw new AssertionError("Repeated command handler");
        event.setResult(10);
        if (event.getCommand().equals("probe deny")) event.setCanceled(true);
    }

    @SubscribeEvent
    static void register(RegisterEvent event) {
        if (event.getRegistry(MAGIC) == null) phase++;
        event.register(Registries.DATA_COMPONENT_TYPE, Identifier.parse("example:event_probe"),
                () -> DataComponentType.<Integer>builder().persistent(Codec.INT).build());
    }

    @SubscribeEvent
    static void common(FMLCommonSetupEvent event) {
        if (CHIP.get() != BuiltInRegistries.ITEM.getValueOrThrow(CHIP.key())
                || CHIP.getDelegate() != BuiltInRegistries.ITEM.getHolderOrThrow(CHIP.key())
                || ORE.get() != BuiltInRegistries.BLOCK.byId(ORE.get().blockID)
                || CHIP.get() != Item.itemsList[CHIP.get().itemID])
            throw new AssertionError("Deferred binding");
        try {
            ITEMS.register("late", CHIP);
            throw new AssertionError("Late declaration");
        } catch (IllegalStateException expected) {}
        if (HolderLookup.Provider.builtins().registryOrThrow(MAGIC) != magic
                || !FIRE.get().equals("fire") || magic.getValueOrThrow(FIRE.key()) != FIRE.get())
            throw new AssertionError("Custom registry lookup");
        var provider = HolderLookup.Provider.builtins();
        var conditions = new ConditionContext(provider, Loader.getInstance()::hasMod);
        var ops = new ConditionalOps<>(JsonOps.INSTANCE, provider, conditions);
        var data = new com.google.gson.JsonObject();
        ICondition.writeConditions(provider, data, modLoaded("highway_example"), registered(FIRE.key()),
                itemRegistered(CHIP.getId()), not(itemTagEmpty("example:copper")));
        if (!ICondition.conditionsMatched(ops, data))
            throw new AssertionError("Conditions failed after registry freeze: " + data);
        try {
            Registry.register(magic, "example:late", "late");
            throw new AssertionError("Custom registry not frozen");
        } catch (IllegalStateException expected) {}
        boolean peer = conditions.isModLoaded("event_peer");
        var id = Identifier.parse("example:peer");
        var drops = LootPacks.rollEntity(Identifier.parse("minecraft:cow"), new EntityContext(null, true), new java.util.Random(1));
        if (conditions.isTagLoaded(net.minecraft.tags.TagKey.create(Registries.ITEM, id)) != peer
                || (CraftingPacks.result(id) != null) != peer || AdvancementPacks.definitions().containsKey(id) != peer
                || drops.isPresent() != peer || peer && drops.get().getFirst().getItem() !=
                BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("event_peer:token")))
            throw new AssertionError("Optional data mismatch for event_peer=" + peer);
        System.out.println("CONDITIONAL_DATA_VERIFIED peer=" + peer);
        if (phase++ != 8) throw new AssertionError("Registry events");
    }

    @SubscribeEvent
    static void client(FMLClientSetupEvent event) { phase++; }

    @SubscribeEvent
    static void server(FMLDedicatedServerSetupEvent event) { phase++; }

    @SubscribeEvent
    static void complete(FMLLoadCompleteEvent event) {
        if (phase++ != 10) throw new AssertionError("Setup order");
        System.out.println("EVENT_SETUP_COMPLETE");
    }
}
