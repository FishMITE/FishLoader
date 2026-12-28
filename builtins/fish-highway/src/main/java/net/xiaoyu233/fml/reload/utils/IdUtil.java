package net.xiaoyu233.fml.reload.utils;

import net.minecraft.BiomeGenBase;
import net.minecraft.Block;
import net.minecraft.Curse;
import net.minecraft.Item;
import net.minecraft.Potion;
import net.minecraft.Skill;
import net.xiaoyu233.fml.util.RangedIncrementNumber;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;
import org.moddedmite.fishloader.builtin.highway.api.PacketIds;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntitySlots;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;

public class IdUtil {
    private static int nextItemID = 4000;
    private static int nextBlockID = RuntimeSlots.BLOCK_COUNT - 1;
    private static int nextEnchantmentID = 96;
    private static int nextAchievementID = 136;
    //24-32
    private static final RangedIncrementNumber NEXT_POTION_ID = RangedIncrementNumber.create(24, Potion.potionTypes.length - 1);
    //17-63
    private static final RangedIncrementNumber NEXT_CURSE_ID = RangedIncrementNumber.create(17, Curse.cursesList.length - 1);
    private static final RangedIncrementNumber NEXT_BIOME_ID = RangedIncrementNumber.create(27, BiomeGenBase.biomeList.length - 1);
    private static final RangedIncrementNumber NEXT_SKILL_ID = RangedIncrementNumber.create(26, Skill.list.length - 1);
    private static int nextRenderType = 255;

    @Deprecated(since = "4.2.0", forRemoval = false)
    public static int getNextEnchantmentID(){
        return nextEnchantmentID++;
    }

    @Deprecated(since = "4.0.0")
    public static int getNextItemID() {
        var items = LegacyBindings.of(Item.class);
        var blocks = LegacyBindings.of(Block.class);
        while (nextItemID < RuntimeSlots.ITEM_COUNT - RuntimeSlots.ITEM_OFFSET) {
            int id = nextItemID++;
            int direct = id + RuntimeSlots.ITEM_OFFSET;
            if (items.unavailable(id) || items.unavailable(direct)
                    || (id < RuntimeSlots.BLOCK_COUNT && blocks.unavailable(id))) continue;
            items.reserve(id, null, -1);
            items.reserve(direct, null, -1);
            return id;
        }
        throw new IllegalStateException("No free legacy item ID");
    }

    @Deprecated(since = "4.0.0")
    public static int getNextBlockID() {
        var blocks = LegacyBindings.of(Block.class);
        var items = LegacyBindings.of(Item.class);
        while (nextBlockID >= RuntimeSlots.ITEM_OFFSET) {
            int id = nextBlockID--;
            if (blocks.unavailable(id) || items.unavailable(id)) continue;
            blocks.reserve(id, null, -1);
            return id;
        }
        throw new IllegalStateException("No free legacy block ID");
    }

    @Deprecated(since = "4.0.0")
    public static int getNextAchievementID(){
        return nextAchievementID++;
    }

    @Deprecated(since = "4.0.0")
    public static int getNextEntityID(){
        return EntitySlots.next();
    }

    @Deprecated(since = "4.0.0")
    public static int getNextPacketID(){
        return PacketIds.next();
    }

    public static int getNextRenderType(){
        return nextRenderType++;
    }

    @Deprecated(since = "4.0.0")
    public static int getNextPotionId(){
        return NEXT_POTION_ID.getNext();
    }

    @Deprecated(since = "4.2.0", forRemoval = false)
    public static int getNextCurseId(){
        return NEXT_CURSE_ID.getNext();
    }
    public static int getNextBiomeId(){
        return NEXT_BIOME_ID.getNext();
    }
    public static int getNextSkillId(){
        return NEXT_SKILL_ID.getNext();
    }
}
