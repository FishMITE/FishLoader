package org.moddedmite.fishloader.builtin.highway.game.advancements;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.*;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.triggers.*;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class MiteAdvancements {
    private MiteAdvancements() {}

    private static final StackTrigger PICKUP = CriteriaTriggers.register("mite:item_picked_up", new StackTrigger());
    private static final StackTrigger CRAFT = CriteriaTriggers.register("mite:crafted_item", new StackTrigger());
    private static final ActionTrigger ACTION = CriteriaTriggers.register("mite:action", new ActionTrigger());

    public static void bootstrap() {}

    // Delay host achievement initialization until the native item registry is ready.
    private static final class Fields {
        static final Map<Identifier, Achievement> byId = new LinkedHashMap<>();
        static final Map<StatBase, Identifier> byStat = new IdentityHashMap<>();
        static {
            bind("story/open_inventory", AchievementList.openInventory);
            bind("story/stick_picker", AchievementList.stickPicker);
            bind("story/build_oven", AchievementList.buildOven);
            bind("story/flint_finder", AchievementList.flintFinder);
            bind("story/cutting_edge", AchievementList.cuttingEdge);
            bind("story/mine_wood", AchievementList.mineWood);
            bind("story/build_work_bench", AchievementList.buildWorkBench);
            bind("story/build_shovel", AchievementList.buildShovel);
            bind("story/build_axe", AchievementList.buildAxe);
            bind("story/build_torches", AchievementList.buildTorches);
            bind("story/nuggets", AchievementList.nuggets);
            bind("story/better_tools", AchievementList.betterTools);
            bind("story/build_pickaxe", AchievementList.buildPickaxe);
            bind("story/build_chain_mail", AchievementList.buildChainMail);
            bind("story/build_furnace", AchievementList.buildFurnace);
            bind("story/wear_all_plate_armor", AchievementList.wearAllPlateArmor);
            bind("story/acquire_iron", AchievementList.acquireIron);
            bind("story/wear_all_adamantium_plate_armor", AchievementList.wearAllAdamantiumPlateArmor);
            bind("story/build_better_pickaxe", AchievementList.buildBetterPickaxe);
            bind("story/obsidian_furnace", AchievementList.obsidianFurnace);
            bind("story/portal", AchievementList.portal);
            bind("story/emeralds", AchievementList.emeralds);
            bind("story/mithril_ingot", AchievementList.mithrilIngot);
            bind("story/diamonds", AchievementList.diamonds);
            bind("story/enchantments", AchievementList.enchantments);
            bind("story/bookcase", AchievementList.bookcase);
            bind("story/enlightenment", AchievementList.enlightenment);
            bind("nether/portal_to_nether", AchievementList.portalToNether);
            bind("nether/ghast", AchievementList.ghast);
            bind("nether/blaze_rod", AchievementList.blazeRod);
            bind("nether/potion", AchievementList.potion);
            bind("nether/netherrack_furnace", AchievementList.netherrackFurnace);
            bind("nether/adamantium_ingot", AchievementList.adamantiumIngot);
            bind("nether/crystal_breaker", AchievementList.crystalBreaker);
            bind("end/the_end", AchievementList.theEnd);
            bind("end/the_end2", AchievementList.theEnd2);
            bind("adventure/on_a_rail", AchievementList.onARail);
            bind("adventure/build_club", AchievementList.buildClub);
            bind("adventure/overkill", AchievementList.overkill);
            bind("adventure/well_rested", AchievementList.wellRested);
            bind("adventure/seaworthy", AchievementList.seaworthy);
            bind("adventure/explorer", AchievementList.explorer);
            bind("adventure/runegate", AchievementList.runegate);
            bind("adventure/kill_enemy", AchievementList.killEnemy);
            bind("adventure/snipe_skeleton", AchievementList.snipeSkeleton);
            bind("husbandry/build_hoe", AchievementList.buildHoe);
            bind("husbandry/kill_cow", AchievementList.killCow);
            bind("husbandry/seeds", AchievementList.seeds);
            bind("husbandry/fishing_rod", AchievementList.fishingRod);
            bind("husbandry/fine_dining", AchievementList.fineDining);
            bind("husbandry/flour", AchievementList.flour);
            bind("husbandry/build_scythe", AchievementList.buildScythe);
            bind("husbandry/soil_enrichment", AchievementList.soilEnrichment);
            bind("husbandry/plant_doctor", AchievementList.plantDoctor);
            bind("husbandry/fly_pig", AchievementList.flyPig);
            bind("husbandry/wear_leather", AchievementList.wearLeather);
            bind("husbandry/eggs", AchievementList.eggs);
            bind("husbandry/cook_fish", AchievementList.cookFish);
            bind("husbandry/make_bread", AchievementList.makeBread);
            bind("husbandry/bake_cake", AchievementList.bakeCake);
            bind("husbandry/make_mycelium", AchievementList.makeMycelium);
            bind("husbandry/supersize_me", AchievementList.supersizeMe);
        }
        private static void bind(String path, Achievement stat) {
            var id = Identifier.parse("mite:" + path);
            byStat.put(stat, id);
            byId.put(id, stat);
        }
    }

    public static Identifier id(StatBase stat) { return Fields.byStat.get(stat); }
    public static boolean migrated(Identifier id) { return Fields.byId.containsKey(id); }
    public static Achievement worldAchievement(Identifier id) { return Fields.byId.get(id); }
    public static void mantleExposed(ServerPlayer player) { ACTION.fire(player, "mantle_exposed"); }

    public static void first(ServerPlayer player, Identifier id) {
        if (!id.getNamespace().equals("mite")) return;
        var achievement = Fields.byId.get(id);
        if (achievement == null) return;
        var info = player.worldObj.getWorldInfo();
        if (!info.hasAchievementUnlocked(achievement))
            info.unlockAchievement(achievement, player.getEntityName(), player.worldObj.getDayOfWorld(), false);
    }

    public static void action(ServerPlayer player, Identifier id) { ACTION.fire(player, id.getPath()); }
    public static void crafted(ServerPlayer player, ItemStack stack) { CRAFT.fire(player, stack); }
    public static void pickedUp(ServerPlayer player, ItemStack stack, int count) {
        if (count <= 0) return;
        var taken = stack.copy();
        taken.stackSize = count;
        PICKUP.fire(player, taken);
    }

    private record Action(Optional<Holder<LootItemCondition>> player, String action) implements SimpleCriterionTrigger.SimpleInstance {}
    private static final class ActionTrigger extends SimpleCriterionTrigger<Action> {
        private static final Codec<Action> CODEC = RecordCodecBuilder.create(i -> i.group(
                LootItemCondition.CODEC.optionalFieldOf("player").forGetter(Action::player),
                Codec.STRING.fieldOf("action").forGetter(Action::action)).apply(i, Action::new));
        public Codec<Action> codec() { return CODEC; }
        void fire(ServerPlayer player, String action) { trigger(player, value -> value.action.equals(action)); }
    }

    private record StackTest(Optional<Holder<LootItemCondition>> player, Optional<ItemPredicate> item,
                             Optional<String> tool) implements SimpleCriterionTrigger.SimpleInstance {
        boolean matches(ItemStack stack) {
            if (item.isPresent() && !item.get().test(stack)) return false;
            if (tool.isEmpty()) return true;
            return stack.getItem() instanceof ItemTool actual && actual.isEffectiveAgainstBlock(Block.obsidian, 0)
                    && (tool.get().equals("obsidian") || actual.isEffectiveAgainstBlock(Block.blockMithril, 0));
        }
    }

    private static final class StackTrigger extends SimpleCriterionTrigger<StackTest> {
        private static final Codec<String> TOOL = Codec.STRING.validate(name ->
                name.equals("obsidian") || name.equals("mithril") ? DataResult.success(name)
                        : DataResult.error(() -> "Unknown tool capability " + name));
        private static final Codec<StackTest> CODEC = RecordCodecBuilder.create(i -> i.group(
                LootItemCondition.CODEC.optionalFieldOf("player").forGetter(StackTest::player),
                ItemPredicate.CODEC.optionalFieldOf("item").forGetter(StackTest::item),
                TOOL.optionalFieldOf("tool").forGetter(StackTest::tool)).apply(i, StackTest::new));
        public Codec<StackTest> codec() { return CODEC; }
        void fire(ServerPlayer player, ItemStack stack) { trigger(player, value -> value.matches(stack)); }
    }
}
