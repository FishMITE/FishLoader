package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.client.event.ModelEvent.*;
import static org.lwjgl.opengl.GL11.*;

/** Rebuilt with the owning display list. Positions stay in world coordinates until submission. */
public final class TerrainFaces {
    public static final ScopedValue<List<Face>> BUILD = ScopedValue.newInstance();
    public interface Visibility { boolean highway$occlusion(); }
    private static final class Batch extends ArrayList<Face> { int pass=-1; }
    private static final java.nio.FloatBuffer matrix=java.nio.ByteBuffer.allocateDirect(64)
            .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
    public static void pass(int pass) {
        if (BUILD.isBound()) ((Batch)BUILD.get()).pass=pass;
    }

    // R196 stores eight words per vertex. Preserve packed color, UVs, normals and light verbatim.
    public static boolean capture(Tessellator t) {
        if (!BUILD.isBound() || ((Batch)BUILD.get()).pass!=1 || t!=Tessellator.instance ||
                !t.isDrawing || t.drawMode!=GL_QUADS || !t.hasTexture || t.vertexCount<=0 ||
                t.vertexCount%4!=0 || t.rawBufferIndex!=t.vertexCount*8) return false;
        var faces=BUILD.get();
        int[] words=Arrays.copyOf(t.rawBuffer,t.rawBufferIndex);
        int flags=1 | (t.hasColor?2:0) | (t.hasBrightness?4:0) | (t.hasNormals?8:0);
        for (int i=0;i<words.length;i+=32) {
            var face=new Face(-1,RenderMaterial.DEFAULT,true);
            face.raw=words;
            face.offset=i;
            face.flags=flags;
            face.ox=-t.xOffset;
            face.oy=-t.yOffset;
            face.oz=-t.zOffset;
            faces.add(face);
        }
        return true;
    }

    private static final Map<WorldRenderer,List<Face>> chunks = new WeakHashMap<>();
    public static void discard(WorldRenderer owner) { chunks.remove(owner); }
    public static void clear() { chunks.clear(); }
    public static void reload() {
        for (var owner:chunks.keySet()) owner.markDirty();
        clear();
    }
    public static void compile(WorldRenderer owner,Runnable build) {
        if (!owner.needsUpdate) { build.run(); return; }
        var faces = new Batch();
        ScopedValue.where(BUILD,faces).run(build);
        for (int i=0;i<faces.size();i++) faces.get(i).index(owner.chunkIndex,i);
        if (faces.isEmpty()) discard(owner);
        else chunks.put(owner,faces);
    }

    record Point(double x,double y,double z,double u,double v,int light,float shade) {}
    public static final class Face {
        Point[] points;
        final int color;
        final RenderMaterial material;
        final boolean transparent;
        int[] raw;
        int offset, flags, chunk, order;
        double ox,oy,oz,cx,cy,cz,distance;
        Face(int color,RenderMaterial material,boolean transparent) {
            this.color=color; this.material=material; this.transparent=transparent;
        }
        void index(int chunk,int order) {
            this.chunk=chunk;
            this.order=order;
            cx=ox; cy=oy; cz=oz;
            if (raw==null) {
                for (var p:points) { cx+=p.x/4; cy+=p.y/4; cz+=p.z/4; }
            } else for (int i=offset;i<offset+32;i+=8) {
                cx+=Float.intBitsToFloat(raw[i])*.25;
                cy+=Float.intBitsToFloat(raw[i+1])*.25;
                cz+=Float.intBitsToFloat(raw[i+2])*.25;
            }
        }
        void measure(double x,double y,double z) {
            distance=matrix.get(2)*(cx-x)+matrix.get(6)*(cy-y)+matrix.get(10)*(cz-z)+matrix.get(14);
        }

        void submit(Tessellator t,double x,double y,double z) {
            if (raw==null) { emit(x,y,z,false); return; }
            if (t.rawBufferIndex+32>t.rawBuffer.length) { t.draw(); t.startDrawingQuads(); }
            t.hasTexture=true;
            t.hasColor=(flags&2)!=0;
            t.hasBrightness=(flags&4)!=0;
            t.hasNormals=(flags&8)!=0;
            for (int i=offset;i<offset+32;i+=8) {
                int j=t.rawBufferIndex;
                t.rawBuffer[j]=Float.floatToRawIntBits((float)(Float.intBitsToFloat(raw[i])+ox-x));
                t.rawBuffer[j+1]=Float.floatToRawIntBits((float)(Float.intBitsToFloat(raw[i+1])+oy-y));
                t.rawBuffer[j+2]=Float.floatToRawIntBits((float)(Float.intBitsToFloat(raw[i+2])+oz-z));
                System.arraycopy(raw,i+3,t.rawBuffer,j+3,5);
                t.rawBufferIndex+=8;
            }
            t.vertexCount+=4;
            t.addedVertices+=4;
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
        if (transparent) {
            matrix.clear();
            glGetFloat(GL_MODELVIEW_MATRIX,matrix);
        }
        boolean occlusion=((Visibility)(Object)mc.renderGlobal).highway$occlusion();
        var batches=new EnumMap<RenderLayer,List<Face>>(RenderLayer.class);
        chunks.forEach((owner,faces)->{
            if (!owner.isInFrustum || occlusion && !owner.isVisible || owner.worldObj!=mc.theWorld) return;
            for (var face:faces) if (face.transparent==transparent) {
                if (transparent) face.measure(x,y,z);
                batches.computeIfAbsent(transparent?RenderLayer.TRANSLUCENT:face.material.layer(),k->new ArrayList<>()).add(face);
            }
        });
        if (batches.isEmpty()) return;
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        try {
            mc.entityRenderer.enableLightmap(tick);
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
                if (transparent) entry.getValue().sort(Comparator.comparingDouble((Face f)->f.distance)
                        .thenComparingInt(f->f.chunk).thenComparingInt(f->f.order));
                else if (entry.getKey()==RenderLayer.SOLID) glDisable(GL_ALPHA_TEST);
                else { glEnable(GL_ALPHA_TEST); glAlphaFunc(GL_GREATER,.5f); }
                int filter=glGetTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER);
                boolean nearest=entry.getKey()==RenderLayer.CUTOUT;
                if (nearest) glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                try {
                    var t=Tessellator.instance;
                    int flags=-1;
                    try {
                        for (var face:entry.getValue()) {
                            if (flags!=face.flags) {
                                if (flags!=-1) t.draw();
                                flags=face.flags;
                                if (flags==0) glEnable(GL_CULL_FACE);
                                else glDisable(GL_CULL_FACE);
                                t.startDrawingQuads();
                            }
                            face.submit(t,x,y,z);
                        }
                    } finally { if (t.isDrawing) t.draw(); }
                } finally { if (nearest) glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,filter); }
            }
        } finally {
            try { mc.entityRenderer.disableLightmap(tick); }
            finally { glPopAttrib(); }
        }
    }
}
