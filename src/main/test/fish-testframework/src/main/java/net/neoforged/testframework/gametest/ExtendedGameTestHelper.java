package net.neoforged.testframework.gametest;

import net.minecraft.*;
import net.minecraft.gametest.framework.GameTestHelper;

public record ExtendedGameTestHelper(GameTestHelper helper) {
    public void assertContainerContains(int x,int y,int z,Item item) {
        if(helper.getBlockEntity(x,y,z) instanceof IInventory inv)
            for(int i=0;i<inv.getSizeInventory();i++) {
                var stack=inv.getStackInSlot(i);
                if(stack!=null && stack.getItem()==item) return;
            }
        helper.fail("Missing "+item+" at "+x+","+y+","+z);
    }
    public void assertDropped(Item item,int count) {
        int found=helper.entities(EntityItem.class).stream().map(EntityItem::getEntityItem)
                .filter(s->s.getItem()==item).mapToInt(s->s.stackSize).sum();
        helper.assertTrue(found>=count,"Expected "+count+" drops of "+item+", got "+found);
    }
}
