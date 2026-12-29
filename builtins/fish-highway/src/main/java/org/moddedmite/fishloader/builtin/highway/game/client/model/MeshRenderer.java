package org.moddedmite.fishloader.builtin.highway.game.client.model;

import org.moddedmite.fishloader.builtin.highway.game.block.state.BlockOverrides;
import java.util.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import net.neoforged.neoforge.model.data.ModelData;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public final class MeshRenderer {
    private static final int[][] DELTA = {{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};

    /** null leaves native rendering in charge. false means all the model's faces were culled. */
    public static Boolean draw(Block block, IBlockAccess view, int x, int y, int z, int metadata, float brightness, Icon override) {
        boolean item = view == null;
        if (!ClientModels.hasGeometry(block) && (item || !BlockOverrides.of(block).appearance())) return null;
        var pos = new BlockPos(x,y,z);
        var state = item ? new BlockState(block, metadata & 15) : org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement.renderState(block, view,x,y,z);
        if (state.block() != block) return null;
        if (!item && BlockOverrides.of(block).appearance()) state = state.getAppearance(view,pos,null,null,null);
        if (state.isAir()) return false;
        var data = item ? ModelData.EMPTY : state.getModelData(view,pos);
        if (!item) state = ((IBlockExtension)state.block()).getModelState(state, data, null);
        if (state.isAir()) return false;
        var baked = ClientModels.baked(state.block(),state.getStateIndex(),item);
        if (baked == null || baked.geometry() == null) return null;
        var quads = baked.geometry().quads(state,data,item);
        var colors = new ArrayList<Integer>();
        if (!item) IClientBlockExtensions.of(state).collectDynamicTintValues(state,view,pos,colors);
        var tess = Tessellator.instance;
        boolean drawn = false;
        if (item) tess.startDrawingQuads();
        try {
            for (var quad : quads) {
                int bx = x, by = y, bz = z;
                if (!item && quad.cullFace() >= 0) {
                    int[] d = DELTA[quad.cullFace()];
                    bx += d[0];
                    by += d[1];
                    bz += d[2];
                    if (!block.shouldSideBeRendered(view,bx,by,bz,quad.cullFace())) continue;
                }
                var icon = override == null ? baked.sprites().get(quad.texture()) : override;
                var vertices = quad.vertices();
                var a = vertices.get(0);
                var b = vertices.get(1);
                var c = vertices.get(2);
                float ux = b.x()-a.x(), uy = b.y()-a.y(), uz = b.z()-a.z();
                float vx = c.x()-a.x(), vy = c.y()-a.y(), vz = c.z()-a.z();
                float nx = uy*vz-uz*vy, ny = uz*vx-ux*vz, nz = ux*vy-uy*vx;
                float length = (float)Math.sqrt(nx*nx+ny*ny+nz*nz);
                if (length == 0) continue;
                nx /= length;
                ny /= length;
                nz /= length;
                float light = brightness;
                if (item) tess.setNormal(nx,ny,nz);
                else {
                    tess.setBrightness(block.getMixedBrightnessForBlock(view,bx,by,bz));
                    if (quad.shade()) light *= .6F*nx*nx + (ny < 0 ? .5F : 1F)*ny*ny + .8F*nz*nz;
                }
                int color = quad.tint() < 0 || override != null ? -1 : quad.tint() < colors.size()
                        ? colors.get(quad.tint()) : item ? block.getRenderColor(metadata) : block.colorMultiplier(view,x,y,z);
                tess.setColorOpaque_F(((color>>16)&255)*light/255, ((color>>8)&255)*light/255, (color&255)*light/255);
                float offset = item ? -.5F : 0;
                for (var v : vertices) tess.addVertexWithUV(x+offset+v.x()/16, y+offset+v.y()/16, z+offset+v.z()/16,
                        icon.getInterpolatedU(v.u()), icon.getInterpolatedV(v.v()));
                drawn = true;
            }
        } finally {
            if (item) tess.draw();
        }
        return drawn;
    }
}
