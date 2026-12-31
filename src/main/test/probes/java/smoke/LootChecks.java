package smoke;

import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.ConditionReference;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ModifierDiagnostics;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import static net.minecraft.core.registries.BuiltInRegistries.*;

final class LootChecks {
    static void verify() {
        var random = new Random(10);
        var ore = BLOCK.getValueOrThrow(Identifier.parse("example:copper_ore"));
        var nugget = ITEM.getValueOrThrow(Identifier.parse("mite:copper_nugget"));
        var info = new BlockBreakInfo(ore.blockID, 0);
        var salt = BLOCK.getValueOrThrow(Identifier.parse("example:salt"));
        if (new BlockBreakInfo(salt.blockID, 0).dropBlockAsEntityItem(false) != 17
                || info.dropBlockAsEntityItem(false) != 0 || Block.dropBlockAsEntityItem(ore, info) != 0)
            throw new AssertionError("Legacy callback dispatch");
        if (LootPacks.rollBlock(new BlockBreakInfo(Block.sand.blockID, 0), random).isPresent()
                || !LootPacks.rollBlock(info, random).orElseThrow().isEmpty())
            throw new AssertionError("Unbound and empty drops confused");
        var bonus = LootPacks.rollBlock(new BlockBreakInfo(ore.blockID, 2), random).orElseThrow();
        if (bonus.size() != 2 || bonus.getFirst().getItem() != nugget || bonus.getFirst().stackSize != 3
                || bonus.getLast().getItem() != Item.stick || bonus.getLast().stackSize != 1)
            throw new AssertionError("Expected one raw subtable roll followed by one lower-priority append: " + bonus);
        var customGlm = LootPacks.rollBlock(new BlockBreakInfo(ore.blockID, 3), random).orElseThrow();
        if (customGlm.size() != 1 || customGlm.getFirst().getItem() != Item.stick || customGlm.getFirst().stackSize != 4)
            throw new AssertionError("Custom DeferredRegister GLM append_item failed: " + customGlm);
        info.responsible_item_stack = new ItemStack(Item.stick);
        var drops = LootPacks.rollBlock(info, random).orElseThrow();
        if (drops.size() != 1 || drops.getFirst().stackSize != 2 || drops.getFirst().getItem() != nugget)
            throw new AssertionError("Wrong tool drop: " + drops);
        if (!LootPacks.rollBlock(info.setMetadata(1), random).orElseThrow().isEmpty())
            throw new AssertionError("Ignored break context metadata");
        var exploded = info.setMetadata(0).setExploded(new Explosion(null, null, 0, 0, 0, 4.0F, 0.0F));
        boolean survivedFalse = false;
        for (int seed = 0; seed < 32; seed++) {
            if (LootPacks.rollBlock(exploded, new Random(seed)).orElseThrow().isEmpty()) {
                survivedFalse = true;
                break;
            }
        }
        if (!survivedFalse) throw new AssertionError("Ignored explosion survival");
        var access = (LootPacks.BreakAccess) info;
        if (!access.highway$claimLoot() || access.highway$claimLoot()) throw new AssertionError("Repeated claim");

        var zombieTable = Identifier.parse("example:entities/zombie");
        var origin = Vec3.createVectorHelper(0, 0, 0);
        var noPlayer = new LootParams.Builder(null).withParameter(LootContextParams.ORIGIN, origin)
                .create(LootContextParamSets.CHEST);
        if (LootPacks.rollEntity(Identifier.parse("minecraft:entities/pig"), noPlayer, random).isPresent()
                || !LootPacks.rollEntity(zombieTable, noPlayer, random).orElseThrow().isEmpty())
            throw new AssertionError("Wrong entity table resolution");

        var chestKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:chests/sample"));
        var inventory = new InventoryBasic("test", false, 3);
        var data = new NBTTagCompound();
        inventory.setInventorySlotContents(0, new ItemStack(Item.stick));
        inventory.setInventorySlotContents(1, new ItemStack(Item.stick));
        if (LootPacks.fillOnce(inventory, data, chestKey, 3) || inventory.getStackInSlot(2) != null)
            throw new AssertionError("Partial fill");
        inventory.setInventorySlotContents(1, null);
        if (!LootPacks.fillOnce(inventory, data, chestKey, 3) || inventory.getStackInSlot(0).getItem() != Item.stick
                || inventory.getStackInSlot(1).stackSize != 2 || inventory.getStackInSlot(2).getItem() != nugget)
            throw new AssertionError("Chest contents");
        inventory.setInventorySlotContents(1, null);
        inventory.setInventorySlotContents(2, null);
        if (LootPacks.fillOnce(inventory, data, chestKey, 4)) throw new AssertionError("Loot refilled");

        verifyPhase2Runtime(nugget, chestKey, origin);
    }

