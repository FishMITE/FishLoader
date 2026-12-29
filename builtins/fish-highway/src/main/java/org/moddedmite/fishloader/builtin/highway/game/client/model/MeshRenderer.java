package org.moddedmite.fishloader.builtin.highway.game.client.model;

import org.moddedmite.fishloader.builtin.highway.game.block.state.BlockOverrides;
import java.util.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.client.event.ModelEvent;

public final class MeshRenderer {
    private static final int[][] DELTA = {{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};

    /** null leaves native rendering in charge. false means all the model's faces were culled. */
    public static Boolean draw(Block block, IBlockAccess view, int x, int y, int z, int metadata, float brightness, Icon override) {
        boolean item = view == null;
        if (!IClientBlockExtensions.registered(block) && !ClientModels.hasGeometry(block) && (item || !BlockOverrides.of(block).appearance())) return null;
        var pos = new BlockPos(x,y,z);
        var state = item ? new BlockState(block, metadata & 15) : org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement.renderState(block, view,x,y,z);
        if (state.block() != block) return null;
        if (!item && BlockOverrides.of(block).appearance()) state = state.getAppearance(view,pos,null,null,null);
        if (state.isAir()) return false;
        var data = item ? ModelData.EMPTY : state.getModelData(view,pos);
        if (!item) state = ((IBlockExtension)state.block()).getModelState(state, data, null);
        if (state.isAir()) return false;
        var baked = ClientModels.baked(state.block(),state.getStateIndex(),item);
        if (baked == null) return null;
        var geometry=IClientBlockExtensions.of(state).getGeometry(state,view,pos,data,item,baked.geometry());
        if (geometry==null) return null;
        var quads = ClientModels.quads(geometry,state,data,item,x,y,z);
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
                else if (quad.shade()) light *= .6F*nx*nx + (ny < 0 ? .5F : 1F)*ny*ny + .8F*nz*nz;
                int color = quad.tint() < 0 || override != null ? -1 : quad.tint() < colors.size()
                        ? colors.get(quad.tint()) : item ? block.getRenderColor(metadata) : block.colorMultiplier(view,x,y,z);
                var mat=override==null?quad.material():ModelEvent.RenderMaterial.DEFAULT;
                boolean transparent=mat.translucent(block.getRenderBlockPass());
                var face=new TerrainFaces.Face(color,mat,transparent);
                face.points=new TerrainFaces.Point[4];
                boolean smooth=!item && mat.ambientOcclusion() && Minecraft.isAmbientOcclusionEnabled();
                int base=item?0:block.getMixedBrightnessForBlock(view,bx,by,bz);
                for (int i=0;i<4;i++) {
                    var v=vertices.get(i);
                    double px=x+v.x()/16d,py=y+v.y()/16d,pz=z+v.z()/16d;
                    int packed=smooth?sample(view,px+nx*.501,py+ny*.501,pz+nz*.501):base;
                    float ao=smooth?(packed>>>24)/255f:1;
                    int lamp=Math.max(Math.max(packed&255,base&255),mat.emission()*16);
                    float shade=light*ao+(1-light*ao)*mat.emission()/15f;
                    face.points[i]=new TerrainFaces.Point(px,py,pz,icon.getInterpolatedU(v.u()),icon.getInterpolatedV(v.v()),
                            (packed&0xff0000)|lamp,shade);
                }
                if (!item && override==null && TerrainFaces.BUILD.isBound()
                        && (transparent || mat.layer()!=ModelEvent.RenderLayer.DEFAULT))
                    TerrainFaces.BUILD.get().add(face);
                else {
                    double offset=item?.5:0;
                    face.emit(offset,offset,offset,item);
                }
                drawn = true;
            }
        } finally {
            if (item) tess.draw();
        }
        return drawn;
    }

    // Interpolate at block centers along all three axes, including sloping faces.
    private static int sample(IBlockAccess view,double x,double y,double z) {
        int a=(int)Math.floor(x-.5), b=(int)Math.floor(y-.5), c=(int)Math.floor(z-.5);
        x-=a+.5; y-=b+.5; z-=c+.5;
        double sky=0,lamp=0,ao=0;
        for (int i=0;i<8;i++) {
            int u=i&1,v=(i>>1)&1,w=i>>2;
            double weight=(u==0?1-x:x)*(v==0?1-y:y)*(w==0?1-z:z);
            if (weight<1e-6) continue;
            int light=view.getLightBrightnessForSkyBlocks(a+u,b+v,c+w,0);
            sky+=weight*((light>>>16)&255);
            lamp+=weight*(light&255);
            ao+=weight*(view.isBlockStandardFormOpaqueCube(a+u,b+v,c+w)?51:255);
        }
        return ((int)Math.round(ao)<<24)|((int)Math.round(sky)<<16)|(int)Math.round(lamp);
    }
}
