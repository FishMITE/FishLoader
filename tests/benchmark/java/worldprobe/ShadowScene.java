package worldprobe;

import net.minecraft.Block;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityRenderer;
import net.minecraft.Minecraft;
import net.minecraft.ResourcePackRepositoryEntry;
import net.minecraft.WorldClient;

/** Client-only geometry in the benchmark's disposable world. Keep the camera fixed between captures. */
public final class ShadowScene {
    private static final String ROUTE = System.getProperty("probe.route", "");
    public static final boolean RAINYARD = "rainyard".equals(ROUTE);

    public static float rain(int frame) {
        return RAINYARD && ((frame >= 240 && frame < 490) || frame >= 550) ? 1f : 0f;
    }

    private static final boolean DYNAMIC = "actors".equals(ROUTE);
    private static DynamicScene actors;
    private static final boolean LOCAL = switch (ROUTE) {
        case "rainyard", "actors", "mine", "cabin", "window", "street", "gallery", "cornell", "alcove" -> true;
        default -> false;
    };
    private static final String MATERIAL_PACK = System.getProperty("probe.materialPack");
    private static ResourcePackRepositoryEntry[] originalPacks;
    private static final boolean LANDSCAPE = "landscape".equals(ROUTE);
    // A single player-relative route through an unmodified save. Dawn, midday, evening, sunset, night.
    private record Shot(long time, int height, int yaw, int pitch) {}
    private static final Shot[] LANDSCAPES = {
            new Shot(500, 9, -68, 2), new Shot(6000, 10, 12, 14),
            new Shot(9900, 9, 172, 12), new Shot(11750, 11, 83, 4),
            new Shot(18000, 6, -27, 6)
    };
    private static Shot shot;
    private static final boolean ALCOVE = "alcove".equals(ROUTE);
    private static final boolean GI = "gi".equals(ROUTE);
    private static final boolean GROVE = "grove".equals(ROUTE);
    private static final boolean LIGHT_SEQUENCE = (GROVE || LOCAL) && Boolean.getBoolean("probe.lightSequence");
    private static final boolean POOL = "pool".equals(ROUTE);
    private static final boolean WATER = "water".equals(ROUTE);
    private static final boolean TORCHES = "torches".equals(ROUTE);
    private static final boolean LIGHTING = TORCHES || "lighting".equals(ROUTE);
    public static final boolean ENABLED = LOCAL || LANDSCAPE || GI || GROVE || POOL || WATER || LIGHTING || "shadow".equals(ROUTE);
    private static int x, y, z;
    private static float lookYaw;
    private static int sequenceFrame;
    private static final boolean PAN = Boolean.getBoolean("probe.rtxMotion");
    private static int panFrame;