    private static void verifyPhase2Runtime(Item nugget, ResourceKey<LootTable> chestKey, Vec3 origin) {
        // ReloadableRegistries.Holder
        var holder = LootPacks.reloadableRegistries();
        if (holder.getLootTable(chestKey) == LootTable.EMPTY)
            throw new AssertionError("Missing chest table in ReloadableRegistries.Holder");
        var missingKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:chests/does_not_exist"));
        if (holder.getLootTable(missingKey) != LootTable.EMPTY)
            throw new AssertionError("Expected LootTable.EMPTY for missing key");

        // Standalone predicate & item_modifier loaded from example datapack
        var predId = Identifier.parse("example:always_stick");
        var modId = Identifier.parse("example:named_nugget");
        if (LootPacks.predicate(predId).isEmpty() || LootPacks.itemModifier(modId).isEmpty())
            throw new AssertionError("Standalone predicate or item_modifier not loaded");

        var stickTool = new ItemStack(Item.stick);
        var toolParams = new LootParams.Builder(null)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, stickTool)
                .create(LootContextParamSets.EMPTY);
        var ctx = new LootContext.Builder(toolParams)
                .withOptionalRandomSeed(7L)
                .withRegistries(holder.lookup())
                .create(Optional.empty());
        if (!ConditionReference.conditionReference(predId).build().test(ctx))
            throw new AssertionError("ConditionReference failed for stick tool");

        var modStack = ReferenceFunction.reference(modId).build().apply(new ItemStack(nugget), ctx);
        var modHolder = (MutableDataComponentHolder) modStack;
        if (!"Named Nugget".equals(modHolder.get(DataComponents.CUSTOM_NAME).getString()))
            throw new AssertionError("ReferenceFunction did not apply set_name");
        var modData = modHolder.get(DataComponents.LORE);
        if (modData == null || !modData.lines().stream().map(net.minecraft.network.chat.Component::getString).toList().equals(List.of("From item_modifier")))
            throw new AssertionError("ReferenceFunction did not apply set_lore");

        // SetLoreFunction modes: replace_all, append, insert, replace_section
        var loreStack = new ItemStack(Item.stick);
        SetLoreFunction.setLore(List.of("line0", "line2"), "replace_all").build().apply(loreStack, ctx);
        SetLoreFunction.setLore(List.of("line1"), "insert", 1, null).build().apply(loreStack, ctx);
        SetLoreFunction.setLore(List.of("line3"), "append").build().apply(loreStack, ctx);
        SetLoreFunction.setLore(List.of("mid"), "replace_section", 1, 2).build().apply(loreStack, ctx);
        var loreList = ((MutableDataComponentHolder) loreStack).get(DataComponents.LORE).lines().stream().map(net.minecraft.network.chat.Component::getString).toList();
        if (!loreList.equals(List.of("line0", "mid", "line3"))
                || loreStack.stackTagCompound.getCompoundTag("display").getTagList("Lore").tagCount() != 3)
            throw new AssertionError("SetLoreFunction mode mismatch " + loreList);


