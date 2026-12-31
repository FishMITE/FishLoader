package smoke;

import java.util.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements;
import net.minecraft.advancements.*;
import net.minecraft.commands.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.*;
import net.minecraft.advancements.triggers.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.PlayerAdvancements;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;

final class AdvancementChecks {
    static ServerPlayer player() throws Exception {
        return WorldEventChecks.serverPlayer();
    }

    static PlayerAdvancements progress(ServerPlayer player) {
        return player.getAdvancements();
    }

    private static void craftRecipe(ServerPlayer player, Item ingot, Item other, String id) {
        var grid = new InventoryCrafting(null, 3, 3);
        var inputs = new ItemStack[9];
        inputs[0] = new ItemStack(ingot);
        inputs[1] = new ItemStack(other);
        grid.setInventory(inputs);
        var result = CraftingManager.getInstance().findMatchingRecipe(grid, null, null);
        if (result == null || !Identifier.parse(id).equals(
                org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.recipeId(result)))
            throw new AssertionError("Expected " + id);
        var input = new InventoryBasic("input", false, 9);
        input.setInventorySlotContents(0, inputs[0]);
        input.setInventorySlotContents(1, inputs[1]);
        var slot = new SlotCrafting(player, input, new InventoryBasic("result", false, 1), 0, 0, 0);
        slot.crafting_result = result;
        slot.onPickupFromSlot(player, result.item_stack);
        if (input.getStackInSlot(0) != null || input.getStackInSlot(1) != null)
            throw new AssertionError("Unconsumed ingredients " + id);
    }

    static void craft(ServerPlayer player, Identifier id) {
        CriteriaTriggers.RECIPE_CRAFTED.trigger(player, ResourceKey.create(Registries.RECIPE, id), List.of());
    }

    private static boolean done(ServerPlayer player, Achievement achievement) {
        var id = MiteAdvancements.id(achievement);
        var holder = AdvancementData.current().manager().get(id);
        if (holder == null) throw new AssertionError("Missing " + id);
        return progress(player).getOrStartProgress(holder).isDone();
    }

    private static final class Drop extends EntityItem {
        ItemStack stack;
        private Drop() { super(null); }
        @Override public ItemStack getEntityItem() { return stack; }
        @Override public boolean canBePickedUpBy(EntityLivingBase player) { return true; }
        @Override public void playSound(String sound, float volume, float pitch) {}
        void init(ServerPlayer player) {
            stack = new ItemStack(Item.leather, 3);
            worldObj = player.worldObj;
            rand = new Random(196);
        }
    }

    static final class CraftWorld extends WorldServer {
        private CraftWorld() { super(null, null, "", 0, null, null, null); }
        @Override public void sendPacketToAllPlayersInThisDimension(Packet packet) {}
        void init(World original) throws Exception {
            var field = World.class.getDeclaredField("provider");
            field.setAccessible(true);
            field.set(this, new WorldProviderSurface());
            worldAccesses = new ArrayList<>();
            worldInfo = original.getWorldInfo();
            rand = new Random(196);
        }
    }

    static void take(ServerPlayer player, ItemStack stack) {
        var grid = new InventoryBasic("input", false, 1);
        grid.setInventorySlotContents(0, new ItemStack(Item.stick, 2));
        var result = new InventoryBasic("result", false, 1);
        var slot = new SlotCrafting(player, grid, result, 0, 0, 0);
        slot.crafting_result = new CraftingResult(stack, 1, null, null).setConsumption(1);
        slot.onPickupFromSlot(player, stack);
        if (grid.getStackInSlot(0).stackSize != 1) throw new AssertionError("Ingredient consumption");
    }