    public static void frame(WorldClient world, EntityLivingBase view, int frame) {
        panFrame = frame;
        if (LANDSCAPE) {
            shot = LANDSCAPES[frame < 240 ? 0 : frame < 330 ? 1 : frame < 420 ? 2 : frame < 490 ? 3 : frame < 550 ? 4 : 0];
            if (frame == 100) {
                x = (int) Math.floor(view.posX);
                y = (int) Math.floor(view.posY);
                z = (int) Math.floor(view.posZ);
                System.out.println("Landscape anchor " + x + " " + y + " " + z);
            }
            world.setTotalWorldTime(shot.time);
            return;
        }
        long time = 1500;
        if (frame >= 420 && frame < 490) time = 10500;
        if (frame >= 490 && frame < 550) time = 18000;
        if (LIGHTING) time = frame >= 330 && (TORCHES || frame < 550) ? 18000 : 1500;
        if (LOCAL) time = ROUTE.equals("window") ? 1500 : 18000;
        if (ALCOVE) time = 6000;
        if (ROUTE.equals("cornell")) time = frame >= 490 && frame < 550 ? 6000 : 3500;
        if (POOL && frame < 420) time = frame >= 240 && frame < 330 ? 6120 : 6000;
        if (POOL && frame >= 550) time = 6000;
        if (GROVE && (frame < 420 || frame >= 550)) time = frame >= 240 && frame < 330 ? 3520 : 3500;
        if (GROVE && LIGHT_SEQUENCE) time += GroveSequence.clockOffset(frame);
        world.setTotalWorldTime(time);
        if (frame == 100) {
            x = (int) Math.floor(view.posX);
            y = Math.min(235, (int) Math.floor(view.posY) + 24);
            z = (int) Math.floor(view.posZ);
            if (ALCOVE) y &= ~1; // The two-block lattice misses the gap at odd Y.
            for (int dx = -13; dx <= 13; dx++)
                for (int dz = 0; dz <= 18; dz++) {
                    var chunk = world.getChunkIfItExists((x + dx) >> 4, (z + dz) >> 4);
                    if (chunk == null || chunk.isEmpty() || !world.isAirBlock(x + dx, y, z + dz))
                        throw new AssertionError("Shadow fixture requires loaded open sky above the player");
                    world.setBlock(x + dx, y, z + dz, (GROVE ? Block.grass : Block.sandStone).blockID, 0, 2);
                }
            if (GROVE) grove(world);
            if (!GROVE && !LOCAL && !LIGHTING && !WATER && !GI && !POOL) pillar(world, 2, 9, 5, true);
        }
        if (GROVE) {
            if (LIGHT_SEQUENCE) sequenceFrame = frame;
            return;
        }
        if (POOL) {
            if (frame == 100) pool(world);
            return;
        }
        if (DYNAMIC) {
            if (frame == 100) {
                LocalLightingScene.frame(world,"actors",x,y,z,frame);
                actors = new DynamicScene(world,x,y,z);
            }
            return;
        }
        if (LOCAL) {
            if (LIGHT_SEQUENCE) {
                sequenceFrame = frame;
                lookYaw = LightSequence.yaw(frame);
            }
            if (MATERIAL_PACK != null && (frame == 240 || frame == 420)) {
                toggleMaterialPack(frame == 240);
            } else if (MATERIAL_PACK == null || frame == 100) {
                LocalLightingScene.frame(world, ROUTE, x, y, z, frame);
            }
            return;
        }
        if (GI) {
            if (frame == 100 || frame == 240 || frame == 330) {
                // A low wall shades the floor while sunlight still reaches the taller brick wall.
                for (int dz = 4; dz <= 15; dz++) {
                    if (frame == 100)
                        for (int dx = -4; dx <= 4; dx++)
                            world.setBlock(x + dx, y, z + dz, Block.stone.blockID, 0, 2);
                    for (int dy = 1; dy <= 4; dy++) {
                        int id = frame == 240 ? 0 : Block.brick.blockID;
                        world.setBlock(x - 3, y + dy, z + dz, id, 0, 2);
                        if (dy <= 2) world.setBlock(x + 3, y + dy, z + dz, id, 0, 2);
                    }
                }
            }
            if (frame == 490 || frame == 550)
                world.setBlock(x - 2, y + 1, z + 9, frame == 490 ? Block.torchWood.blockID : 0, 5, 2);
            return;
        }
        if (WATER) {
            if (frame == 100) {
                for (int dx = -12; dx <= 12; dx++)
                    for (int dz = 1; dz <= 17; dz++)
                        world.setBlock(x + dx, y + 1, z + dz, Block.waterStill.blockID, 0, 2);
                pillar(world, -5, 14, 6, true);
            }
            if (frame == 100 || frame == 240 || frame == 330)
                for (int dy = 1; dy <= 9; dy++)
                    for (int dx = 1; dx <= 3; dx++)
                        world.setBlock(x + dx, y + dy, z + 13, frame == 240
                                ? (dy == 1 ? Block.waterStill.blockID : 0) : Block.brick.blockID, 0, 2);
            return;
        }
        if (LIGHTING) {
            lighting(world, frame);
            return;
        }
        if (frame == 240) pillar(world, 2, 9, 5, false);
        if (frame == 330) pillar(world, 12, 5, 9, true);
        if (frame == 420) {
            pillar(world, 12, 5, 9, false);
            pillar(world, 2, 9, 5, true);
        }
        if (frame == 490) world.setBlock(x - 2, y + 1, z + 9, Block.torchWood.blockID, 5, 2);
        if (frame == 550) world.setBlock(x - 2, y + 1, z + 9, 0, 0, 2);
    }

