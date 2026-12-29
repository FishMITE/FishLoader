package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import net.neoforged.neoforge.client.event.ModelEvent.*;
import net.minecraft.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import static org.lwjgl.opengl.GL11.*;

/** Only inventory models requiring a selector, pose or custom geometry bypass the vanilla sprite pass. */
public final class ItemMeshes {
    public static final ScopedValue<Float> TICK=ScopedValue.newInstance();
    private static boolean handles(ItemStack stack,String display) {
        return stack!=null && (ClientModels.plan(stack)!=null ||
                IClientItemExtensions.of(stack).getCustomRenderer(stack,display)!=null);
    }

    public static final ScopedValue<Boolean> FIRST_PERSON = ScopedValue.newInstance();
    private static final ResourceLocation GLINT = new ResourceLocation("minecraft","textures/misc/enchanted_item_glint.png",false);

    public static boolean gui(ItemStack stack,int x,int y,float z) {
        if (!handles(stack,"gui")) return false;
        glPushMatrix();
        try {
            glTranslatef(x+8,y+8,z+50);
            glScalef(16,-16,16);
            draw(stack,Minecraft.getMinecraft().thePlayer,"gui");
        } finally { glPopMatrix(); }
        return true;
    }

    public static boolean ground(EntityItem entity,double x,double y,double z,float partial) {
        var stack=entity.getEntityItem();
        if (!handles(stack,RenderItem.renderInFrame?"fixed":"ground")) return false;
        var ext=IClientItemExtensions.of(stack);
        boolean frame=RenderItem.renderInFrame;
        float time=entity.age+partial;
        float bob=frame || !ext.shouldBobAsEntity(stack)?0:(float)Math.sin(time/10+entity.hoverStart)*.1f+.1f;
        glPushMatrix();
        try {
            glTranslated(x,y+bob,z);
            if (!frame) {
                glRotatef((time/20+entity.hoverStart)*57.29578f,0,1,0);
                glScalef(.5f,.5f,.5f);
            }
            int n=stack.stackSize;
            int copies=frame || !ext.shouldSpreadAsEntity(stack)?1:n>40?5:n>20?4:n>5?3:n>1?2:1;
            var random=new Random(187);
            for (int i=0;i<copies;i++) {
                glPushMatrix();
                try {
                    if (i>0) glTranslatef((random.nextFloat()-.5f)*.4f,(random.nextFloat()-.5f)*.4f,(random.nextFloat()-.5f)*.4f);
                    draw(stack,null,frame?"fixed":"ground");
                } finally { glPopMatrix(); }
            }
        } finally { glPopMatrix(); }
        return true;
    }

    public static boolean head(ModelBiped model,EntityLivingBase holder,ItemStack stack) {
        if (!handles(stack,"head")) return false;
        glPushMatrix();
        try {
            model.bipedHead.postRender(.0625f);
            glTranslatef(0,-.25f,0);
            glScalef(.625f,-.625f,-.625f);
            draw(stack,holder,"head");
        } finally { glPopMatrix(); }
        return true;
    }

    public static boolean held(EntityLivingBase holder,ItemStack stack,int pass) {
        if (!handles(stack,FIRST_PERSON.orElse(false)?"firstperson_righthand":"thirdperson_righthand")) return false;
        if (pass==0) draw(stack,holder,FIRST_PERSON.orElse(false)?"firstperson_righthand":"thirdperson_righthand");
        return true;
    }

    private static void draw(ItemStack stack,EntityLivingBase holder,String display) {
        var custom=IClientItemExtensions.of(stack).getCustomRenderer(stack,display);
        if (custom!=null) {
            var context=new IClientItemExtensions.RenderContext(stack,holder,display,TICK.orElse(0f));
            net.neoforged.neoforge.client.event.RenderEvent.isolated(()->custom.render(context));
            return;
        }
        var parts=ClientModels.plan(stack).select(new ItemContext(stack,holder,display));
        if (parts.isEmpty()) return;
        var manager=Minecraft.getMinecraft().getTextureManager();
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        try {
            glEnable(GL_NORMALIZE);
            glDisable(GL_CULL_FACE);
            manager.bindTexture(manager.getResourceLocation(stack.getItemSpriteNumber()));
            for (var part:parts) {
                glPushMatrix();
                try {
                    var pose=part.display().get(display);
                    if (pose!=null) {
                        var t=pose.shift(); var r=pose.rotation(); var s=pose.scale();
                        glTranslatef(t[0]/16,t[1]/16,t[2]/16);
                        glRotatef(r[0],1,0,0);
                        glRotatef(r[1],0,1,0);
                        glRotatef(r[2],0,0,1);
                        glScalef(s[0],s[1],s[2]);
                    }
                    var mesh=part.geometry();
                    var state=stack.getItem() instanceof ItemBlock b ? new BlockState(Block.blocksList[b.getBlockID()],stack.getItemSubtype()&15) : BlockState.AIR;
                    var quads=mesh==null?null:mesh.quads(state,ModelData.EMPTY,true);
                    emit(stack,part.icons(),quads,false);
                    if (!display.equals("gui") && stack.hasEffect()) {
                        glPushAttrib(GL_ALL_ATTRIB_BITS);
                        try {
                            manager.bindTexture(GLINT);
                            glDepthFunc(GL_EQUAL);
                            glDepthMask(false);
                            glDisable(GL_LIGHTING);
                            glEnable(GL_BLEND);
                            glBlendFunc(GL_SRC_COLOR,GL_ONE);
                            glMatrixMode(GL_TEXTURE);
                            glPushMatrix();
                            try {
                                glScalef(4,4,1);
                                glTranslatef((Minecraft.getSystemTime()%3000)/3000f,0,0);
                                glRotatef(-50,0,0,1);
                                glMatrixMode(GL_MODELVIEW);
                                emit(stack,part.icons(),quads,true);
                            } finally {
                                glMatrixMode(GL_TEXTURE);
                                glPopMatrix();
                                glMatrixMode(GL_MODELVIEW);
                            }
                        } finally { glPopAttrib(); }
                    }
                } finally { glPopMatrix(); }
            }
        } finally { glPopAttrib(); }
    }

