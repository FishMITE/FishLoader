package worldprobe;

import net.minecraft.*;

/** Disposable benchmark only. No entity is added to the server or to the saved level.
 * The synthetic inventory and actor list only exist inside the render call. */
final class DynamicScene {
    private final EntityZombie zombie;
    private final EntityItem drop;
    private final ItemStack torch = new ItemStack(Block.torchWood);
    private final ItemStack lava = new ItemStack(Item.bucketIronLava);
    private final ItemStack pick = new ItemStack(Item.pickaxeIron);
    private final int x, y, z;

    DynamicScene(WorldClient world, int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
        zombie = new EntityZombie(world);
        zombie.entityId = -13001;
        zombie.ticksExisted = 100;
        drop = new EntityItem(world,x+2.5,y+1.25,z+6.5,new ItemStack(Block.torchWood));
        drop.entityId = -13002;
        place(drop,x+2.5,y+1.25,z+6.5);
        drop.ticksExisted = 100;
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = 1; dz <= 16; dz++) {
                world.setBlock(x+dx,y,z+dz,Block.stone.blockID,0,2);
                if (Math.abs(dx) <= 3 && dz >= 6 && dz <= 10) {
                    world.setBlock(x+dx,y-1,z+dz,Block.stone.blockID,0,2);
                    world.setBlock(x+dx,y,z+dz,Block.waterStill.blockID,0,2);
                }
            }
        world.setBlock(x+3,y+1,z+11,Block.chest.blockID,0,2);
    }

    private static void place(Entity e, double x, double y, double z) {
        e.setPosition(x,y,z);
        e.prevPosX = e.lastTickPosX = x;
        e.prevPosY = e.lastTickPosY = y;
        e.prevPosZ = e.lastTickPosZ = z;
    }

    @SuppressWarnings("unchecked")
    void render(EntityRenderer renderer, int frame) {
        var client = Minecraft.getMinecraft();
        var inventory = client.thePlayer.inventory;
        int slot = inventory.currentItem;
        var saved = inventory.mainInventory[slot];
        int gui = client.gameSettings.gui_mode;
        var entities = client.theWorld.loadedEntityList;
        boolean dropped = frame >= 420;
        double phase = frame*.035;
        place(zombie,x+.5+1.65*Math.sin(phase),y+1,z+7.5);
        zombie.rotationYaw = zombie.prevRotationYaw = zombie.prevRenderYawOffset = zombie.renderYawOffset = 180;
        zombie.rotationYawHead = zombie.prevRotationYawHead = 180;
        zombie.limbSwing = frame*.16f;
        zombie.limbSwingAmount = zombie.prevLimbSwingAmount = .8f;
        drop.ticksExisted = frame;
        try {
            client.gameSettings.gui_mode = 0;
            inventory.mainInventory[slot] = frame < 240 ? null : frame < 330 ? torch : frame < 420 ? lava
                    : frame < 490 ? pick : frame < 550 ? null : torch;
            // Equip the temporary stack without advancing the simulation.
            for (int i = 0; i < 7; i++) renderer.itemRenderer.updateEquippedItem();
            entities.add(zombie);
            if (dropped) entities.add(drop);
            renderer.updateCameraAndRender(0);
        } finally {
            entities.remove(zombie);
            if (dropped) entities.remove(drop);
            client.gameSettings.gui_mode = gui;
            inventory.mainInventory[slot] = saved;
            for (int i = 0; i < 7; i++) renderer.itemRenderer.updateEquippedItem();
        }
    }
}
