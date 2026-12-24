package worldprobe;

import net.minecraft.Block;
import net.minecraft.WorldClient;

/** Controlled lighting fixtures in the disposable client world only. */
record LocalLightingScene(WorldClient world, int x, int y, int z) {
    static void frame(WorldClient world, String route, int x, int y, int z, int frame) {
        if (frame != 100 && frame != 240 && frame != 330 && frame != 420 && frame != 490 && frame != 550) return;
        var scene = new LocalLightingScene(world, x, y, z);
        if (route.equals("rainyard")) {
            scene.rainyard(frame);
            return;
        }
        if (route.equals("alcove")) {
            scene.alcove(frame);
            return;
        }
        if (route.equals("cornell")) {
            scene.cornell(frame);
            return;
        }
        if (frame == 100) scene.build(route);
        if (frame == 100 || frame == 240 || frame == 330) scene.source(route, frame != 240);
        if (frame == 420 || frame == 490)
            scene.fill(-1, 1, 8, 1, 3, 8, frame == 420 ? Block.cobblestone : null);
        if (frame == 550) scene.source(route, true);
    }

    private void put(int dx, int dy, int dz, Block block) {
        world.setBlock(x + dx, y + dy, z + dz, block == null ? 0 : block.blockID,
                block == Block.torchWood || block == Block.torchRedstoneActive ? 5 : 0, 2);
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (int dy = y0; dy <= y1; dy++)
            for (int dz = z0; dz <= z1; dz++)
                for (int dx = x0; dx <= x1; dx++) put(dx, dy, dz, block);
    }

    // Camera (0.5,3.2,2.5) looks down +Z. A single bank of lamps behind
    // the screen makes leakage visible, with matching covered/open paving.
    private void rainyard(int frame) {
        if (frame == 100) {
            fill(-7,0,0,7,0,18,Block.stone);
            fill(-1,0,0,1,0,18,Block.cobblestone);
            fill(-6,1,17,6,6,17,Block.brick);
            for (int side : new int[]{-1,1}) {
                fill(side*6,1,2,side*6,6,16,Block.brick);
                fill(side*5,1,6,side*5,4,6,Block.wood);
            }
            fill(-5,5,3,-2,5,8,Block.planks);
            fill(2,5,3,5,5,8,Block.glass);
            fill(-1,3,12,1,3,12,Block.glowStone);
        }
        if (frame == 330 || frame == 420 || frame == 490 || frame == 550)
            fill(-5,1,9,5,6,9,frame == 420 ? Block.stone : frame == 490 ? null : Block.glass);
        System.out.println("Rainyard frame=" + frame + " rain=" + ShadowScene.rain(frame)
                + " screen=" + (frame == 420 ? "stone" : frame == 330 || frame == 550 ? "glass" : "open"));
    }

    // Keep the camera inside a sealed shell. Only the skylight, wall colors
    // and sun angle change between the five warm-up captures.
    private void cornell(int frame) {
        Block white = Block.blockNetherQuartz;
        if (frame == 100) {
            fill(-4, 0, 0, 4, 0, 13, white);
            fill(-4, 7, 0, 4, 7, 13, white);
            fill(-4, 1, 0, 4, 6, 0, white);
            fill(-4, 1, 13, 4, 6, 13, white);
            fill(-3, 1, 8, -2, 2, 9, white);
            fill(2, 1, 9, 3, 3, 10, white);
        }
        if (frame == 100 || frame == 240 || frame == 330) {
            boolean swap = frame == 240;
            fill(-5, 0, 0, -5, 7, 13, swap ? Block.blockLapis : Block.brick);
            fill(5, 0, 0, 5, 7, 13, swap ? Block.brick : Block.blockLapis);
        }
        if (frame == 100 || frame == 330 || frame == 420)
            fill(-3, 7, 5, 3, 7, 11, frame == 330 ? white : null);
    }

