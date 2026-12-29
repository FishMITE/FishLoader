package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.client.event.ModelEvent.*;
import static org.lwjgl.opengl.GL11.*;

/** Rebuilt with the owning display list. Positions stay in world coordinates until submission. */
public final class TerrainFaces {
    public static final ScopedValue<List<Face>> BUILD = ScopedValue.newInstance();
    private static final Map<WorldRenderer,List<Face>> chunks = new WeakHashMap<>();
    public static void discard(WorldRenderer owner) { chunks.remove(owner); }
    public static void clear() { chunks.clear(); }
    public static void reload() {
        for (var owner:chunks.keySet()) owner.markDirty();
        clear();
    }
    public static void compile(WorldRenderer owner,Runnable build) {
        if (!owner.needsUpdate) { build.run(); return; }
        var faces = new ArrayList<Face>();
        ScopedValue.where(BUILD,faces).run(build);
        if (faces.isEmpty()) discard(owner);
        else chunks.put(owner,faces);
    }

    record Point(double x,double y,double z,double u,double v,int light,float shade) {}
    public static final class Face {
        final Point[] points=new Point[4];
        final int color;
        final RenderMaterial material;
        final boolean transparent;
        double distance;
        Face(int color,RenderMaterial material,boolean transparent) {
            this.color=color; this.material=material; this.transparent=transparent;
        }
        void measure(double x,double y,double z) {
            for (var p:points) { x-=p.x/4; y-=p.y/4; z-=p.z/4; }
            distance=x*x+y*y+z*z;
        }
        void emit(double x,double y,double z,boolean item) {
            var t=Tessellator.instance;
            for (int i=0;i<(material.doubleSided()?8:4);i++) {
                var p=points[i<4?i:7-i];
                if (!item) t.setBrightness(p.light);
                float f=p.shade/255;
                t.setColorRGBA_F(((color>>16)&255)*f,((color>>8)&255)*f,(color&255)*f,material.alpha());
                t.addVertexWithUV(p.x-x,p.y-y,p.z-z,p.u,p.v);
            }
        }
    }

    public static void draw(float tick,boolean transparent) {
        var mc=Minecraft.getMinecraft();
        var eye=mc.renderViewEntity;
        if (eye==null || chunks.isEmpty()) return;
        double x=eye.lastTickPosX+(eye.posX-eye.lastTickPosX)*tick;
        double y=eye.lastTickPosY+(eye.posY-eye.lastTickPosY)*tick;
        double z=eye.lastTickPosZ+(eye.posZ-eye.lastTickPosZ)*tick;
        var batches=new EnumMap<RenderLayer,List<Face>>(RenderLayer.class);
        chunks.forEach((owner,faces)->{
            if (!owner.isInFrustum || owner.worldObj!=mc.theWorld) return;
            for (var face:faces) if (face.transparent==transparent) {
                if (transparent) face.measure(x+ActiveRenderInfo.objectX,y+ActiveRenderInfo.objectY,z+ActiveRenderInfo.objectZ);
                batches.computeIfAbsent(transparent?RenderLayer.TRANSLUCENT:face.material.layer(),k->new ArrayList<>()).add(face);
            }
        });
        if (batches.isEmpty()) return;
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        mc.entityRenderer.enableLightmap(tick);
        try {
            mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            glEnable(GL_CULL_FACE);
            glShadeModel(GL_SMOOTH);
            if (transparent) {
                glEnable(GL_BLEND);
                glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
                glDepthMask(false);
                glAlphaFunc(GL_GREATER,0);
            }
            for (var entry:batches.entrySet()) {
                if (transparent) entry.getValue().sort(Comparator.comparingDouble((Face f)->f.distance).reversed());
                else if (entry.getKey()==RenderLayer.SOLID) glDisable(GL_ALPHA_TEST);
                else { glEnable(GL_ALPHA_TEST); glAlphaFunc(GL_GREATER,.5f); }
                int filter=glGetTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER);
                boolean nearest=entry.getKey()==RenderLayer.CUTOUT;
                if (nearest) glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                try {
                    Tessellator.instance.startDrawingQuads();
                    try { for (var face:entry.getValue()) face.emit(x,y,z,false); }
                    finally { Tessellator.instance.draw(); }
                } finally { if (nearest) glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,filter); }
            }
        } finally {
            mc.entityRenderer.disableLightmap(tick);
            glPopAttrib();
        }
    }
}