    private static void verifyMite(ServerPlayer one, ServerPlayer two) throws Exception {
        ((WorldEventChecks.OfflinePlayer)one).name = "one";
        ((WorldEventChecks.OfflinePlayer)two).name = "two";
        two.worldObj = one.worldObj;
        one.inventory.setInventorySlotContents(1, new ItemStack(Item.leather));
        var drop = WorldEventChecks.shell(Drop.class);
        drop.init(one);
        Arrays.setAll(one.inventory.mainInventory, i -> new ItemStack(Item.stick, new ItemStack(Item.stick).getMaxStackSize()));
        drop.onCollideWithPlayer(one);
        if (drop.stack.stackSize != 3) throw new AssertionError("Full inventory");
        if (done(one, AchievementList.killCow)) throw new AssertionError("Transfer counted as pickup");
        var leather = new ItemStack(Item.leather);
        leather.stackSize = leather.getMaxStackSize() - 1;
        one.inventory.mainInventory[1] = leather;
        drop.onCollideWithPlayer(one);
        if (drop.stack.stackSize != 2) throw new AssertionError("Partial pickup " + drop.stack.stackSize);
        Arrays.fill(one.inventory.mainInventory, null);
        drop.onCollideWithPlayer(one);
        if (!drop.isDead) throw new AssertionError("Complete pickup");
        if (!done(one, AchievementList.killCow)) throw new AssertionError("Leather pickup");
        var world = WorldEventChecks.shell(CraftWorld.class);
        world.init(one.worldObj);
        one.worldObj = world;
        take(one, new ItemStack(Item.pickaxeCopper));
        if (done(one, AchievementList.buildBetterPickaxe)) throw new AssertionError("Copper tool");
        take(one, new ItemStack(Item.pickaxeAdamantium));
        if ((world.getWorldInfo().getVillageConditions() & 16) == 0) throw new AssertionError("Village tool bit");
        if (!done(one, AchievementList.buildBetterPickaxe) || !done(one, AchievementList.crystalBreaker))
            throw new AssertionError("Tool capability");
        take(one, new ItemStack(Block.enchantmentTableEmerald));
        if (!done(one, AchievementList.enchantments)) throw new AssertionError("Emerald table");
        take(two, new ItemStack(Block.enchantmentTable));
        if (!done(two, AchievementList.enchantments)) throw new AssertionError("Diamond table");
        take(one, new ItemStack(Block.bookShelf));
        var info = two.worldObj.getWorldInfo();
        if (!info.hasAchievementUnlocked(AchievementList.bookcase) || done(two, AchievementList.bookcase))
            throw new AssertionError("World vs personal");
        take(two, new ItemStack(Block.bookShelf));
        if (!"one".equals(info.getWorldAchievement(AchievementList.bookcase).username))
            throw new AssertionError("First owner");
        one.triggerAchievement(AchievementList.portalToNether);
        MiteAdvancements.mantleExposed(two);
        var mantle = AdvancementData.current().manager().get(MiteAdvancements.id(AchievementList.portalToNether));
        if (!done(one, AchievementList.portalToNether) || !done(two, AchievementList.portalToNether)
                || !progress(one).getOrStartProgress(mantle).getCriterion("visible").isDone()
                || !progress(two).getOrStartProgress(mantle).getCriterion("mined").isDone())
            throw new AssertionError("Mantle alternatives");
    }

    static void rewards() throws Exception {
        var player = (WorldEventChecks.OfflinePlayer)player();
        var world = WorldEventChecks.shell(CraftWorld.class);
        world.init(player.worldObj);
        player.worldObj = world;
        take(player, new ItemStack(Item.pickaxeAdamantium));
        if ((world.getWorldInfo().getVillageConditions() & 16) == 0 || done(player, AchievementList.buildBetterPickaxe)
                || !done(player, AchievementList.crystalBreaker)) throw new AssertionError("Overridden tool condition");

        var reaction = AdvancementData.current().manager().get(Identifier.parse("example:reaction"));
        if (!progress(player).getOrStartProgress(reaction).isDone())
            throw new AssertionError("External trigger did not respond to the crafted tool");

        var reward = AdvancementData.current().manager().get(Identifier.parse("example:reward"));
        var undo = new java.util.concurrent.atomic.AtomicBoolean(true);
        NeoForge.EVENT_BUS.addListener(AdvancementProgressEvent.class, event -> {
            if (event.getEntity() == player && event.getAdvancement().equals(reward)
                    && event.getProgressType() == AdvancementProgressEvent.ProgressType.GRANT && undo.getAndSet(false))
                progress(player).revoke(reward, event.getCriterionName());
        });
        int originalXp = player.experience;
        if (!progress(player).award(reward, "signal") || progress(player).getOrStartProgress(reward).hasProgress()
                || player.experience != originalXp) throw new AssertionError("Revocation in callback must prevent reward");
        var events = new ArrayList<String>();
        NeoForge.EVENT_BUS.addListener(AdvancementProgressEvent.class, event -> {
            if (event.getEntity() == player) events.add(event.getProgressType() + " " + event.getAdvancement().id());
        });
        NeoForge.EVENT_BUS.addListener(AdvancementEarnEvent.class, event -> {
            if (event.getEntity() == player) events.add("earned " + event.getAdvancement().id());
        });
        var context = CommandBuildContext.builtin();
        var dispatcher = new Commands(context, d -> Commands.registerBuiltinCommands(d,
                Commands.CommandSelection.DEDICATED, context)).getDispatcher();
        var source = new CommandSourceStack(CommandSource.NULL, player, Vec3.createVectorHelper(0, 0, 0),
                0, 0, world, net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS, "probe", null, player, true, true);
        String grant = "advancement grant @s only example:reward";
        int xp = player.experience;
        if (dispatcher.execute(grant, source) != 1 || dispatcher.execute(grant, source) != 0
                || player.experience != xp + 5 || !events.equals(List.of(
                        "GRANT example:reward", "GRANT example:copper", "earned example:copper")))
            throw new AssertionError("Reward cascade " + events + " XP " + player.experience);
        if (dispatcher.execute("advancement revoke @s only example:reward signal", source) != 1
                || !events.getLast().equals("REVOKE example:reward")) throw new AssertionError(events);
        Arrays.setAll(player.inventory.mainInventory, i -> new ItemStack(Item.stick, new ItemStack(Item.stick).getMaxStackSize()));
        if (dispatcher.execute(grant, source) != 1 || player.experience != xp + 10 || player.dropped == null
                || player.dropped.getItem() != Item.ingotCopper || player.dropped.stackSize != 3)
            throw new AssertionError("Overflow " + player.dropped);
        var partial = new ItemStack(Item.ingotCopper);
        partial.stackSize = partial.getMaxStackSize() - 1;
        player.inventory.setInventorySlotContents(0, partial);
        player.dropped = null;
        if (dispatcher.execute("advancement revoke @s only example:reward", source) != 1
                || dispatcher.execute(grant, source) != 1 || partial.stackSize != partial.getMaxStackSize()
                || player.dropped == null || player.dropped.stackSize != 2)
            throw new AssertionError("Partial reward overflow " + player.dropped);
        if (dispatcher.execute("advancement grant @s from mite:end/the_end", source) != 2
                || done(player, AchievementList.blazeRod)
                || dispatcher.execute("advancement revoke @s through mite:end/the_end", source) != 2
                || dispatcher.execute("advancement grant @s until mite:end/the_end", source) <= 1
                || !done(player, AchievementList.blazeRod) || done(player, AchievementList.theEnd2))
            throw new AssertionError("Tree selection");
    }

