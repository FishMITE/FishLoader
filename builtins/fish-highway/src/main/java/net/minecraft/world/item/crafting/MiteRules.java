package net.minecraft.world.item.crafting;

import static org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.nativeValues;
import net.minecraft.*;
import static net.minecraft.core.component.MiteDataComponents.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.*;

/** R196 rule inputs. Treat supplied stacks as read-only. */
public final class MiteRules {
    private MiteRules() {}
    public static IItemExtension item(ItemStack stack) { return (IItemExtension)stack.getItem(); }
    public static boolean skillsAllowed(EntityPlayer player, int mask) {
        return mask == 0 || player == null || !player.worldObj.areSkillsEnabled()
                || player.hasAllOfTheseSkills(mask);
    }

    public record Harvest(ItemStack tool, BlockState state, World world, BlockPos pos, EntityPlayer player) {
        public int level(int original) {
            var material = tool.get(MATERIAL);
            if (material != null) original = ((IMaterialExtension)material).getToolHarvestLevel();
            return item(tool).getToolHarvestLevel(this, tool.getOrDefault(HARVEST_LEVEL, original));
        }

        public boolean skilled() {
            return skillsAllowed(player, tool.getOrDefault(HARVEST_REQUIREMENTS, 0));
        }

        public boolean effective(boolean original) {
            var profile = tool.get(DataComponents.TOOL);
            if (profile == null && nativeValues(tool.getItem()).has(DataComponents.TOOL)) return false;
            if (profile != null && !profile.rules().isEmpty()) {
                var block = state.getBlock();
                int base = tool.getItem() instanceof ItemTool t ? t.getMaterialHarvestLevel() : 0;
                original = !state.isAir() && profile.isCorrectForDrops(state) && level(base) >= requiredLevel(block.getMinHarvestLevel(state.getMetadata()));
            }
            return skilled() && item(tool).isToolEffective(this, original);
        }

        /** R196 falls back to bare hands below one. Never report one for a rejected tool. */
        public float strength(float original) {
            if (!skilled()) return 0;
            var profile = tool.get(DataComponents.TOOL);
            if (profile == null)
                return nativeValues(tool.getItem()).has(DataComponents.TOOL) ? 0 : original;
            return effective(original > 0) ? speed(original, true) : 0;
        }

        public float speed(float original, boolean effective) {
            var profile = tool.get(DataComponents.TOOL);
            if (profile != null && effective && !profile.equals(nativeValues(tool.getItem()).get(DataComponents.TOOL)))
                original = profile.getMiningSpeed(state);
            float adjusted = item(tool).getToolEfficiency(this, original);
            return Float.isFinite(adjusted) ? Math.max(0, adjusted) : original;
        }

        public int requiredLevel(int nativeLevel) {
            return ((IBlockExtension)state.getBlock()).getRequiredHarvestLevel(this,nativeLevel);
        }
    }
    public record Craft(EntityPlayer player, Container menu, CraftingResult recipe, ItemStack output, InventoryCrafting grid) {
        public Craft(EntityPlayer player, Container menu, CraftingResult recipe, ItemStack output) {
            this(player, menu, recipe, output, menu instanceof MITEContainerCrafting m ? m.craft_matrix : null);
        }