        // SetComponentsFunction
        var compStack = SetComponentsFunction
                .setComponent(Identifier.withDefaultNamespace("custom_name"), new JsonPrimitive("CompName"))
                .build().apply(new ItemStack(nugget), ctx);
        if (!"CompName".equals(((MutableDataComponentHolder) compStack).get(DataComponents.CUSTOM_NAME).getString()))
            throw new AssertionError("SetComponentsFunction failed");

        // SetEnchantmentsFunction + ApplyBonusCount + EnchantedCountIncreaseFunction + RandomChanceWithEnchantedBonus
        var fortuneTool = new ItemStack(Item.pickaxeIron);
        SetEnchantmentsFunction.setEnchantments()
                .withEnchantment(Identifier.withDefaultNamespace("fortune"), ConstantValue.exactly(3))
                .build().apply(fortuneTool, ctx);
        var fortuneParams = new LootParams.Builder(null)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, fortuneTool)
                .create(LootContextParamSets.EMPTY);
        var fortuneCtx = new LootContext.Builder(fortuneParams).withOptionalRandomSeed(42L).create(Optional.empty());
        var bonusStack = ApplyBonusCount.addUniformBonusCount(Identifier.withDefaultNamespace("fortune"), 2)
                .build().apply(new ItemStack(nugget, 1), fortuneCtx);
        if (bonusStack.stackSize < 1 || bonusStack.stackSize > 7)
            throw new AssertionError("ApplyBonusCount out of bounds: " + bonusStack.stackSize);

        var lootingTool = new ItemStack(Item.swordIron);
        SetEnchantmentsFunction.setEnchantments()
                .withEnchantment(Identifier.withDefaultNamespace("looting"), ConstantValue.exactly(2))
                .build().apply(lootingTool, ctx);
        var lootingId = Identifier.withDefaultNamespace("looting");
        var lootingDef = ctx.getResolver().registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(lootingId);
        if (net.minecraft.world.item.enchantment.EnchantmentHelper.getLevel(ctx.getResolver(), lootingTool, lootingId) != 2)
            throw new AssertionError("Looting level mismatch, max=" + lootingDef.maxLevel()
                    + " supported=" + net.minecraft.world.item.enchantment.EnchantmentHelper.supports(lootingDef, lootingTool, false)
                    + " raw=" + net.minecraft.world.item.enchantment.EnchantmentHelper.getDataEnchantments(lootingTool, false));
        var lootingParams = new LootParams.Builder(null)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, lootingTool)
                .create(LootContextParamSets.EMPTY);
        var lootingCtx = new LootContext.Builder(lootingParams).withOptionalRandomSeed(1L).create(Optional.empty());
        var lootStack = EnchantedCountIncreaseFunction.lootingMultiplier(ConstantValue.exactly(2))
                .setLimit(4).build().apply(new ItemStack(nugget, 1), lootingCtx);
        if (lootStack.stackSize != 4)
            throw new AssertionError("EnchantedCountIncreaseFunction expected clamped 4, got " + lootStack.stackSize);
        var chanceCond = new LootItemRandomChanceWithEnchantedBonusCondition(
                0.0F, new LevelBasedValue.Linear(1.0F, 0.0F), Identifier.withDefaultNamespace("looting"));
        if (!chanceCond.test(lootingCtx))
            throw new AssertionError("LootItemRandomChanceWithEnchantedBonusCondition failed");

        // SetContainerContents + ModifyContainerContents + SetContainerLootTable
        var box = new ItemStack(Block.chest);
        var containerId = Identifier.withDefaultNamespace("container");
        SetContainerContents.setContents(containerId)
                .withEntry(LootItem.lootTableItem(nugget))
                .build().apply(box, ctx);
        ModifyContainerContents.modifyContents(containerId, SetItemCountFunction.setCount(ConstantValue.exactly(3)).build())
                .build().apply(box, ctx);
        var contents = ((MutableDataComponentHolder) box).get(DataComponents.CONTAINER);
        if (contents == null || contents.getSlots() != 1
                || contents.copyStackInSlot(0).getItem() != nugget
                || contents.copyStackInSlot(0).stackSize != 3)
            throw new AssertionError("Set/ModifyContainerContents failed");

        var nested = net.minecraft.advancements.predicates.DataComponentMatchers.PREDICATES.parse(
                com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
                    {"minecraft:container":{"items":{"size":1,"contains":[{"count":{"min":3}}],"count":[{"test":{"count":3},"count":1}]}}}
                    """)).getOrThrow();
        if (!nested.test(box, holder.lookup()) || nested.test(loreStack, holder.lookup()))
            throw new AssertionError("Nested stack predicate");
        var portable = new TileEntityChest();
        WorldComponents.place(portable, box);
        portable.setCustomInvName("Cargo");
        if (!"Cargo".equals(((MutableDataComponentHolder)portable).get(DataComponents.CUSTOM_NAME).getString()))
            throw new AssertionError("Native chest name missing");
        var tracked = net.minecraft.core.component.DataComponentType.<Boolean>builder()
                .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).syncToTracking().build();
        var receiver = ((WorldComponents.Carrier)portable).highway$worldComponents();
        try {
            receiver.receive(net.minecraft.core.component.DataComponentPatch.builder().set(tracked, true).build(), false);
            if (!Boolean.TRUE.equals(receiver.view().get(tracked))) throw new AssertionError("Missing tracked value");
            receiver.receive(net.minecraft.core.component.DataComponentPatch.EMPTY, true);
            if (receiver.view().has(tracked) || !"Cargo".equals(portable.getCustomInvName()))
                throw new AssertionError("Incorrect snapshot replacement");
        } catch (java.io.IOException ex) { throw new AssertionError(ex); }
        portable.getStackInSlot(0).stackSize = 2;
        var portableTag = new NBTTagCompound();
        portable.writeToNBT(portableTag);
        var reopened = new TileEntityChest();
        reopened.readFromNBT(portableTag);
        var info = new BlockBreakInfo(Block.chest.blockID, 0);
        info.tile_entity = reopened;
        var harvest = new WorldComponents.Harvest();
        ScopedValue.where(WorldComponents.HARVEST, harvest).run(() -> {
            harvest.reserve(reopened);
            var drop = WorldComponents.drop(info, new ItemStack(Block.chest));
            if (harvest.deliver(drop, () -> false) || ((MutableDataComponentHolder)drop).has(DataComponents.CONTAINER))
                throw new AssertionError("Rejected drop retained contents");
            if (!harvest.deliver(drop, () -> true)) throw new AssertionError("Delivery failed");
            if (reopened.getStackInSlot(0) != null || ((MutableDataComponentHolder)drop)
                    .get(DataComponents.CONTAINER).copyStackInSlot(0).stackSize != 2)
                throw new AssertionError("Portable inventory not transferred");
            var second = WorldComponents.drop(info, new ItemStack(Block.chest));
            harvest.deliver(second, () -> true);
            if (((MutableDataComponentHolder)second).has(DataComponents.CONTAINER))
                throw new AssertionError("Duplicated container");
            var placed = new TileEntityChest();
            WorldComponents.place(placed, drop);
            if (!"Cargo".equals(placed.getCustomInvName())) throw new AssertionError("Lost chest name");
            if (placed.getStackInSlot(0).stackSize != 2) throw new AssertionError("Lost inventory on placement");
        });
        SetContainerLootTable.withLootTable(Identifier.withDefaultNamespace("chest"), chestKey.identifier(), 99L)
                .build().apply(box, ctx);
        var beTag = ((MutableDataComponentHolder) box).get(DataComponents.BLOCK_ENTITY_DATA).copyTag();
        var pending = ((MutableDataComponentHolder) box).get(DataComponents.CONTAINER_LOOT);
        if (!pending.equals(new DataComponents.ContainerLoot(chestKey.identifier(), 99L))
                || ((MutableDataComponentHolder) box).has(DataComponents.CONTAINER)
                || !"minecraft:chest".equals(beTag.getString("id")))
            throw new AssertionError("SetContainerLootTable failed");

        // TileEntityChest (RandomizableContainer) NBT round-trip & unpack
        var chest = new TileEntityChest();
        var chestComponents = (MutableDataComponentHolder) chest;
        chestComponents.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Cache"));
        var rc = (RandomizableContainer) chest;
        rc.setLootTable(chestKey, 3L);
        var saved = new NBTTagCompound();
        chest.writeToNBT(saved);
        if (!chestKey.identifier().toString().equals(saved.getString(RandomizableContainer.LOOT_TABLE_TAG))
                || saved.getLong(RandomizableContainer.LOOT_TABLE_SEED_TAG) != 3L)
            throw new AssertionError("ChestLootMixin writeToNBT missing LootTable tags");

        var loaded = new TileEntityChest();
        loaded.readFromNBT(saved);
        var loadedValues = (MutableDataComponentHolder) loaded;
        if (!"Cache".equals(loadedValues.get(DataComponents.CUSTOM_NAME).getString())
                || loadedValues.get(DataComponents.CONTAINER_LOOT).seed() != 3L || loadedValues.has(DataComponents.CONTAINER))
            throw new AssertionError("Tile components or lazy loot lost");
        var loadedRc = (RandomizableContainer) loaded;
        if (!chestKey.equals(loadedRc.getLootTable()) || loadedRc.getLootTableSeed() != 3L)
            throw new AssertionError("ChestLootMixin readFromNBT lost LootTable state");
        loadedRc.unpackLootTable(null);
        if (loadedRc.getLootTable() != null)
            throw new AssertionError("ChestLootMixin did not clear loot table on unpack");
        if (loadedValues.has(DataComponents.CONTAINER_LOOT) || !loadedValues.has(DataComponents.CONTAINER))
            throw new AssertionError("Unpacked inventory not visible");
        int filledSlots = 0;
        for (int i = 0; i < loaded.getSizeInventory(); i++) {
            if (loaded.getStackInSlot(i) != null) filledSlots++;
        }
        if (filledSlots != 2)
            throw new AssertionError("ChestLootMixin expected 2 filled slots, got " + filledSlots);

        // LootTable.EMPTY must never execute GLMs even with matching queriedLootTableId + conditions
        var oreMeta2 = new BlockBreakInfo(BLOCK.getValueOrThrow(Identifier.parse("example:copper_ore")).blockID, 2);
        var emptyParams = new LootParams.Builder(null)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withOptionalParameter(LootContextParams.BLOCK_BREAK_INFO, oreMeta2)
                .create(LootContextParamSets.EMPTY);
        var emptyCtx = new LootContext.Builder(emptyParams)
                .withOptionalRandomSeed(5L)
                .withQueriedLootTableId(Identifier.parse("example:blocks/copper_ore"))
                .create(Optional.empty());
        if (!LootTable.EMPTY.getRandomItems(emptyCtx).isEmpty())
            throw new AssertionError("LootTable.EMPTY executed global loot modifiers");

        // ModifierDiagnostics explain must match neoforge:loot_table_id conditions
        java.util.List<String> explained;
        try {
            explained = ModifierDiagnostics.of(Packet.class).execute("explain", "example:blocks/copper_ore");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        if (explained.stream().noneMatch(line -> line.contains("example:bonus"))
                || explained.stream().noneMatch(line -> line.contains("example:custom_append")))
            throw new AssertionError("ModifierDiagnostics explain missed GLM loot_table_id: " + explained);

        // TagEntry expand=true must apply entry functions
        var copperTag = net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse("c:ingots/copper"));
        var expandTable = LootTable.lootTable()
                .withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                        .add(net.minecraft.world.level.storage.loot.entries.TagEntry.expandTag(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOrThrow(copperTag))
                                .apply(SetItemCountFunction.setCount(ConstantValue.exactly(3)))))
                .build();
        var expanded = expandTable.getRandomItems(ctx);
        if (expanded.size() != 1 || expanded.getFirst().stackSize != 3)
            throw new AssertionError("TagEntry expand=true dropped entry functions: " + expanded);

        // SetItemCountFunction must not clamp to maxStackSize; LootTable.createStackSplitter splits into 3 stacks
        var splitTable = LootTable.lootTable()
                .withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                        .add(LootItem.lootTableItem(Item.pickaxeIron)
                                .apply(SetItemCountFunction.setCount(ConstantValue.exactly(3)))))
                .build();
        var splitDrops = splitTable.getRandomItems(ctx);
        if (splitDrops.size() != 3 || splitDrops.stream().anyMatch(s -> s.getItem() != Item.pickaxeIron || s.stackSize != 1))
            throw new AssertionError("SetItemCountFunction / stack splitter failed: " + splitDrops);

        // EntityPredicate periodicTick(0) must safely return false (no ArithmeticException)
        var zeroTickPred = net.minecraft.advancements.predicates.entity.EntityPredicate.entity().periodicTick(0).build();
        if (zeroTickPred.matches(null, origin, new EntityItem(null), holder.lookup()))
            throw new AssertionError("EntityPredicate periodicTick(0) should return false");

        // EnchantRandomlyFunction & EnchantWithLevelsFunction (with options filter)
        var fortuneOnly = net.minecraft.advancements.predicates.PredicateTargets.ofId(Identifier.withDefaultNamespace("fortune"));
        var randBook = EnchantRandomlyFunction.randomEnchantment(fortuneOnly, true)
                .build().apply(new ItemStack(Item.book), ctx);
        if (randBook.getItem() != Item.enchantedBook || randBook.getStoredEnchantmentTagList() == null
                || randBook.getStoredEnchantmentTagList().tagCount() != 1)
            throw new AssertionError("EnchantRandomlyFunction failed on book: " + randBook);
        var lvlPick = EnchantWithLevelsFunction.enchantWithLevels(ConstantValue.exactly(20), fortuneOnly)
                .build().apply(new ItemStack(Item.pickaxeIron), ctx);
        if (lvlPick.getEnchantmentTagList() == null || lvlPick.getEnchantmentTagList().tagCount() == 0)
            throw new AssertionError("EnchantWithLevelsFunction with options failed: " + lvlPick);

        // CopyBlockState must filter to requested properties and skip when empty
        for (var b : BLOCK) {
            var def = net.minecraft.world.level.block.state.StateDefinition.forBlock(b);
            if (def != null && !def.getProperties().isEmpty()) {
                var bid = BLOCK.getKey(b);
                var bstate = net.minecraft.world.level.block.state.BlockState.of(b, 0);
                var stateParams = new LootParams.Builder(null)
                        .withParameter(LootContextParams.BLOCK_STATE, bstate)
                        .create(LootContextParamSets.EMPTY);
                var stateCtx = new LootContext.Builder(stateParams).withOptionalRandomSeed(1L).create(Optional.empty());
                var untouched = new ItemStack(Item.stick);
                CopyBlockState.copyState(bid, List.of()).build().apply(untouched, stateCtx);
                var untouchedData = ((MutableDataComponentHolder) untouched).get(DataComponents.BLOCK_STATE);
                if (untouchedData != null)
                    throw new AssertionError("CopyBlockState wrote tag for empty properties list");

                var wantedProp = def.getProperties().getFirst().getName();
                var copied = new ItemStack(Item.stick);
                CopyBlockState.copyState(bid, List.of(wantedProp)).build().apply(copied, stateCtx);
                var stateTag = ((MutableDataComponentHolder) copied).get(DataComponents.BLOCK_STATE).properties();
                if (stateTag.size() != 1 || !stateTag.containsKey(wantedProp))
                    throw new AssertionError("CopyBlockState did not filter properties: " + stateTag);
                break;
            }
        }
    }
}
