package example;

import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.advancements.predicates.DataComponentMatchers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.transfer.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.transfer.energy.*;
import net.neoforged.neoforge.transfer.fluid.*;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.resource.ListenerKey;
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
    static void findPacks(net.neoforged.neoforge.event.AddPackFindersEvent event) {
        String root = System.getProperty("probe.packRoot");
        if (root != null && event.getPackType() == net.minecraft.server.packs.PackType.SERVER_DATA) {
            event.addRepositorySource(accept -> {
                var supplier = net.neoforged.neoforge.resource.ResourcePackLoader.createPackForMod(
                        java.util.List.of(java.nio.file.Path.of(root)));
                try {
                    accept.accept(net.neoforged.neoforge.resource.ResourcePackLoader.readWithOptionalMeta(
                            "probe:extra", supplier, event.getPackType(), new net.minecraft.server.packs.PackSelectionConfig(
                                    true, net.minecraft.server.packs.repository.Pack.Position.TOP, false)));
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
        }
    }

    private static final ListenerKey<ReloadIndex> RELOAD_INDEX = ListenerKey.create(Identifier.parse("example:reload_index"));

    private static final class ReloadIndex implements PreparableReloadListener {
        private String pack;
        public void reload(ResourceManager manager) throws java.io.IOException {
            var file = manager.getResource(Identifier.parse("probe:tags/item/reload.json")).orElseThrow();
            if (!net.minecraft.util.StrictJsonParser.parse(file.readAllAsString()).getAsJsonObject().has("values")) throw new java.io.IOException("Missing tag values");
            pack = file.sourcePackId();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void addReloadListener(AddServerReloadListenersEvent event) {
        if (System.getProperty("probe.packRoot") == null) return;
        var tag = net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse("probe:reload"));
        if (!event.getConditionContext().isTagLoaded(tag)) throw new AssertionError("Candidate tags unavailable");
        event.addRetainedListener(RELOAD_INDEX, new ReloadIndex());
    }

    @SubscribeEvent
    static void onAdvancement(net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent event) {
        AdvancementContract.onEarn(event);
    }

    @SubscribeEvent
    static void afterReload(net.neoforged.neoforge.event.TagsUpdatedEvent.ServerDataLoad event) {
        if (System.getProperty("probe.packRoot") == null || event.getServerResources() == null) return;
        var resources = net.minecraft.server.ReloadableServerResources.current();
        var treasure = BuiltInRegistries.NATIVE_ENCHANTMENT.getValueOrThrow(Identifier.parse("example:treasure"));
        var rod = new net.minecraft.ItemStack(BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:river_rod")));
        verifyArchery();
        rod.addEnchantment(treasure,1);
        rod.setItemDamage(1);
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        var drops = new java.util.ArrayList<net.minecraft.ItemStack>();
        bus.post(new net.neoforged.neoforge.event.entity.player.ItemFishedEvent(null,null,rod,drops,1,1));
        if (drops.size() != 1 || rod.getAllEnchantments(BuiltInRegistries.NATIVE_ENCHANTMENT).getLevel(BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(treasure)) != 1) throw new AssertionError("Treasure");
        var input = new net.minecraft.world.item.crafting.BrewingInput(new net.minecraft.ItemStack(Item.potion,1,0),drops.getFirst());
        var brew = resources.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.BREWING,input,null)
                .orElseThrow().value();
        var repair = bus.post(new net.neoforged.neoforge.event.AnvilUpdateEvent(null,rod.copy(),brew.assemble(input),
                "",null,null,0,null));
        if (repair.getOutput() == null || repair.getOutput().getItemDamage() != 0 || rod.getItemDamage() != 1
                || repair.getOutput().getEnchantmentLevel(BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(treasure)) != 1 || repair.getMaterialCost() != 1
                || repair.getRemainder().getItem() != Item.glassBottle) throw new AssertionError("Rod repair");
        var tanks=new FluidStacksResourceHandler(1,1000);
        var cells=new ItemStacksResourceHandler(1);
        var held=ItemAccess.forHandlerIndex(cells,0);
        tanks.set(0,FluidResource.of(HighwayMod.ExampleFluids.acid.get()),1000);
        cells.set(0,ItemResource.of(Item.bucketSilverEmpty),1);
        if (FluidUtil.interactWithFluidHandler(held,tanks,null)) throw new AssertionError("Unpaired bucket");
        cells.set(0,ItemResource.of(Item.bucketCopperEmpty),1);
        var copper = HighwayMod.ExampleFluids.copper.get();
        if (!FluidUtil.interactWithFluidHandler(held,tanks,null) || !held.getResource().is(copper))
            throw new AssertionError("Shared bucket fill");
        var full = held.getResource().toStack();
        var restored = net.minecraft.ItemStack.loadItemStackFromNBT(full.writeToNBT(new net.minecraft.NBTTagCompound()));
        cells.set(0,ItemResource.of(restored),1);
        if (copper.fluid(restored) != HighwayMod.ExampleFluids.acid.get()
                || !FluidUtil.interactWithFluidHandler(held,tanks,null)
                || !held.getResource().equals(ItemResource.of(Item.bucketCopperEmpty)))
            throw new AssertionError("Shared bucket persistence and drain");
        cells.set(0,ItemResource.of(Item.bucketIronEmpty),1);
        if (!FluidUtil.interactWithFluidHandler(held,tanks,null)
                || !held.getResource().is(HighwayMod.ExampleFluids.bucket.get())
                || !FluidUtil.interactWithFluidHandler(held,tanks,null)) throw new AssertionError("Etchant bucket");
        var output=new ItemStacksResourceHandler(1);
        for (int n=0;n<4;n++) if (!HighwayMod.ExampleFluids.process(tanks,output))
            throw new AssertionError("Etching "+n);
        if (HighwayMod.ExampleFluids.process(tanks,output) || output.getAmountAsInt(0)!=4)
            throw new AssertionError("Fluid recipe cost");
        if (event.getServerResources() != resources || resources.getListener(RELOAD_INDEX).pack == null)
            throw new AssertionError("Reload index not committed with tags");
    }

    @SubscribeEvent
    static void create(NewRegistryEvent event) {
        magic = event.create(new RegistryBuilder<>(MAGIC).sync(true).maxId(3));
        try {
            event.register(magic);
            throw new AssertionError("Duplicate custom registry");
        } catch (IllegalArgumentException expected) {}
    }

    private static int calls;
    private static int phase;
    private static final java.util.Set<String> observedRegistries = new java.util.TreeSet<>();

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

    private static boolean configLoaded;

    static void verify() {
        AdvancementContract.verifyCodec();
        var builder = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
        var cost = builder.defineInRange("cutting.cost", 2, 1, 64);
        var spec = builder.build();
        var container = org.moddedmite.fishloader.api.event.ModEvents.container("highway_example");
        container.getEventBus().addListener(net.neoforged.fml.event.config.ModConfigEvent.Loading.class, e -> {
            if (e.getConfig().getSpec() == spec) configLoaded = cost.get() == 2;
        });
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, spec);
        var local = org.moddedmite.fishloader.api.event.ModEvents.get("highway_example");
        if (CHIP.isBound() || CHIP.asOptional().isPresent() || !CHIP.getId().equals(chipId()))
            throw new AssertionError("Eager registration");
        try {
            CHIP.get();
            throw new AssertionError("Early read");
        } catch (NullPointerException expected) {
            if (!expected.getMessage().contains("deferred_chip")) throw expected;
        }
        var codecs = DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS, "example");
        codecs.register(SpellRegistered.ID.getPath(), () -> SpellRegistered.CODEC);
        codecs.register(local);
        ATTACHMENTS.register(local);
        SPELLS.addAlias(Identifier.parse("example:flame"), FIRE.getId());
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
        if (!event.getParseResults().commandString().startsWith("probe ")) return;
        if (event.getException() != null) throw new AssertionError("Repeated command handler");
        event.setException(new IllegalStateException("first"));
        if (event.getParseResults().commandString().equals("probe deny")) event.setCanceled(true);
    }

    private record MinimumSize(int minimum) implements DataComponentPredicate {
        @Override public boolean matches(DataComponentGetter input) {
            return input.getOrDefault(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 0) >= minimum;
        }
    }
    private static final DataComponentPredicate.Type<MinimumSize> MINIMUM_SIZE =
            new DataComponentPredicate.ConcreteType<>(MinimumSize.class, Codec.INT.xmap(MinimumSize::new, MinimumSize::minimum));

    private static final Fluid OIL = new Fluid();
    private static final DataComponentType<SimpleFluidContent> TANK =
            DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build();
    private static final DataComponentType<ItemContainerContents> BAG =
            DataComponentType.<ItemContainerContents>builder().persistent(ItemContainerContents.CODEC).build();

    @SubscribeEvent
    static void register(RegisterEvent event) {
        AdvancementContract.register(event);
        event.register(Registries.DATA_COMPONENT_PREDICATE_TYPE, Identifier.parse("example:minimum_size"), () -> MINIMUM_SIZE);
        event.register(Registries.FLUID, Identifier.parse("example:oil"), () -> OIL);
        event.register(Registries.DATA_COMPONENT_TYPE, Identifier.parse("example:tank"), () -> TANK);
        event.register(Registries.DATA_COMPONENT_TYPE, Identifier.parse("example:bag"), () -> BAG);
        var key = event.getRegistryKey().identifier().toString();
        if (!observedRegistries.add(key)) throw new AssertionError("Duplicate registry " + key);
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
    private record Ping(int sequence) implements CustomPacketPayload {
        static final Type<Ping> TYPE = new Type<>(Identifier.parse("example:ping"));
        public Type<Ping> type() { return TYPE; }
    }

    @SubscribeEvent
    static void payloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Ping.TYPE,
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Ping::sequence, Ping::new), (ping, ctx) -> {});
    }

    private static RegisterCapabilitiesEvent capabilities;

    @SubscribeEvent
    static void capabilities(RegisterCapabilitiesEvent event) {
        capabilities = event;
        event.registerItem(Capabilities.Fluid.ITEM, (stack, access) ->
                new ItemAccessFluidHandler(access, TANK, 2000), Item.ingotGold);
        event.registerItem(Capabilities.Item.ITEM, (stack, access) ->
                access.getAmount() == 2 ? new ItemAccessItemHandler(access, BAG, 3) : null, Item.ingotCopper);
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
        if (!configLoaded) throw new AssertionError("Missing config before setup");
        try {
            var diagnostics = org.moddedmite.fishloader.builtin.highway.api.diagnostics.DataMapDiagnostics.of(net.minecraft.Packet.class);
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
            var caps = org.moddedmite.fishloader.builtin.highway.api.diagnostics.CapabilityDiagnostics.of(net.minecraft.Packet.class);
            var chain = caps.execute("inspect", new net.minecraft.ItemStack(CHIP.get()));
            if (chain.stream().filter(line -> line.endsWith(" highway_example")).count() != 3
                    || chain.stream().anyMatch(line -> line.endsWith(" event_peer")) != Loader.getInstance().hasMod("event_peer")
                    || !caps.execute("providers", "example:probe").containsAll(chain)
                    || caps.execute("list", null).stream().noneMatch(line -> line.contains("example:probe")))
                throw new AssertionError("Capability report " + chain);
            caps.execute("dump", null);
            var report = org.moddedmite.fishloader.builtin.highway.api.diagnostics.AttachmentDiagnostics.of(net.minecraft.Packet.class);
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
        if (!NetworkRegistry.play().containsKey(Ping.TYPE.id())) throw new AssertionError("Missing ping payload");
        if (capabilities == null || SIDE.isProxyable() || !capabilities.isItemRegistered(LABEL, CHIP.get())
                || !"chip".equals(new net.minecraft.ItemStack(CHIP.get()).getCapability(LABEL)))
            throw new AssertionError("Capability registration");
        try {
            capabilities.registerItem(LABEL, (stack, context) -> "late", CHIP.get());
            throw new AssertionError("Capability freeze");
        } catch (IllegalStateException expected) {}
        checkTransfer();
        var fuel = new net.minecraft.ItemStack(CHIP.get());
        var nativeFuel = new net.minecraft.ItemStack(Item.ingotCopper);
        if (furnace.getItemBurnTime(fuel) != 321 || furnace.getItemHeatLevel(fuel) != 2
                || furnace.getItemBurnTime(nativeFuel) != nativeFuel.getItem().getBurnTime(nativeFuel)
                || !net.minecraft.BlockFire.canBlockCatchFire(ORE.get()))
            throw new AssertionError("Fuel or fire data map");
        if (net.minecraft.world.level.material.Fluids.WATER.getTemperature() != 309
                || net.minecraft.world.level.material.Fluids.LAVA.getTemperature() != 1300
                || !magic.doesSync() || magic.getValueOrThrow(Identifier.parse("example:flame")) != FIRE.get()
                || !RegistryManager.getFrozenSnapshot().containsKey(MAGIC.identifier()))
            throw new AssertionError("Registry snapshot or fluid temperature map");
        if (RegistryManager.getDataMap(MAGIC, COST) != MANA
                || RegistryManager.getDataMap(Registries.ITEM, COST) != PRICE
                || updates != 1 || !Integer.valueOf(3).equals(FIRE.getData(MANA))
                || !"low".equals(CHIP.getData(PRICE))
                || Loader.getInstance().hasMod("event_peer") && !Integer.valueOf(5).equals(
                        magic.get(Identifier.parse("event_peer:ice")).orElseThrow().getData(MANA)))
            throw new AssertionError("Data map lookup");
        try {
            saved.register(MANA);
            throw new AssertionError("Late data map registration");
        } catch (IllegalStateException expected) {}
        if (CHIP.get() != BuiltInRegistries.ITEM.getValueOrThrow(CHIP.key())
                || CHIP.getDelegate() != BuiltInRegistries.ITEM.getOrThrow(CHIP.key())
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
        var conditions = new ConditionContext(java.util.List.of(), provider, net.minecraft.world.flag.FeatureFlagSet.of()) {
            @Override public boolean isModLoaded(String id) { return Loader.getInstance().hasMod(id); }
        };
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
        var drops = LootPacks.rollEntity(Identifier.parse("example:entities/peer"),
                new LootParams.Builder(null)
                        .withParameter(LootContextParams.ORIGIN, net.minecraft.Vec3.createVectorHelper(0, 0, 0))
                        .create(LootContextParamSets.CHEST),
                new java.util.Random(1));
        var peerTag = net.minecraft.tags.TagKey.create(Registries.ITEM, id);
        var plainTag = net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse("example:without_peer"));
        if (!conditions.isTagLoaded(peerTag) || conditions.getTag(peerTag).size() != (peer ? 1 : 0)
                || conditions.getTag(plainTag).size() != 1
                || (CraftingPacks.result(id) != null) != peer || AdvancementData.current().entries().containsKey(id) != peer
                || drops.isPresent() != peer || peer && drops.get().getFirst().getItem() !=
                BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("event_peer:token")))
            throw new AssertionError("Optional data mismatch for event_peer=" + peer);
        var match = DataComponentMatchers.builder().partial(MINIMUM_SIZE, new MinimumSize(2)).build();
        var codec = DataComponentMatchers.CODEC.codec();
        var decoded = codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, match).getOrThrow()).getOrThrow();
        if (!decoded.test(new net.minecraft.ItemStack(net.minecraft.Item.stick))
                || decoded.test(net.minecraft.core.component.DataComponentMap.EMPTY))
            throw new AssertionError("Custom predicate registration");
        HighwayMod.verifyEnchantments();
        System.out.println("CONDITIONAL_DATA_VERIFIED peer=" + peer);
        var expected = new java.util.TreeSet<String>();
        for (var key : java.util.List.of(MAGIC, Registries.MATERIAL, Registries.DATA_COMPONENT_TYPE, Registries.DATA_COMPONENT_PREDICATE_TYPE, Registries.FLUID,
                Registries.BLOCK, Registries.ITEM, Registries.ENTITY_TYPE, Registries.BLOCK_ENTITY_TYPE,
                Registries.MOB_EFFECT, Registries.POTION, Registries.NATIVE_ENCHANTMENT, Registries.CURSE, Registries.ENCHANTMENT_EFFECT_COMPONENT_TYPE,
                Registries.ENCHANTMENT_LEVEL_BASED_VALUE_TYPE, Registries.ENCHANTMENT_VALUE_EFFECT_TYPE,
                Registries.ENCHANTMENT_ENTITY_EFFECT_TYPE, Registries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE,
                Registries.ENCHANTMENT_PROVIDER_TYPE, Registries.CREATIVE_MODE_TAB,
                Registries.COMMAND_ARGUMENT_TYPE, Registries.COMMAND_SUGGESTION_TYPE,
                Registries.PERMISSION_TYPE, Registries.PERMISSION_CHECK_TYPE,
                Registries.MENU, Registries.PARTICLE_TYPE, Registries.MEMORY_MODULE_TYPE, Registries.SENSOR_TYPE,
                Registries.ACTIVITY, Registries.ATTRIBUTE_TYPE, Registries.ENVIRONMENT_ATTRIBUTE,
                Registries.POINT_OF_INTEREST_TYPE, Registries.ATTRIBUTE, Registries.WORKBENCH_TIER,
                Registries.BIOME_SOURCE, Registries.FLOAT_PROVIDER_TYPE, Registries.HEIGHT_PROVIDER_TYPE,
                Registries.BLOCK_PREDICATE_TYPE, Registries.BLOCK_STATE_PROVIDER_TYPE,
                Registries.INT_PROVIDER_TYPE, Registries.CARVER_TYPE, Registries.CHUNK_GENERATOR,
                Registries.DENSITY_FUNCTION_TYPE, Registries.FEATURE_TYPE, Registries.MATERIAL_CONDITION_TYPE,
                Registries.PLACEMENT_MODIFIER_TYPE, Registries.STRUCTURE_PLACEMENT, Registries.STRUCTURE_PROCESSOR,
                Registries.SOUND_EVENT, Registries.CUSTOM_STAT, Registries.RECIPE_TYPE, Registries.RECIPE_SERIALIZER,
                Registries.TRIGGER_TYPE,
                Registries.LOOT_POOL_ENTRY_TYPE, Registries.LOOT_CONDITION_TYPE,
                Registries.LOOT_FUNCTION_TYPE, Registries.LOOT_NUMBER_PROVIDER_TYPE,
                NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, NeoForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS,
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS,
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS,
                NeoForgeRegistries.Keys.HOLDER_SET_TYPES, NeoForgeRegistries.Keys.INGREDIENT_TYPES, NeoForgeRegistries.Keys.FLUID_INGREDIENT_TYPES,
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ATTACHMENT_TYPES))
            expected.add(key.identifier().toString());
        if (org.moddedmite.fishloader.api.Loader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT)
            expected.addAll(java.util.Set.of("minecraft:menu_screen", "minecraft:entity_renderer",
                    "minecraft:block_entity_renderer", "minecraft:particle_provider", "minecraft:sprite_source_type", "neoforge:unbaked_model_loader", "example:visual"));
        var extra = new java.util.TreeSet<>(observedRegistries);
        extra.removeAll(expected);
        expected.removeAll(observedRegistries);
        if (phase++ != 0 || !extra.isEmpty() || !expected.isEmpty())
            throw new AssertionError("Registry events missing=" + expected + " extra=" + extra);
    }

    @SubscribeEvent
    static void client(FMLClientSetupEvent event) { phase++; }

    @SubscribeEvent
    static void server(FMLDedicatedServerSetupEvent event) { phase++; }

    @SubscribeEvent
    static void complete(FMLLoadCompleteEvent event) {
        if (phase++ != 2) throw new AssertionError("Setup order");
        System.out.println("EVENT_SETUP_COMPLETE");
    }

    @SuppressWarnings("unchecked")
    private static void checkTransfer() {
        var source = new net.minecraft.ItemStack(Item.ingotCopper, 2);
        source.stackTagCompound = new net.minecraft.NBTTagCompound();
        source.stackTagCompound.setInteger("test", 7);
        var copper = ItemResource.of(source);
        var menuInventory = new ItemStacksResourceHandler(2);
        var slot = new ResourceHandlerSlot(menuInventory, 1, 8, 18);
        slot.putStack(copper.toStack(4));
        slot.getStack().stackSize--;
        slot.onSlotChanged();
        if (!slot.canTakeStack(null) || menuInventory.getAmountAsInt(1) != 3
                || slot.decrStackSize(2).stackSize != 2 || slot.getStack().stackSize != 1)
            throw new AssertionError("Menu slot writeback");
        slot.getStack().stackSize = 0;
        menuInventory.set(1, copper, 5);
        slot.onSlotChanged();
        if (slot.getStack().stackSize != 5) throw new AssertionError("Stale menu write");
        source.stackTagCompound.setInteger("test", 8);
        if (copper.matches(source) || !copper.matches(copper.toStack(5))) throw new AssertionError("Stack alias");
        var blade = new net.minecraft.ItemStack(Item.swordIron).setQuality(net.minecraft.EnumQuality.fine);
        var sword = ItemResource.of(blade);
        if (sword.matches(blade.copy().setItemDamage(1)) || sword.matches(blade.copy().setAsArtifact())
                || sword.matches(blade.copy().setQuality(net.minecraft.EnumQuality.poor)))
            throw new AssertionError("MITE identity");
        var key = (DataComponentType<Integer>) BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(
                Identifier.parse("example:event_probe"));
        checkFluidsAndEnergy(key);
        var tagged = copper.with(key, 42);
        var inv = new ItemStacksResourceHandler(3);
        inv.set(0, tagged, 2);
        var access = ItemAccess.forHandlerIndex(inv, 0);
        if (access.getCapability(Capabilities.Item.ITEM).size() != 3 || !Capabilities.Item.BLOCK.isProxyable()
                || Capabilities.Item.ENTITY.contextClass() != Void.class
                || Capabilities.Item.ENTITY_AUTOMATION.contextClass() != net.minecraft.core.Direction.class)
            throw new AssertionError("Standard item capabilities");
        try (var tx = Transaction.openRoot()) {
            if (inv.insert(0, copper, 1, tx) != 0 || ItemAccess.forHandlerIndexStrict(inv, 0).exchange(sword, 1, tx) != 0
                    || access.oneByOne().exchange(sword, 2, tx) != 1 || !inv.getResource(1).equals(sword))
                throw new AssertionError("Exchange rules");
        }
        if (access.getAmount() != 2 || !inv.getResource(1).isEmpty()) throw new AssertionError("Exchange rollback");
        var bag = access.getCapability(Capabilities.Item.ITEM);
        try (var tx = Transaction.openRoot()) {
            var tool = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:tool"));
            if (bag.insert(ItemResource.of(new net.minecraft.ItemStack(tool)), 1, tx) != 0
                    || !access.getResource().equals(tagged)) throw new AssertionError("Forbidden nesting");
            if (bag.insert(sword, 2, tx) != 2 || bag.getAmountAsInt(0) != 2)
                throw new AssertionError("Bag insert");
        }
        if (!access.getResource().equals(tagged)) throw new AssertionError("Bag rollback");
        try (var tx = Transaction.openRoot()) {
            if (bag.insert(sword, 2, tx) != 2) throw new AssertionError("Bag commit");
            tx.commit();
        }
        var raw = copper.toStack();
        if (ItemAccess.forStack(raw).exchange(sword, 1, null) != 0 || !copper.matches(raw))
            throw new AssertionError("Stack replacement");
        try (var tx = Transaction.openRoot()) {
            if (ItemAccess.forStack(raw).exchange(tagged, 1, tx) != 1 || !tagged.matches(raw))
                throw new AssertionError("In-place component exchange");
            ItemAccess.forStack(raw).extract(tagged, 1, tx);
        }
        if (!copper.matches(raw)) throw new AssertionError("Shared stack rollback");
        var fields = new TransferFields();
        inv.set(1, sword, 1);
        inv.serialize(fields);
        var restored = new ItemStacksResourceHandler(3);
        restored.deserialize(fields);
        if (!restored.getResource(0).equals(access.getResource()) || restored.getAmountAsInt(0) != 2
                || !restored.getResource(1).equals(sword) || !restored.getResource(2).isEmpty()) throw new AssertionError("Inventory roundtrip");
    }

    private static final class TransferFields implements net.minecraft.world.level.storage.ValueInput,
            net.minecraft.world.level.storage.ValueOutput {
        private net.minecraft.NBTBase data;
        public <T> void store(com.mojang.serialization.MapCodec<T> codec, T value) {
            data = codec.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, value).getOrThrow();
        }
        public <T> java.util.Optional<T> read(com.mojang.serialization.MapCodec<T> codec) {
            return java.util.Optional.of(codec.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE, data).getOrThrow());
        }
    }

    private static void checkFluidsAndEnergy(DataComponentType<Integer> key) {
        var water = FluidResource.of(Fluids.WATER);
        var oil = FluidResource.of(OIL).with(key, 17);
        var codec = net.neoforged.neoforge.fluids.FluidStack.CODEC;
        var json = codec.encodeStart(JsonOps.INSTANCE, oil.toStack(500)).getOrThrow();
        var roundTrip = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        if (!json.getAsJsonObject().get("id").getAsString().equals("example:oil")
                || !oil.matches(roundTrip.split(100)) || roundTrip.getAmount() != 400)
            throw new AssertionError("Fluid stack codec");
        var tanks = new FluidStacksResourceHandler(3, 2000);
        tanks.set(0, oil, 1100);
        var power = new SimpleEnergyHandler(500, 60, 40, 200);
        var cells = new ItemStacksResourceHandler(2);
        cells.set(0, ItemResource.of(Item.ingotGold), 1);
        var access = ItemAccess.forHandlerIndex(cells, 0);
        var battery = new ItemAccessEnergyHandler(access, key, 100, 30);
        var tank = access.getCapability(Capabilities.Fluid.ITEM);
        for (boolean commit : new boolean[]{false, true}) {
            try (var tx = Transaction.openRoot()) {
                if (EnergyHandlerUtil.move(power, battery, 100, tx) != 30
                        || tanks.insert(0, water, 1, tx) != 0
                        || ResourceHandlerUtil.move(tanks, tank, oil::equals, 1000, tx) != 1000)
                    throw new AssertionError("Mixed transfer");
                if (commit) tx.commit();
            }
            if (power.getAmountAsInt() != (commit ? 170 : 200) || battery.getAmountAsInt() != (commit ? 30 : 0)
                    || tanks.getAmountAsInt(0) != (commit ? 100 : 1100)
                    || tank.getAmountAsInt(0) != (commit ? 1000 : 0))
                throw new AssertionError("Mixed rollback");
        }
        var fields = new TransferFields();
        tanks.serialize(fields);
        var restored = new FluidStacksResourceHandler(3, 2000);
        restored.deserialize(fields);
        if (!restored.getResource(0).equals(oil) || restored.getAmountAsInt(0) != 100
                || !restored.getResource(2).isEmpty()) throw new AssertionError("Fluid persistence");
        power.serialize(fields);
        var loaded = new SimpleEnergyHandler(500);
        loaded.deserialize(fields);
        if (loaded.getAmountAsInt() != 170) throw new AssertionError("Energy persistence");
        cells.serialize(fields);
        var decoded = new ItemStacksResourceHandler(2);
        decoded.deserialize(fields);
        if (!decoded.getResource(0).equals(cells.getResource(0))) throw new AssertionError("Tank component");
        cells.set(0, ItemResource.of(Item.bucketIronEmpty), 1);
        tanks.set(1, water, 1300);
        if (!FluidUtil.interactWithFluidHandler(access, tanks, null) || tanks.getAmountAsInt(1) != 300
                || !access.getResource().is(Item.bucketIronWater)
                || !FluidUtil.interactWithFluidHandler(access, tanks, null) || tanks.getAmountAsInt(1) != 1300)
            throw new AssertionError("Bucket and tank exchange");
        for (Item empty : new Item[]{Item.bucketIronEmpty, Item.bucketCopperEmpty, Item.bucketSilverEmpty,
                Item.bucketGoldEmpty, Item.bucketAncientMetalEmpty, Item.bucketMithrilEmpty, Item.bucketAdamantiumEmpty}) {
            for (var fluid : new Fluid[]{Fluids.WATER, Fluids.LAVA, Fluids.MILK}) {
                cells.set(0, ItemResource.of(empty).with(key, 19), 1);
                var bucket = access.getCapability(Capabilities.Fluid.ITEM);
                var resource = FluidResource.of(fluid);
                try (var tx = Transaction.openRoot()) {
                    if (bucket.insert(oil, 1000, tx) != 0 || bucket.insert(resource, 999, tx) != 0
                            || bucket.insert(resource, 1000, tx) != 1000
                            || FluidUtil.getFirstStackContained(access.getResource().toStack()).getFluid() != fluid
                            || bucket.extract(resource, 1, tx) != 0 || bucket.extract(resource, 1000, tx) != 1000
                            || !access.getResource().is(empty) || access.getResource().get(key) != 19)
                        throw new AssertionError("Bucket exchange " + empty);
                    tx.commit();
                }
            }
        }
    }

    private static void verifyArchery() {
        var bow = new net.minecraft.ItemStack(BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:river_bow")));
        var arrow = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:river_arrow"));
        var plain = new net.minecraft.ItemStack(BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:reed_bow")));
        if (plain.getMaxItemUseDuration() != bow.getMaxItemUseDuration()
                || plain.getItem().getItemInUseAction(plain, null) != net.minecraft.EnumItemInUseAction.BOW)
            throw new AssertionError("Bow ability");
        var reed = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:reed_arrow"));
        var inventory = new net.minecraft.InventoryPlayer(null) {
            // No player or world is attached to this isolated inventory.
            @Override public void setInventorySlotContents(int slot, net.minecraft.ItemStack stack) {
                mainInventory[slot] = stack;
            }
        };
        inventory.mainInventory[0] = bow;
        inventory.mainInventory[1] = new net.minecraft.ItemStack(reed);
        inventory.mainInventory[2] = new net.minecraft.ItemStack(arrow);
        if (!bow.canPerformAction(net.minecraft.world.item.MiteItemAbilities.BOW_SHOOT)
                || inventory.getReadiedArrow() != Item.arrowIron || !inventory.consumeArrow()
                || inventory.getReadiedArrow() != arrow || !inventory.consumeArrow()
                || inventory.getReadiedArrow() != null || inventory.consumeArrow())
            throw new AssertionError("Bow and arrow selection or consumption");
        System.out.println("Archery verified");
    }
}
