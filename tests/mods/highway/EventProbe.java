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
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.registries.RegistryManager;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.AttachmentHolder;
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

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "example");
    private static final java.util.function.Supplier<AttachmentType<Integer>> ENERGY =
            ATTACHMENTS.register("energy", () -> AttachmentType.builder(() -> 100)
                    .serialize(Codec.INT.fieldOf("value")).copyOnDeath().build());

    private static final java.util.function.Supplier<AttachmentType<Integer>> UNSTABLE =
            ATTACHMENTS.register("unstable", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("value"), v -> {
                        if (v < 0) throw new IllegalArgumentException("Probe");
                        return v > 0;
                    }).build());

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
        ATTACHMENTS.register(local);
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

    private static final Identifier COST = Identifier.parse("example:cost");
    private static final DataMapType<String, Integer> MANA = DataMapType.builder(COST, MAGIC, Codec.INT).build();
    private static final DataMapType<Item, String> PRICE = DataMapType.builder(COST, Registries.ITEM, Codec.STRING).build();
    private static RegisterDataMapTypesEvent saved;

    @SubscribeEvent
    static void maps(RegisterDataMapTypesEvent event) {
        if (saved != null || !FIRE.isBound() || !CHIP.isBound()) throw new AssertionError("Data map phase");
        var holder = new AttachmentHolder() {};
        if (holder.hasData(ENERGY) || holder.getData(ENERGY) != 100 || holder.setData(ENERGY, 5) != 100
                || holder.removeData(ENERGY) != 5 || holder.hasAttachments()) throw new AssertionError("Attachments");
        saved = event;
        event.register(MANA);
        event.register(PRICE);
        try {
            event.register(DataMapType.builder(COST, MAGIC, Codec.STRING).build());
            throw new AssertionError("Duplicate map type");
        } catch (IllegalArgumentException expected) {}
        try {
            event.register(DataMapType.builder(COST, ResourceKey.createRegistryKey(COST), Codec.STRING).build());
            throw new AssertionError("Missing registry");
        } catch (IllegalArgumentException expected) {}
    }

    private static int updates;

    @SubscribeEvent
    static void updated(net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent event) {
        event.ifRegistry(MAGIC, registry -> {
            if (registry != magic || !"low".equals(CHIP.getData(PRICE)) || !Integer.valueOf(3).equals(FIRE.getData(MANA)))
                throw new AssertionError("Partial data map update");
            updates++;
        });
    }

    private static final Identifier CAP_ID = Identifier.parse("example:probe");
    private static final ItemCapability<String, Void> LABEL = ItemCapability.createVoid(CAP_ID, String.class);
    private static final BlockCapability<String, net.minecraft.core.Direction> SIDE =
            BlockCapability.createSided(CAP_ID, String.class);
    private static RegisterCapabilitiesEvent capabilities;

    @SubscribeEvent
    static void capabilities(RegisterCapabilitiesEvent event) {
        capabilities = event;
        if (LABEL != ItemCapability.createVoid(CAP_ID, String.class)) throw new AssertionError("Capability identity");
        try {
            ItemCapability.createVoid(CAP_ID, Integer.class);
            throw new AssertionError("Missing type conflict");
        } catch (IllegalStateException expected) {}
        try {
            ItemCapability.create(CAP_ID, String.class, Integer.class);
            throw new AssertionError("Missing context conflict");
        } catch (IllegalStateException expected) {}
        event.registerItem(LABEL, (stack, context) -> null, CHIP.get());
        event.registerItem(LABEL, (stack, context) -> "chip", CHIP.get());
        event.registerItem(LABEL, (stack, context) -> { throw new AssertionError("Provider order"); }, CHIP.get());
        event.registerBlock(SIDE, (level, pos, state, tile, side) -> side.name(), ORE.get());
        var tileType = BuiltInRegistries.BLOCK_ENTITY_TYPE.getValueOrThrow(Identifier.parse("minecraft:furnace"));
        event.registerBlockEntity(SIDE, tileType, (tile, side) -> "furnace");
        var entityType = BuiltInRegistries.ENTITY_TYPE.getValueOrThrow(Identifier.parse("minecraft:item"));
        var entityCap = EntityCapability.createVoid(CAP_ID, String.class);
        event.registerEntity(entityCap, entityType, (entity, context) -> "item");
        if (!event.isBlockRegistered(SIDE, ORE.get()) || !event.isEntityRegistered(entityCap, entityType)
                || !tileType.getValidBlocks().stream().allMatch(block -> event.isBlockRegistered(SIDE, block)))
            throw new AssertionError("Missing capability provider");
        for (var direction : net.minecraft.core.Direction.values()) {
            if (net.minecraft.core.Direction.fromLegacy(direction.toLegacy()) != direction
                    || direction.getOpposite().getOpposite() != direction)
                throw new AssertionError("Direction mapping");
        }
        event.setProxyable(SIDE);
        if (!BlockCapability.getAllProxyable().contains(SIDE)) throw new AssertionError("Proxy allow");
        event.setNonProxyable(SIDE);
        event.setProxyable(SIDE);
    }

    @SubscribeEvent
    static void common(FMLCommonSetupEvent event) {
        try {
            var diagnostics = org.moddedmite.fishloader.builtin.highway.api.DataMapDiagnostics.of(net.minecraft.Packet.class);
            var trace = diagnostics.execute("trace", "example:magic/example:cost example:fire");
            if (trace.size() < 3 || !trace.getLast().endsWith("= 3")
                    || trace.stream().noneMatch(line -> line.contains("#example:basic")))
                throw new AssertionError("Missing data map history " + trace);
            diagnostics.execute("dump", "");
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        var furnace = new net.minecraft.TileEntityFurnace();
        furnace.setData(ENERGY, 42);
        var tag = new net.minecraft.NBTTagCompound();
        furnace.writeToNBT(tag);
        var restored = new net.minecraft.TileEntityFurnace();
        restored.readFromNBT(tag);
        if (restored.getData(ENERGY) != 42 || new net.minecraft.Packet132TileEntityData(1,2,3,1,tag)
                .data.getTag("neoforge:attachments") != null || tag.getTag("neoforge:attachments") == null)
            throw new AssertionError("Attachment persistence or packet privacy");
        var attachmentFields = tag.getCompoundTag("neoforge:attachments");
        attachmentFields.setString("missing:original", "secret");
        attachmentFields.getCompoundTag("example:energy").setString("value", "broken");
        var damaged = new net.minecraft.TileEntityFurnace();
        damaged.readFromNBT(tag);
        if (damaged.getData(ENERGY) != 100) throw new AssertionError("Failed decode default");
        damaged.setData(UNSTABLE, 71);
        damaged.writeToNBT(tag);
        attachmentFields = tag.getCompoundTag("neoforge:attachments");
        if (!"broken".equals(attachmentFields.getCompoundTag("example:energy").getString("value"))
                || !"secret".equals(attachmentFields.getString("missing:original"))) throw new AssertionError("Raw NBT lost");
        damaged.setData(UNSTABLE, -1);
        damaged.setData(ENERGY, 17);
        damaged.writeToNBT(tag);
        attachmentFields = tag.getCompoundTag("neoforge:attachments");
        if (attachmentFields.getCompoundTag("example:energy").getInteger("value") != 17
                || attachmentFields.getCompoundTag("example:unstable").getInteger("value") != 71)
            throw new AssertionError("Write isolation");
        try {
            var caps = org.moddedmite.fishloader.builtin.highway.api.CapabilityDiagnostics.of(net.minecraft.Packet.class);
            var chain = caps.execute("inspect", new net.minecraft.ItemStack(CHIP.get()));
            if (chain.stream().filter(line -> line.endsWith(" highway_example")).count() != 3
                    || chain.stream().anyMatch(line -> line.endsWith(" event_peer")) != Loader.getInstance().hasMod("event_peer")
                    || !caps.execute("providers", "example:probe").containsAll(chain)
                    || caps.execute("list", null).stream().noneMatch(line -> line.contains("example:probe")))
                throw new AssertionError("Capability report " + chain);
            caps.execute("dump", null);
            var report = org.moddedmite.fishloader.builtin.highway.api.AttachmentDiagnostics.of(net.minecraft.Packet.class);
            var lines = report.execute("inspect", damaged);
            if (lines.size() != 3 || lines.stream().anyMatch(line -> line.contains("secret"))
                    || lines.stream().noneMatch(line -> line.startsWith("missing:original preserved nbtBytes="))
                    || report.execute("list", null).stream().noneMatch(line -> line.contains("mod=highway_example")))
                throw new AssertionError("Attachment report " + lines);
            report.execute("dump", null);
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        damaged.setData(UNSTABLE, 0);
        damaged.removeData(ENERGY);
        damaged.writeToNBT(tag);
        attachmentFields = tag.getCompoundTag("neoforge:attachments");
        if (attachmentFields.getTag("example:energy") != null || attachmentFields.getTag("example:unstable") != null)
            throw new AssertionError("Stale attachment");
        var entityLabel = EntityCapability.createVoid(CAP_ID, String.class);
        if (!"item".equals(new net.minecraft.EntityItem(null).getCapability(entityLabel)))
            throw new AssertionError("Entity capability lookup");
        if (capabilities == null || SIDE.isProxyable() || !capabilities.isItemRegistered(LABEL, CHIP.get())
                || !"chip".equals(new net.minecraft.ItemStack(CHIP.get()).getCapability(LABEL)))
            throw new AssertionError("Capability registration");
        try {
            capabilities.registerItem(LABEL, (stack, context) -> "late", CHIP.get());
            throw new AssertionError("Capability freeze");
        } catch (IllegalStateException expected) {}
        var fuel = new net.minecraft.ItemStack(CHIP.get());
        var nativeFuel = new net.minecraft.ItemStack(Item.ingotCopper);
        if (furnace.getItemBurnTime(fuel) != 321 || furnace.getItemHeatLevel(fuel) != 2
                || furnace.getItemBurnTime(nativeFuel) != nativeFuel.getItem().getBurnTime(nativeFuel)
                || !net.minecraft.BlockFire.canBlockCatchFire(ORE.get()))
            throw new AssertionError("Fuel or fire data map");
        if (RegistryManager.getDataMap(MAGIC, COST) != MANA
                || RegistryManager.getDataMap(Registries.ITEM, COST) != PRICE
                || updates != 1 || !Integer.valueOf(3).equals(FIRE.getData(MANA))
                || !"low".equals(CHIP.getData(PRICE))
                || Loader.getInstance().hasMod("event_peer") && !Integer.valueOf(5).equals(
                        magic.getHolder(Identifier.parse("event_peer:ice")).orElseThrow().getData(MANA)))
            throw new AssertionError("Data map lookup");
        try {
            saved.register(MANA);
            throw new AssertionError("Late data map registration");
        } catch (IllegalStateException expected) {}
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
        try {
            Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES, "example:late", AttachmentType.builder(() -> 0).build());
            throw new AssertionError("Attachment registry not frozen");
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
        if (phase++ != 9) throw new AssertionError("Registry events");
    }

    @SubscribeEvent
    static void client(FMLClientSetupEvent event) { phase++; }

    @SubscribeEvent
    static void server(FMLDedicatedServerSetupEvent event) { phase++; }

    @SubscribeEvent
    static void complete(FMLLoadCompleteEvent event) {
        if (phase++ != 11) throw new AssertionError("Setup order");
        System.out.println("EVENT_SETUP_COMPLETE");
    }
}