        // Native recipes can include a fixed labor cost. Only replace the component contribution.
        private float componentDelta() {
            if (grid == null || recipe.isRepair()) return 0;
            float delta = 0;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack stack = grid.getStackInSlot(i);
                if (stack == null) continue;
                float cost = stack.getCraftingDifficultyAsComponent();
                if (cost < 0) cost = stack.getItem().getLowestCraftingDifficultyToProduce();
                float adjusted = item(stack).getComponentDifficulty(stack, stack.getOrDefault(COMPONENT_DIFFICULTY, cost));
                if (adjusted == cost) continue;
                if (adjusted >= 0 && adjusted < Float.MAX_VALUE) delta += adjusted;
                if (cost >= 0 && cost < Float.MAX_VALUE) delta -= cost;
            }
            return delta;
        }
        public Block bench() {
            if (!(menu instanceof ContainerWorkbench)) return null;
            var custom=WorkbenchRules.custom(menu);
            return custom==null ? Block.workbench : custom;
        }
        public boolean permitted() {
            if (player == null) return true;
            boolean nativeSkill = !player.worldObj.areSkillsEnabled() || player.hasSkillsForCraftingResult(recipe)
                    || output.getItem().hasQuality() && !(recipe.recipe instanceof RecipesArmorDyes);
            return skills(nativeSkill) && WorkbenchRules.allows(this, recipe.recipe);
        }
        public boolean skills(boolean allowed) {
            boolean result=item(output).meetsCraftingSkills(this,allowed
                    && skillsAllowed(player, output.getOrDefault(CRAFTING_SKILL, 0)));
            return player==null ? result : ((IPlayerExtension)player).meetsCraftingSkills(this,result);
        }
        public float difficulty(EnumQuality quality) {
            Float base = output.get(CRAFTING_DIFFICULTY);
            float delta = componentDelta();
            float adjusted = base == null && delta == 0 ? recipe.getQualityAdjustedDifficulty(quality)
                    : CraftingResult.getQualityAdjustedDifficulty(Math.max(0, (base == null ? recipe.getUnmodifiedDifficulty() : base) + delta),
                            recipe.quality_override == null ? quality : recipe.quality_override);
            float value = item(output).getCraftingDifficulty(this, adjusted);
            if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite crafting difficulty");
            return Math.max(0,value);
        }
        public int experience(float difficulty) {
            if (player==null || recipe.is_experience_cost_exempt || !output.getItem().hasQuality()
                    || output.getQuality()==null || output.getQuality().isAverageOrLower()) return 0;
            int cost=item(output).getCraftingExperience(this,player.getCraftingExperienceCost(difficulty));
            return Math.max(0,((IPlayerExtension)player).getCraftingExperience(this,cost));
        }
    }
    public record Repair(ItemStack base, ItemStack ingredient, EntityPlayer player, BlockAnvil anvil) {
        public boolean material(boolean nativeMatch) {
            return base != null && ingredient != null && base.hasRepairCost()
                    && item(base).isRepairMaterial(this, nativeMatch);
        }

        public boolean combine() {
            if (base == null || ingredient == null || base.itemID != ingredient.itemID
                    || base.getItemSubtype() != ingredient.getItemSubtype()
                    || !base.isItemStackDamageable() || !ingredient.isItemStackDamageable()) return false;
            return item(base).canCombineForRepair(this, item(base).isCombineRepairable(base)
                    && item(ingredient).isCombineRepairable(ingredient));
        }

        public boolean skills(boolean allowed) {
            boolean result=item(base).meetsRepairSkills(this,allowed && skillsAllowed(player, base.getOrDefault(REPAIR_SKILL, 0)));
            return player==null ? result : ((IPlayerExtension)player).meetsRepairSkills(this,result);
        }
        public EnumQuality qualityLimit(EnumQuality limit) { return item(base).getRepairQualityLimit(this,limit); }
        public ItemStack finish(ItemStack result) {
            if (result==null) return null;
            int damage=base.getItemDamage();
            int restored=item(base).getRepairAmount(this,base.getOrDefault(REPAIR_AMOUNT,damage-result.getItemDamage()));
            if (restored <= 0) return null;
            if (restored != damage-result.getItemDamage()) result.setItemDamage((int)Math.clamp((long)damage-restored,0,result.getMaxDamage()));
            var output = item(base).getRepairResult(this,result);
            return output == null || output.stackSize != 1 ? null : output;
        }
    }
    public record Food(int nutrition,int satiation,int protein,int fats,int phytonutrients,int sugar,int insulin) {}
    public static Food food(ItemStack stack,EntityPlayer player) {
        Item source=stack.getItem();
        var base=new Food(source.getNutrition(),source.getSatiation(player),source.getProtein(),
                source.getEssentialFats(),source.getPhytonutrients(),source.getSugarContent(),source.getInsulinResponse());
        var food = stack.get(DataComponents.FOOD);
        var nutrients = stack.get(NUTRITION);
        var defaults = nativeValues(stack);
        if (food == null && defaults.has(DataComponents.FOOD)) return new Food(0,0,0,0,0,0,0);
        if (java.util.Objects.equals(food, defaults.get(DataComponents.FOOD))) food = null; // retain player-dependent sugar metabolism
        if (nutrients != null && nutrients.equals(defaults.get(NUTRITION))) nutrients = null;
        else if (nutrients == null && defaults.has(NUTRITION)) nutrients = new DataComponents.Nutrients(0,0,0,0,0);
        if (food != null || nutrients != null) base = new Food(
                food == null ? base.nutrition() : food.nutrition(), food == null ? base.satiation() : Math.max(0, Math.round(food.saturation())),
                nutrients == null ? base.protein() : nutrients.protein(), nutrients == null ? base.fats() : nutrients.fats(),
                nutrients == null ? base.phytonutrients() : nutrients.phytonutrients(),
                nutrients == null ? base.sugar() : nutrients.sugar(), nutrients == null ? base.insulin() : nutrients.insulin());
        var value=item(stack).getFoodValues(stack,player,base);
        return player==null ? value : ((IPlayerExtension)player).getFoodValues(stack,value);
    }
    public record Fuel(int burnTime, int heatLevel) {}

    public static Fuel fuel(ItemStack stack) {
        if (stack == null) return null;
        var inherited = org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps.fuel(stack);
        var ticks = stack.get(DataComponents.COOKING_FUEL);
        var heat = stack.get(FURNACE_FUEL);
        var nativeTicks = nativeValues(stack).get(DataComponents.COOKING_FUEL);
        boolean fixed = stack.hasNonDefault(DataComponents.COOKING_FUEL)
                || !NativeItemDefaults.inheritsVariant(stack.getItem(), DataComponents.COOKING_FUEL);
        if ((fixed || nativeTicks != null) && ticks == null) return new Fuel(0, 0);
        if (!fixed && nativeTicks != null && nativeTicks.equals(ticks)) ticks = null;
        if (ticks == null && heat == null) return inherited == null ? null : new Fuel(inherited.burnTime(), inherited.heatLevel());
        int duration = ticks != null ? ticks.resolvedBurnTime() : inherited != null ? inherited.burnTime() : stack.getItem().getBurnTime(stack);
        int temperature = heat != null ? heat : inherited != null ? inherited.heatLevel() : stack.getItem().getHeatLevel(stack);
        if (heat == null && temperature <= 0 && duration > 0) temperature = 1;
        return duration <= 0 || temperature <= 0 ? new Fuel(0, 0) : new Fuel(duration, temperature);
    }

    public static boolean canAddToFurnace(EntityPlayer player, ItemStack input) {
        if (input == null) return false;
        if (player == null || !player.worldObj.areSkillsEnabled()) return true;
        if (input.has(DataComponents.FOOD)) return player.hasSkill(Skill.FOOD_PREPARATION);
        if (input.getItem() instanceof ItemFood && nativeValues(input).has(DataComponents.FOOD)) return true;
        return player.hasAnyOfTheseSkillsets(TileEntityFurnace.getSkillsetsThatCanSmelt(input.getItem()));
    }

    public static int minimumHeat(ItemStack stack) {
        var recipe=org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.smeltingHolder(stack);
        return minimumHeat(stack,recipe==null ? 1 : recipe.value().heatLevel());
    }
    public static int minimumHeat(ItemStack stack,int recipeHeat) {
        int heat=Math.max(recipeHeat,TileEntityFurnace.getHeatLevelRequired(stack.itemID));
        int required = Math.max(heat, stack.getOrDefault(MINIMUM_HEAT, 1));
        return Math.max(required, item(stack).getMinimumSmeltingHeat(stack, required));
    }
    public static boolean accepts(ItemStack stack,BlockFurnace furnace) {
        return stack!=null && (furnace==null || item(stack).canSmeltIn(stack,furnace)
                && ((IBlockExtension)furnace).acceptsSmeltingInput(stack));
    }

    public static boolean acceptsInput(ItemStack stack, BlockFurnace furnace) {
        return accepts(stack, furnace) && (furnace == null || minimumHeat(stack) <= furnace.getMaxHeatLevel()
                && (furnace.acceptsLargeItems() || !Slot.isLargeItem(stack.getItem())));
    }

    public static int harvestWear(ItemStack stack, BlockBreakInfo info) {
        var profile = stack.get(DataComponents.TOOL);
        if (profile == null) return 0;
        int wear = profile.damagePerBlock();
        if (profile == nativeValues(stack.getItem()).get(DataComponents.TOOL)) wear = stack.getItem() instanceof ItemTool tool ? tool.getToolDecayFromBreakingBlock(info) : 0;
        return Math.max(0, item(stack).getHarvestWear(stack, info, wear));
    }

    /** Component tools share the native survival, target and hardness gates, even at speed one. */
    public static boolean wearTool(ItemStack stack, BlockBreakInfo info) {
        if (stack == null || info.world == null || info.world.isRemote || !stack.has(DataComponents.TOOL)
                || info.isResponsiblePlayerInCreativeMode() || info.getBlockHardness() <= 0) return false;
        var user = info.getHarvester();
        if (user == null || info.block.isPortable(info.world, user, info.x, info.y, info.z)) return false;
        var context = RuleScopes.harvest(stack,
                info.block, info.getMetadata(), info.world, new BlockPos(info.x,info.y,info.z),
                user instanceof EntityPlayer p ? p : null);
        float speed = ScopedValue.where(RuleScopes.TOOL, context)
                .call(() -> stack.getStrVsBlock(info.block, info.getMetadata()));
        if (speed < 1) return false;
        int wear = harvestWear(stack, info);
        if (wear > 0 && stack.isItemStackDamageable()) stack.tryDamageItem(DamageSource.generic, wear, user);
        return true;
    }
}