    private static void emit(ItemStack stack,List<Icon> icons,List<Quad> quads,boolean glint) {
        var tess=Tessellator.instance;
        if (quads==null) {
            glPushMatrix();
            try {
                glTranslatef(-.5f,-.5f,.03125f);
                for (int i=0;i<icons.size();i++) {
                    var icon=icons.get(i);
                    color(stack,i,glint);
                    ItemRenderer.renderItemIn2D(tess,glint?1:icon.getMaxU(),glint?0:icon.getMinV(),
                            glint?0:icon.getMinU(),glint?1:icon.getMaxV(),icon.getIconWidth(),icon.getIconHeight(),.0625f);
                    glTranslatef(0,0,.0005f);
                }
            } finally { glPopMatrix(); }
            return;
        }
        var solid=new ArrayList<Quad>();
        var glass=new ArrayList<Quad>();
        for (var face:quads) (face.material().translucent(0)?glass:solid).add(face);
        if (glass.size()>1) {
            var matrix=java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
            glGetFloat(GL_MODELVIEW_MATRIX,matrix);
            glass.sort(Comparator.comparingDouble(q->{
                double z=0;
                for (var v:q.vertices()) z+=matrix.get(2)*v.x()+matrix.get(6)*v.y()+matrix.get(10)*v.z();
                return z;
            }));
        }
        solid.addAll(glass);
        for (int start=0;start<solid.size();) {
            var first=solid.get(start);
            var material=first.material();
            int end=start+1;
            while (end<solid.size() && first.shade()==solid.get(end).shade()
                    && material.equals(solid.get(end).material())) end++;
            glPushAttrib(GL_ALL_ATTRIB_BITS);
            try {
                if (!glint && material.translucent(0)) {
                    glEnable(GL_BLEND);
                    glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
                    glAlphaFunc(GL_GREATER,0);
                } else if (!glint && material.layer()==RenderLayer.SOLID) glDisable(GL_ALPHA_TEST);
                else if (!glint && material.layer()!=RenderLayer.DEFAULT) {
                    glEnable(GL_ALPHA_TEST);
                    glAlphaFunc(GL_GREATER,.5f);
                }
                if (!glint && (!first.shade() || material.emission()==15)) glDisable(GL_LIGHTING);
                if (!glint && material.emission()>0) {
                    float light=material.emission()*16;
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,light,light);
                }
                tess.startDrawingQuads();
                try {
                    for (int i=start;i<end;i++) emitQuad(stack,icons,solid.get(i),glint);
                } finally { tess.draw(); }
            } finally {
                if (!glint && material.emission()>0) OpenGlHelper.restorePreviousLightmapTextureCoords();
                glPopAttrib();
            }
            start=end;
        }
    }

    private static void emitQuad(ItemStack stack,List<Icon> icons,Quad q,boolean glint) {
        var tess=Tessellator.instance;
        var icon=icons.get(q.texture());
        var vs=q.vertices();
        var a=vs.get(0); var b=vs.get(1); var c=vs.get(2);
        float x=b.x()-a.x(), y=b.y()-a.y(), z=b.z()-a.z();
        float u=c.x()-a.x(), v=c.y()-a.y(), w=c.z()-a.z();
        float nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
        float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
        if (length==0) return;
        int rgb=rgb(stack,q.tint(),glint);
        tess.setColorRGBA_F(((rgb>>16)&255)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f,q.material().alpha());
        tess.setNormal(nx/length,ny/length,nz/length);
        for (var p:vs) tess.addVertexWithUV(p.x()/16-.5,p.y()/16-.5,p.z()/16-.5,
                glint?p.u()/16:icon.getInterpolatedU(p.u()),glint?p.v()/16:icon.getInterpolatedV(p.v()));
    }

    private static int rgb(ItemStack stack,int tint,boolean glint) {
        if (glint) return 0x613099;
        if (tint < 0) return -1;
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA);
        return data != null && tint < data.colors().size() ? data.colors().get(tint)
                : stack.getItem().getColorFromItemStack(stack, tint);
    }

    private static void color(ItemStack stack,int tint,boolean glint) {
        int rgb=rgb(stack,tint,glint);
        glColor4f(((rgb>>16)&255)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f,1);
    }
}
