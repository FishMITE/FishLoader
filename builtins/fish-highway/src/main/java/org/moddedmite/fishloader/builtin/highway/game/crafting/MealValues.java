package org.moddedmite.fishloader.builtin.highway.game.crafting;

import net.minecraft.Curse;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;
import net.minecraft.world.item.crafting.MiteRules.Food;

/** R196 cake slices and saturation effects carry nutrition without being inventory items. */
public final class MealValues {
    private MealValues() {}

    public static Food food(int satiation, int nutrition, boolean protein, boolean fats, boolean plants) {
        return food(satiation, nutrition, 0, protein, fats, plants);
    }

    public static Food food(int satiation, int nutrition, int sugar, boolean protein, boolean fats, boolean plants) {
        int nutrients = nutrition * 8000;
        return new Food(nutrition, satiation, protein ? nutrients : 0, fats ? nutrients : 0,
                plants ? nutrients : 0, sugar, (int) (sugar * 4.8F));
    }

    private static int satiation(EntityPlayer player, Food food) {
        if (food.sugar() <= 0 || player.canMetabolizeFoodSugars()) return food.satiation();
        return food.satiation() - Math.max(1, food.sugar() / 1000);
    }

    public static boolean canEatCake(EntityPlayer player, Food food) {
        return player.canEatAndDrink()
                && player.canIngest(satiation(player, food), food.nutrition(), food.sugar(), food.protein(), food.phytonutrients())
                && !player.hasCurse(Curse.cannot_eat_animals, true)
                && !player.hasCurse(Curse.cannot_eat_plants, true);
    }

    public static void apply(EntityPlayer player, Food food) {
        var stats = player.getFoodStats();
        stats.addSatiation(satiation(player, food));
        stats.addNutrition(food.nutrition());
        if (player instanceof ServerPlayer server) {
            server.addInsulinResistance(food.insulin());
            server.addProtein(food.protein());
            server.addEssentialFats(food.fats());
            server.addPhytonutrients(food.phytonutrients());
        }
    }
}
