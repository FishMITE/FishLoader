package example;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.world.level.block.WorkbenchBlock;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

public final class MiteRuleExamples {
    public static void register() {
        Highway.registerItem(Identifier.parse("example:tempered_pick"), TemperedPick::new);
        Highway.registerBlock(Identifier.parse("example:smith_table"), SmithTable::new);
    }

    static final class TemperedPick extends ItemPickaxe implements IItemExtension {
        TemperedPick() {
            super(ConstructionContext.takeItemId(), Material.iron);
            setUnlocalizedName(ConstructionContext.defaultName());
            setTextureName(ConstructionContext.defaultTexture(null));
        }

        private static boolean tempered(ItemStack stack) {
            return stack != null && stack.getQuality() != null && !stack.getQuality().isAverageOrLower();
        }

        @Override public int getToolHarvestLevel(MiteRules.Harvest context, int level) {
            return tempered(context.tool()) ? level + 1 : level;
        }

        @Override public float getToolEfficiency(MiteRules.Harvest context, float speed) {
            return tempered(context.tool()) ? speed * 1.2F : speed;
        }

        @Override public int getRepairAmount(MiteRules.Repair context, int durability) {
            return tempered(context.base()) ? durability + durability / 4 : durability;
        }
    }

    static final class SmithTable extends WorkbenchBlock implements IBlockExtension {
        SmithTable() { super(Identifier.parse("mite:iron")); }

        @Override public float getWorkbenchSpeedBonus(MiteRules.Craft context, float bonus) {
            var player = context.player();
            return player != null && player.hasSkill(Skill.BLACKSMITHING) ? bonus + 0.2F : bonus;
        }
    }
}
