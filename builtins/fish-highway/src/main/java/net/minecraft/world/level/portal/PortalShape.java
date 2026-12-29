package net.minecraft.world.level.portal;

import net.minecraft.EnumFace;
import net.minecraft.core.BlockPos;

/** Validated interior of an R196 portal, extending east or south from its lower corner. */
public record PortalShape(BlockPos bottomLeft, EnumFace rightDir, int width, int height) {}
