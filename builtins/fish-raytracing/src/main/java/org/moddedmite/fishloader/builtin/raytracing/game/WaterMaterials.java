package org.moddedmite.fishloader.builtin.raytracing.game;

import net.minecraft.Block;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePackRepositoryEntry;
import net.minecraft.Vec3;
import org.moddedmite.fishloader.builtin.raytracing.scene.MaterialMaps;
import org.moddedmite.fishloader.builtin.raytracing.scene.VoxelShape;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;

/** Stable IDs in voxel pages. Atlas coordinates refresh independently on texture reload. */
final class WaterMaterials {
    private static final Block[] BLOCKS = {
            Block.waterStill, Block.stone, Block.cobblestone, Block.dirt, Block.grass,
            Block.sand, Block.sandStone, Block.wood, Block.planks, Block.brick,
            Block.stoneBrick, Block.cobblestoneMossy, Block.gravel, Block.oreCoal, Block.glowStone,
            null, // slot 15 is the sky and wave clock
            Block.blockIron, Block.blockGold, Block.blockCopper, Block.blockSilver, Block.blockMithril,
            Block.blockAdamantium, Block.blockAncientMetal, Block.obsidian, Block.blockDiamond, Block.blockEmerald,
            Block.blockNetherQuartz, Block.blockSnow, Block.blockLapis, Block.blockClay, Block.pumpkinLantern
    };
    private final int[] codes = new int[Block.blocksList.length];
    private final int count = RayTracingSession.CINEMATIC
            && !"false".equalsIgnoreCase(System.getProperty("fish.rt.materials")) ? BLOCKS.length : 15;
    private final float[] palette = new float[RayTracingSession.RTX ? 148 : RayTracingSession.CINEMATIC ? 144 : 64];

    final int[] maps;

    WaterMaterials() {
        for (int i = 1; i < count; i++) if (BLOCKS[i] != null) codes[BLOCKS[i].blockID] = VoxelShape.CUBE + i;
        maps = count > 15 && !"false".equalsIgnoreCase(System.getProperty("fish.rt.materialMaps")) ? loadMaps() : null;
    }

    private int[] loadMaps() {
        boolean pbr = RayTracingSession.RTX && !"false".equalsIgnoreCase(System.getProperty("fish.rtx.pbr"));
        var maps = new MaterialMaps(pbr, Integer.getInteger("fish.rtx.materialResolution",64));
        int speculars = 0, emissives = 0;
        int normals = 0, surfaces = 0, derived = 0;
        for (int i = 1; i < count; i++) {
            if (BLOCKS[i] == null) continue;
            var icon = BLOCKS[i].getIcon(2, 0);
            if (icon == null) continue;
            var name = new ResourceLocation(icon.getIconName(), false);
            var normal = sprite(name, "_n");
            var orm = sprite(name, "_orm");
            var color = normal == null && i != 14 && i != 30 ? sprite(name, "") : null;
            if (normal != null) normals++;
            if (orm != null) surfaces++;
            if (color != null) derived++;
            if (pbr) {
                var specular = orm == null ? sprite(name, "_s") : null;
                var emissive = sprite(name, "_e");
                if (specular != null) speculars++;
                if (emissive != null) emissives++;
                maps.addPbr(i, color, normal, orm, specular, emissive);
            } else maps.add(i, color, normal, orm);
        }
        System.out.println("FishLoader material maps normal=" + normals + " orm=" + surfaces + " derived=" + derived
                + (pbr ? " specular=" + speculars + " emissive=" + emissives + " resolution=" + maps.resolution() : ""));
        return normals + surfaces + derived + speculars + emissives == 0 ? null : maps.words();
    }

    // R196 discards optional packs when rebuilding its resource manager.
    // Consult selected entries only for the auxiliary maps. Derive normals
    // from the base texture actually used by the game's atlas.
    private static InputStream open(ResourceLocation file, boolean auxiliary) throws IOException {
        var client = Minecraft.getMinecraft();
        if (auxiliary) {
            var entries = client.getResourcePackRepository().getRepositoryEntries();
            for (int i = entries.size() - 1; i >= 0; i--) {
                var pack = ((ResourcePackRepositoryEntry) entries.get(i)).getResourcePack();
                if (pack != null && pack.resourceExists(file)) return pack.getInputStream(file);
            }
        }
        return client.getResourceManager().getResource(file).getInputStream();
    }

    private static BufferedImage sprite(ResourceLocation name, String suffix) {
        var file = new ResourceLocation(name.getResourceDomain(),
                "textures/blocks/" + name.getResourcePath() + suffix + ".png", false);
        try (var stream = open(file, !suffix.isEmpty())) {
            return MaterialMaps.read(stream);
        } catch (FileNotFoundException missing) {
            return null;
        } catch (IOException | RuntimeException failure) {
            System.err.println("FishLoader skipped material sprite " + file + " (" + failure.getMessage() + ")");
            return null;
        }
    }

    int cube(int id) { return codes[id]; }

    float[] update(Vec3 sky) {
        for (int i = 0; i < count; i++) {
            if (BLOCKS[i] == null) continue;
            var icon = BLOCKS[i].getIcon(i == 0 ? 1 : 2, 0);
            palette[4 * i] = icon == null ? 0 : icon.getMinU();
            palette[4 * i + 1] = icon == null ? 0 : icon.getMinV();
            palette[4 * i + 2] = icon == null ? 0 : icon.getMaxU();
            palette[4 * i + 3] = icon == null ? 0 : icon.getMaxV();
        }
        if (RayTracingSession.CINEMATIC) {
            // Dead shrub, grass and fern. Resolve from the live atlas on pack changes.
            for (int meta = 0; meta < 3; meta++) {
                var icon = Block.tallGrass.getIcon(0, meta);
                int offset = 128 + meta * 4;
                palette[offset] = icon == null ? 0 : icon.getMinU();
                palette[offset + 1] = icon == null ? 0 : icon.getMinV();
                palette[offset + 2] = icon == null ? 0 : icon.getMaxU();
                palette[offset + 3] = icon == null ? 0 : icon.getMaxV();
            }
        }
        // The RTX-only suffix is passed separately from the shared grid ABI.
        if (RayTracingSession.RTX) {
            var glass = Block.glass.getIcon(2, 0);
            palette[144] = glass == null ? 0 : glass.getMinU();
            palette[145] = glass == null ? 0 : glass.getMinV();
            palette[146] = glass == null ? 0 : glass.getMaxU();
            palette[147] = glass == null ? 0 : glass.getMaxV();
        }
        palette[60] = (float) sky.xCoord;
        palette[61] = (float) sky.yCoord;
        palette[62] = (float) sky.zCoord;
        return palette;
    }
}