    private static void lighting(WorldClient world, int frame) {
        if (TORCHES && frame == 550) {
            for (int dx : new int[]{-3, 3})
                for (int dz : new int[]{6, 12})
                    world.setBlock(x + dx, y + 1, z + dz, Block.torchWood.blockID, 5, 2);
            for (int i = 7; i <= 11; i++)
                world.setBlock(x, y + 1, z + i, Block.fence.blockID, 0, 2);
            return;
        }
        if (frame == 100 || frame == 240 || frame == 330 || frame == 550) {
            boolean day = frame != 330;
            int flip = frame == 240 ? 1 : 0;
            world.setBlock(x + 2, y + 2, z + 6, day ? Block.stoneSingleSlab.blockID : 0, flip * 8, 2);
            world.setBlock(x + 2, y + 2, z + 8, day ? Block.stairsCobblestone.blockID : 0, 2 + flip, 2);
            for (int i = 10; i < 13; i++)
                world.setBlock(x + 2, y + 2, z + i, day ? Block.fence.blockID : 0, 0, 2);
            world.setBlock(x + 2, y + 2, z + 14, day ? Block.leaves.blockID : 0, day ? 4 : 0, 2);
        }
        if (frame == 330 || frame == 420 || frame == 550)
            for (int i = 8; i <= 10; i++)
                world.setBlock(x, y + 1, z + i, frame == 330 ? Block.fence.blockID : 0, 0, 2);
        if (frame == 330 || frame == 490)
            world.setBlock(x + 2, y + 1, z + 9, frame == 330 ? Block.torchWood.blockID : 0, 5, 2);
    }

