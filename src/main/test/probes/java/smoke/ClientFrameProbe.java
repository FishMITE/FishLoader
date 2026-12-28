package smoke;

import java.awt.image.BufferedImage;
import java.nio.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.*;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.*;
import static org.lwjgl.util.glu.GLU.gluPerspective;

/** Draw identical stone formations at the two limits through R196's compiled terrain lists. */
final class ClientFrameProbe {
    static int sky(int id) { return id==2 ? 0x77b9df : 0x433752; }
    static int fog(int id) { return id==2 ? 0xc6e4ec : 0xd38465; }

    static void verify(RenderGlobal render,WorldClient world,WorldgenLayout.Entry entry,WorldgenChunkData.Cache cache)
            throws Exception {
        var range = entry.layout().physical();
        int id = world.getDimensionId();
        var sky = world.getSkyColor(null,0);
        var fog = world.getFogColor(0,null);
        if (rgb(sky)!=sky(id) || rgb(fog)!=fog(id)) throw new AssertionError("Environment projection "+id);
        int middle = id==2 ? -8 : 120;
        var columns = new ArrayList<Chunk>();
        for (int cx=-10;cx<=-6;cx++) for (int cz=13;cz<=16;cz++) {
            var chunk = new Chunk(world,cx,cz);
            var biome = entry.biomes().firstKey();
            Arrays.fill(ExtendedChunk.of(chunk).biomes,biome);
            Arrays.fill(chunk.getBiomeArray(),entry.biomes().get(biome).byteValue());
            for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
                int height = terrain(cx*16+x+120,cz*16+z-240);
                int surface = range.endY()-16+height;
                chunk.heightMap[z*16+x] = chunk.precipitationHeightMap[z*16+x] = surface;
                for (int base : new int[]{range.minY(),middle,range.endY()-16}) {
                    for (int y=base;y<base+height;y++)
                        chunk.storageArrays[range.sectionIndex(y)].setExtBlockID(x,y&15,z,Block.stone.blockID);
                }
            }
            var bytes = WorldgenChunkData.encode(chunk,entry);
            var snapshot = WorldgenChunkData.decode(world,cx,cz,entry,bytes);
            cache.highway$publish(cx,cz,snapshot);
            // An earlier boundary test already published one of these columns.
            columns.add(Objects.requireNonNull(cache.highway$current(cx,cz)));
        }
        int texture = glGenTextures();
        try {
            glEnable(GL_TEXTURE_2D);
            glBindTexture(GL_TEXTURE_2D,texture);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            var pixels = buffer(16*16).asIntBuffer();
            var random = new Random(196);
            while (pixels.hasRemaining()) pixels.put(0xffb9a58a+random.nextInt(30)*0x010101);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,16,16,0,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,pixels.flip());
            var bottom = draw(render,columns,range.minY(),sky,fog,id);
            for (int base : new int[]{middle,range.endY()-16}) {
                var frame = draw(render,columns,base,sky,fog,id);
                int changed=0;
                for (int i=0;i<frame.length;i++) if (distance(frame[i],bottom[i])>8) changed++;
                System.out.println("Vertical translation to "+base+" changed "+changed+" pixels");
                if (changed>frame.length/100) throw new AssertionError("Vertical translation changed "+changed+" pixels");
            }
        } finally {
            glDisable(GL_FOG);
            glDeleteTextures(texture);
        }
    }

    private static int terrain(int x,int z) {
        double river = Math.abs(x-5*Math.sin(z*.19));
        double rock = 4+2*Math.sin(x*.29+z*.08)+2*Math.cos(z*.37)+Math.sin(x*.74+z*.42);
        double ridge = Math.max(0,6-.13*Math.abs(x)+.3*(-z-8));
        if (river<3) return 1;
        return Math.clamp((int)(rock+ridge*Math.min(1,(river-3)/10)),2,16);
    }

    private static int[] draw(RenderGlobal render,List<Chunk> columns,int base,Vec3 sky,Vec3 fog,int id)
            throws Exception {
        int w=Display.getFramebufferWidth(), h=Display.getFramebufferHeight();
        glViewport(0,0,w,h);
        glClearColor((float)sky.xCoord,(float)sky.yCoord,(float)sky.zCoord,1);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_FOG);
        glFogi(GL_FOG_MODE,GL_LINEAR);
        glFogf(GL_FOG_START,8);
        glFogf(GL_FOG_END,58);
        var color = buffer(4).asFloatBuffer();
        glFog(GL_FOG_COLOR,color.put((float)fog.xCoord).put((float)fog.yCoord).put((float)fog.zCoord).put(1).flip());
        glMatrixMode(GL_PROJECTION);
        glLoadIdentity();
        gluPerspective(58,(float)w/h,.1f,100);
        glMatrixMode(GL_MODELVIEW);
        glLoadIdentity();
        glRotatef(14,1,0,0);
        var camera = new Frustrum();
        double eyeY=base+12.5;
        int visible=0;
        for (var chunk : columns) for (int sy=base>>4;sy<=(base+15)>>4;sy++) {
            var mesh = render.getWorldRendererFor(chunk.xPosition*16,sy*16,chunk.zPosition*16);
            if (mesh==null) throw new AssertionError("Outside grid "+chunk.xPosition+","+chunk.zPosition);
            mesh.updateRenderer();
            camera.setPosition(-120,eyeY+512,267);
            mesh.updateInFrustum(camera);
            if (mesh.isInFrustum || mesh.getGLCallListForPass(0)!=-1) throw new AssertionError("Unculled distant mesh");
            camera.setPosition(-120,eyeY,267);
            mesh.updateInFrustum(camera);
            int list = mesh.getGLCallListForPass(0);
            if (list==-1) continue;
            visible++;
            glPushMatrix();
            glTranslated(mesh.posXMinus+120,mesh.posYMinus-eyeY,mesh.posZMinus-267);
            glCallList(list);
            glPopMatrix();
        }
        if (visible==0) throw new AssertionError("All terrain clipped");
        var pixels = buffer(w*h).asIntBuffer();
        glReadPixels(0,0,w,h,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,pixels);
        Display.update();
        int[] data = new int[w*h];
        for (int y=0;y<h;y++) pixels.get((h-1-y)*w,data,y*w,w);
        var image = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,w,h,data,0,w);
        var path = Path.of(System.getProperty("fish.renderer"),"world-"+id+"-y"+base+".png");
        Files.createDirectories(path.getParent());
        ImageIO.write(image,"png",path.toFile());
        long background = Arrays.stream(data).filter(c -> distance(c,sky(id))<=3).count();
        long mist = Arrays.stream(data).filter(c -> distance(c,fog(id))<20).count();
        System.out.println(path+" visible="+visible+" sky="+background+"/"+data.length+" fog="+mist);
        if (mist<data.length/250) throw new AssertionError("Missing distant fog");
        if (background<data.length/10 || background>data.length*9/10) throw new AssertionError("Invalid terrain frame");
        return data;
    }

    private static ByteBuffer buffer(int words) {
        return ByteBuffer.allocateDirect(words*4).order(ByteOrder.nativeOrder());
    }

    private static int rgb(Vec3 color) {
        return (int)Math.round(color.xCoord*255)<<16 | (int)Math.round(color.yCoord*255)<<8 | (int)Math.round(color.zCoord*255);
    }

    private static int distance(int a,int b) {
        return Math.abs((a&255)-(b&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a>>16&255)-(b>>16&255));
    }
}
