package net.neoforged.neoforge.client.event;

import net.minecraft.*;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.common.extensions.IBlockEntityExtension;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static org.lwjgl.opengl.GL11.*;

public abstract class RenderEvent extends Event {
    public enum Stage { WORLD, SKY, CLOUDS, OPAQUE, ENTITIES, ENTITY, PLAYER, BLOCK_ENTITY,
        TRANSLUCENT, HIGHLIGHT, WEATHER, HAND, FOG }

    /** Entity coordinates are relative to the render origin. Other stages use the current GL transform. */
    public record Context(Stage stage,Object subject,double x,double y,double z,float yaw,float partialTick) {
        public World world() { return Minecraft.getMinecraft().theWorld; }
        public EntityLivingBase camera() { return Minecraft.getMinecraft().renderViewEntity; }
        public TextureManager textures() { return Minecraft.getMinecraft().getTextureManager(); }
        public ModelData modelData() {
            return subject instanceof TileEntity tile ? ((IBlockEntityExtension)tile).getModelData() : ModelData.EMPTY;
        }
        public int light() {
            if (subject instanceof TileEntity tile)
                return tile.getWorldObj().getLightBrightnessForSkyBlocks(tile.xCoord,tile.yCoord,tile.zCoord,0);
            return subject instanceof Entity e ? e.getBrightnessForRender(partialTick) : camera().getBrightnessForRender(partialTick);
        }
    }
    public final Context context;
    private RenderEvent(Context context) { this.context=context; }
    public static final class Pre extends RenderEvent implements ICancellableEvent {
        public Pre(Context context) { super(context); }
    }
    public static final class Post extends RenderEvent {
        public Post(Context context) { super(context); }
    }
    public static final class Camera extends Event {
        public final float partialTick;
        public float yaw,pitch,roll;
        public Camera(float tick) { partialTick=tick; }
    }
    public static final class Fov extends Event {
        public final float partialTick;
        public final boolean world;
        public float degrees;
        public Fov(float tick,boolean world,float degrees) { partialTick=tick; this.world=world; this.degrees=degrees; }
    }
    public static final class FogColor extends Event {
        public final float partialTick;
        public float red,green,blue;
        public FogColor(float tick,float r,float g,float b) { partialTick=tick; red=r; green=g; blue=b; }
    }

    public static void isolated(Runnable action) {
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glMatrixMode(GL_MODELVIEW);
        glPushMatrix();
        try { action.run(); }
        finally {
            glMatrixMode(GL_MODELVIEW);
            glPopMatrix();
            glPopAttrib();
        }
    }
    public static boolean begin(Context context) {
        var pre=new Pre(context);
        if (context.stage()==Stage.FOG) EVENT_BUS.post(pre);
        else isolated(()->EVENT_BUS.post(pre));
        return !pre.isCanceled();
    }
    public static void end(Context context) {
        if (context.stage()==Stage.FOG) EVENT_BUS.post(new Post(context));
        else isolated(()->EVENT_BUS.post(new Post(context)));
    }
    public static void render(Context context,Runnable action) {
        if (!begin(context)) return;
        action.run();
        end(context);
    }
    public static void render(Stage stage,Object subject,float tick,Runnable action) {
        render(new Context(stage,subject,0,0,0,0,tick),action);
    }
}