    // A one-block gap under a quartz shelf. At noon the colored floor strips
    // in front of it illuminate the underside. Close the skylight to test leaks.
    private void alcove(int frame) {
        Block white = Block.blockNetherQuartz;
        if (frame == 100) {
            fill(-5, 0, 0, 5, 0, 9, white);
            fill(-5, 5, 0, 5, 5, 9, white);
            fill(-5, 1, 0, 5, 4, 0, white);
            fill(-5, 1, 9, 5, 4, 9, white);
            for (int dx : new int[]{-5, 5}) fill(dx, 1, 1, dx, 4, 8, Block.planks);
            fill(0, 1, 6, 0, 2, 8, white);
        }
        if (frame == 100 || frame == 240 || frame == 330) {
            fill(-4, 0, 4, -1, 0, 5, frame == 240 ? Block.blockLapis : Block.brick);
            fill(1, 0, 4, 4, 0, 5, frame == 240 ? Block.brick : Block.blockLapis);
        }
        if (frame == 100 || frame == 330 || frame == 420)
            fill(-4, 5, 4, 4, 5, 5, frame == 330 ? white : null);
        if (frame == 100 || frame == 490 || frame == 550)
            fill(-4, 2, 6, 4, 2, 8, frame == 490 ? null : white);
    }

    private void build(String route) {
        boolean street = route.equals("street"), mine = route.equals("mine");
        Block wall = route.equals("actors") ? Block.stone : route.equals("cabin") ? Block.planks : mine ? Block.stone : Block.brick;
        fill(-7, 0, 0, 7, 0, 18, street ? Block.cobblestone : mine ? Block.stone : Block.planks);
        if (!street) {
            fill(-6, 1, 0, 6, 6, 0, wall);
            fill(-6, 1, 17, 6, 6, 17, wall);
            fill(-6, 7, 0, 6, 7, 17, wall);
        }
        for (int side : new int[]{-1, 1}) {
            fill(side * 6, 1, 1, side * 6, 6, 16, wall);
            for (int dz = 4; dz <= 16; dz += 4) {
                int dx = side * 5;
                fill(dx, 1, dz, dx, 6, dz, Block.wood);
                if (!street) fill(-4, 6, dz, 4, 6, dz, Block.wood);
                if (mine) {
                    fill(dx, 1, dz + 1, dx, 1 + dz % 3, dz + 1, Block.cobblestone);
                } else if (street) {
                    put(dx, 4, dz, (dz & 4) != 0 ? Block.glowStone : Block.pumpkinLantern);
                    fill(side * 6, 2, dz - 2, side * 6, 3, dz - 1, Block.glass);
                } else if (route.equals("cabin")) {
                    put(side * 4, 1, dz, Block.fence);
                    put(side * 4, 2, dz, Block.torchWood);
                }
            }
        }
        if (route.equals("gallery")) {
            // Test polished and matte receivers at the same height and angle.
            Block[] strips = {Block.stone, Block.blockIron, Block.blockGold, Block.obsidian,
                    Block.blockSilver, Block.blockCopper, Block.planks};
            for (int i = 0; i < strips.length; i++) {
                fill(i - 3, 0, 3, i - 3, 0, 16, strips[i]);
                fill(i - 3, 1, 14, i - 3, 2, 14, strips[i]);
            }
            if (Boolean.getBoolean("probe.rtxGlass")) fill(-3, 1, 9, 3, 4, 9, Block.glass);
            fill(-4, 1, 16, -2, 4, 16, Block.blockLapis);
            fill(2, 1, 16, 4, 4, 16, Block.brick);
            for (int dx : new int[]{-4, 4}) {
                put(dx, 2, 7, Block.glowStone);
                put(dx, 4, 13, Block.glowStone);
            }
        }
        if (route.equals("window")) {
            fill(6, 2, 5, 6, 5, 11, null);
            fill(-6, 2, 5, -6, 5, 11, null);
            fill(-3, 1, 12, 3, 1, 12, Block.stone);
        }
        if (mine) {
            fill(-2, -1, 10, 2, -1, 13, Block.stone);
            put(-4, 1, 6, Block.torchWood);
        }
        if (street) {
            for (int dx : new int[]{-3, 3}) {
                fill(dx, 1, 10, dx, 3, 10, Block.fence);
                put(dx, 4, 10, Block.glowStone);
            }
        }
    }

    private void source(String route, boolean on) {
        switch (route) {
            case "gallery" -> fill(-1, 3, 11, 1, 3, 11, on ? Block.glowStone : null);
            case "mine" -> fill(-2, 0, 10, 2, 0, 13, on ? Block.lavaStill : Block.stone);
            case "cabin" -> put(0, 1, 10, on ? Block.torchWood : null);
            case "window" -> put(0, 2, 12, on ? Block.glowStone : null);
            case "street" -> fill(-1, 1, 13, 1, 1, 13, on ? Block.pumpkinLantern : null);
        }
    }
}