    // Check every native binding independently of the gameplay tests for representative actions.
    private static void verifyBindings() throws Exception {
        var player = player();
        var manager = AdvancementData.current().manager();
        var ids = new HashSet<Identifier>();
        var stackTests = Set.of(AchievementList.killCow, AchievementList.buildBetterPickaxe,
                AchievementList.crystalBreaker, AchievementList.bookcase, AchievementList.enchantments);
        for (Object entry : AchievementList.achievementList) {
            var stat = (Achievement)entry;
            var id = MiteAdvancements.id(stat);
            if (id == null || !ids.add(id) || manager.get(id) == null) throw new AssertionError(stat.getName());
            var value = progress(player).getOrStartProgress(manager.get(id));
            if (value.hasProgress()) throw new AssertionError("Cross-award " + id);
            player.addStat(stat, 0);
            if (value.hasProgress()) throw new AssertionError("Zero stat " + id);
            player.triggerAchievement(stat);
            if (stackTests.contains(stat)) {
                if (value.isDone()) throw new AssertionError("Bypassed stack predicate " + id);
            } else {
                if (!value.isDone()) throw new AssertionError("Missing native action " + id);
                var obtained = value.getFirstProgressDate();
                player.triggerAchievement(stat);
                if (!obtained.equals(value.getFirstProgressDate())) throw new AssertionError("Duplicate " + id);
            }
        }
        if (ids.size() != 62) throw new AssertionError("Native binding count " + ids.size());
    }

    static void verify(Item ingot) throws Exception {
        verifyBindings();
        Class.forName("net.minecraft.SlotCrafting", false, AdvancementChecks.class.getClassLoader());
        var manager = AdvancementData.current().manager();
        var copper = manager.get(Identifier.parse("example:copper"));
        var craft = manager.get(Identifier.parse("example:craft"));
        var one = player();
        var two = player();
        one.inventory.setInventorySlotContents(0, new ItemStack(ingot));
        var value = progress(one).getOrStartProgress(copper);
        if (!value.isDone() || progress(two).getOrStartProgress(copper).isDone()) throw new AssertionError("Inventory isolation");
        if (!progress(one).revoke(copper, "custom") || value.isDone()) throw new AssertionError("Revoke");
        one.inventory.setInventorySlotContents(0, new ItemStack(Item.ingotCopper));
        if (!value.isDone()) throw new AssertionError("OR");
        craftRecipe(one, ingot, Item.stick, "example:shaped");
        craftRecipe(one, ingot, Item.stick, "example:shaped");
        if (progress(one).getOrStartProgress(craft).getPercent() != 0.5F) throw new AssertionError("Duplicate");
        var tag = new NBTTagCompound();
        progress(one).write(tag);
        progress(two).read(tag);
        craftRecipe(two, ingot, Item.ingotCopper, "example:shapeless");
        var restored = progress(two).getOrStartProgress(craft);
        if (!restored.isDone() || !progress(two).revoke(craft, "first") || restored.getPercent() != 0.5F
                || progress(two).revoke(craft, "first")) throw new AssertionError("AND restoration and revoke");
        verifyMite(one, two);
        var ops = AdvancementData.current().registries().jsonOps();
        for (var json : List.of("""
                {"criteria":{"x":{"trigger":"minecraft:recipe_crafted","conditions":{"recipe_id":"example:shaped"}}}}
                """, """
                {"criteria":{"x":{"trigger":"example:unknown"}}}
                """, """
                {"criteria":{"x":{"trigger":"minecraft:impossible"}},"requirements":[["y"]]}
                """))
            if (Advancement.CODEC.parse(ops, com.google.gson.JsonParser.parseString(json)).result().isPresent())
                throw new AssertionError(json);
    }
}