    // Same material under one, three and six layers of water. The submerged
    // brick stripes make distortion and shoreline bleeding easy to spot.
    private static void pool(WorldClient world) {
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = 1; dz <= 17; dz++) {
                boolean rim = Math.abs(dx) == 12 || dz == 1 || dz == 17;
                int depth = rim ? 0 : dx >= 4 ? 1 : dx >= -3 ? 3 : 6;
                for (int h = 0; h <= 6; h++) {
                    Block block = h > 6 - depth ? Block.waterStill
                            : rim ? Block.planks : dz % 4 == 0 ? Block.brick : Block.sandStone;
                    world.setBlock(x + dx, y + h, z + dz, block.blockID, 0, 2);
                }
            }
        for (int dx : new int[]{-7, 7})
            for (int h = 6; h <= 10; h++)
                world.setBlock(x + dx, y + h, z + 13, (h == 10 ? Block.glowStone : Block.wood).blockID, 0, 2);
    }

    private static void pillar(WorldClient world, int dx, int dz, int height, boolean build) {
        for (int h = 1; h <= height; h++)
            for (int i = 0; i < 2; i++)
                for (int j = 0; j < 2; j++)
                    world.setBlock(x + dx + i, y + h, z + dz + j, build ? Block.stone.blockID : 0, 0, 2);
    }

    // Keep geometry and light sources fixed through both resource reloads.
    private static void toggleMaterialPack(boolean enable) {
        var client = Minecraft.getMinecraft();
        var packs = client.getResourcePackRepository();
        if (enable) {
            java.util.List<?> selected = packs.getRepositoryEntries();
            originalPacks = selected.toArray(ResourcePackRepositoryEntry[]::new);
            var overlay = java.util.Arrays.copyOf(originalPacks, originalPacks.length + 1);
            for (Object value : packs.getRepositoryEntriesAll()) {
                var entry = (ResourcePackRepositoryEntry) value;
                if (MATERIAL_PACK.equals(entry.getResourcePackName())) overlay[originalPacks.length] = entry;
            }
            if (overlay[originalPacks.length] == null) throw new AssertionError("Missing material pack");
            packs.setRepositoryEntries(overlay);
        } else {
            packs.setRepositoryEntries(originalPacks);
            originalPacks = null;
        }
        client.refreshResources();
    }

    private static void grove(WorldClient world) {
        // Keep a clear strip through the foreground to see the shape of the canopy shadows.
        for (int dz = 2; dz <= 18; dz++)
            for (int dx = -12; dx <= 12; dx++) {
                int seed = Math.floorMod(dx * 71 + dz * 37 + dx * dz * 11, 101);
                if (Math.abs(dx - Math.round(1.3 * Math.sin(dz * .5))) <= (dz < 5 ? 1 : 0)) {
                    if (seed < 72) world.setBlock(x + dx, y, z + dz, Block.dirt.blockID, 0, 2);
                } else if (seed < 38) {
                    world.setBlock(x + dx, y + 1, z + dz, Block.tallGrass.blockID, seed < 8 ? 2 : 1, 2);
                }
            }
        int[][] trees = {{-3, 5, 5}, {4, 6, 6}, {-7, 9, 7}, {-1, 10, 6}, {7, 11, 5},
                         {3, 13, 5}, {-5, 15, 5}, {0, 16, 7}, {8, 16, 6}};
        for (int[] tree : trees) {
            int tx = x + tree[0], tz = z + tree[1], height = tree[2];
            for (int h = height - 1; h <= height + 2; h++) {
                int r = h == height + 2 ? 1 : 2;
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) > r + (h <= height ? 1 : 0)) continue;
                        if (world.isAirBlock(tx + dx, y + h, tz + dz))
                            world.setBlock(tx + dx, y + h, tz + dz, Block.leaves.blockID, 4, 2);
                    }
            }
            for (int h = 1; h <= height; h++)
                world.setBlock(tx, y + h, tz, Block.wood.blockID, 0, 2);
        }
    }

    public static void release() { actors = null; }

    public static boolean capture(int frame) {
        if (LIGHT_SEQUENCE) return GROVE && (frame == 200 || frame == 300 || frame == 413
                || frame == 465 || frame == 535);
        return frame == 200 || frame == 300 || frame == 390 || frame == 465 || frame == 535 || (TORCHES && frame == 590);
    }

    public static void render(EntityLivingBase view, EntityRenderer renderer) {
        double savedX = view.posX, prevX = view.prevPosX, lastX = view.lastTickPosX;
        double savedY = view.posY, prevY = view.prevPosY, lastY = view.lastTickPosY;
        double savedZ = view.posZ, prevZ = view.prevPosZ, lastZ = view.lastTickPosZ;
        float yaw = view.rotationYaw, prevYaw = view.prevRotationYaw;
        float pitch = view.rotationPitch, prevPitch = view.prevRotationPitch;
        try {
            view.posX = view.prevPosX = view.lastTickPosX = x + .5;
            view.posY = view.prevPosY = view.lastTickPosY = y + (WATER ? 3 : GI ? 4 : 6);
            view.posZ = view.prevPosZ = view.lastTickPosZ = z + .5;
            view.rotationYaw = view.prevRotationYaw = 0;
            view.rotationPitch = view.prevRotationPitch = WATER ? 10 : GI ? 18 : 25;
            if (GROVE) {
                view.posY = view.prevPosY = view.lastTickPosY = y + 2.8;
                view.rotationPitch = view.prevRotationPitch = 5;
                if (LIGHT_SEQUENCE) view.rotationYaw = view.prevRotationYaw = GroveSequence.yaw(sequenceFrame);
            }
            if (POOL) {
                view.posY = view.prevPosY = view.lastTickPosY = y + 11;
                view.rotationPitch = view.prevRotationPitch = 33;
            }
            if (LOCAL) {
                view.posY = view.prevPosY = view.lastTickPosY = y + (ALCOVE ? 1.55 : 3.2);
                view.posZ = view.prevPosZ = view.lastTickPosZ = z + 2.5;
                view.rotationPitch = view.prevRotationPitch = ALCOVE ? 1 : 10;
                if (LIGHT_SEQUENCE) view.rotationYaw = view.prevRotationYaw = lookYaw;
            }
            if (LANDSCAPE) {
                view.posY = view.prevPosY = view.lastTickPosY = y + shot.height;
                view.rotationYaw = view.prevRotationYaw = shot.yaw;
                view.rotationPitch = view.prevRotationPitch = shot.pitch;
            }
            // Identical poses for raw, filtered and high-sample reference captures.
            if (PAN) {
                float angle = (float)(5.0 * Math.sin(panFrame * .043));
                view.rotationYaw = view.prevRotationYaw = view.rotationYaw + angle;
            }
            if (DYNAMIC) actors.render(renderer,panFrame);
            else renderer.updateCameraAndRender(0); // Hold the sun angle fixed across runs.
            if (LIGHT_SEQUENCE) {
                if (GROVE) GroveSequence.capture(sequenceFrame);
                else LightSequence.capture(sequenceFrame);
            }
        } finally {
            view.posX = savedX; view.prevPosX = prevX; view.lastTickPosX = lastX;
            view.posY = savedY; view.prevPosY = prevY; view.lastTickPosY = lastY;
            view.posZ = savedZ; view.prevPosZ = prevZ; view.lastTickPosZ = lastZ;
            view.rotationYaw = yaw; view.prevRotationYaw = prevYaw;
            view.rotationPitch = pitch; view.prevRotationPitch = prevPitch;
        }
    }
}
