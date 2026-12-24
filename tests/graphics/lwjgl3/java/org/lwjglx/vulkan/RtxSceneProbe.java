package org.lwjglx.vulkan;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/** Exercise the CPU/GLSL material ABI without a GPU or a live world. */
public final class RtxSceneProbe {
    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    // Validate the emitted SPIR-V, since a GLSL offset on a comma-separated
    // declaration applies to every member even when shaderc accepts the overlap.
    private static void verifyFrameInput() throws java.io.IOException {
        try (var in = RtxSceneProbe.class.getResourceAsStream("rtx-sdk.comp.spv")) {
            check(in != null, "SDK shader missing");
            var words = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            int[] expected = {176,240,304,368,432,496,560,624,688};
            var structs = new java.util.HashMap<Integer,java.util.Map<Integer,Integer>>();
            for (int i=5; i<words.limit();) {
                int op = words.get(i), length = op >>> 16;
                check(length > 0, "SPIR-V instruction length");
                if ((op & 65535)==72 && words.get(i+3)==35)
                    structs.computeIfAbsent(words.get(i+1), k -> new java.util.HashMap<>())
                            .put(words.get(i+2),words.get(i+4));
                i += length;
            }
            check(structs.values().stream().anyMatch(fields -> fields.size()==expected.length
                    && java.util.stream.IntStream.range(0,expected.length).allMatch(i ->
                        fields.getOrDefault(i,-1)==expected[i])), "FrameInput matrix and jitter offsets");
        }
    }

    private static void verifyBindings(String file, int actors) throws java.io.IOException {
        try (var in = RtxSceneProbe.class.getResourceAsStream(file)) {
            check(in != null, file + " missing");
            var words = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            var set = new java.util.HashSet<Integer>();
            var bindings = new java.util.HashMap<Integer,Integer>();
            for (int i=5; i<words.limit();) {
                int op = words.get(i), length = op >>> 16;
                check(length > 0 && length <= words.limit()-i, "malformed SPIR-V");
                if ((op & 65535) == 71 && length >= 4) {
                    int target = words.get(i+1), decoration = words.get(i+2), value = words.get(i+3);
                    if (decoration == 34 && value == 3) set.add(target);
                    if (decoration == 33) bindings.put(target,value);
                }
                i += length;
            }
            var seen = new java.util.HashSet<Integer>();
            for (int id : set) check(bindings.containsKey(id) && seen.add(bindings.get(id)), file + " duplicate binding");
            check(seen.containsAll(List.of(4,5)),file + " receiver history");
            check(seen.contains(19)==(actors==16),file + " SDK-only specular input");
            check(seen.containsAll(List.of(actors,actors+1,actors+2)), file + " actor and reservoir bindings");
        }
    }

    private static void verifyWeather() {
        int wet = 65536, transmission = 131072, fog = 262144;
        int all = wet | transmission | fog | 14;
        check(RtxPathTracer.sceneOptions(all,false,true,1) == all, "glass without water");
        check(RtxPathTracer.sceneOptions(all,false,false,0) == (transmission | 14), "dry and unlit");
        check(RtxPathTracer.sceneOptions(all & ~2,false,true,.4f) == (wet | fog | 12), "opaque world");
        check(RtxPathTracer.sceneOptions(all & ~2,true,true,1) == (all & ~2), "water without glass");
        for (int bit : new int[]{4,8}) {
            check((RtxPathTracer.sceneOptions(all & ~bit,true,true,1) & fog) == 0, "fog parent switch");
        }
        check(RtxPathTracer.sceneOptions(65535,true,true,1) == 65535, "preserve A/B switches");
    }

    private static void verifyStreaming(byte[] quad) {
        var scene = new RtxScene();
        try {
            var a = ByteBuffer.wrap(quad.clone()).order(ByteOrder.nativeOrder());
            for (int i=0; i<a.capacity(); i+=VertexArrays.STRIDE) a.putFloat(i+8,0).putInt(i+20,-1);
            var b = ByteBuffer.wrap(a.array().clone()).order(ByteOrder.nativeOrder());
            for (int i=0; i<b.capacity(); i+=VertexArrays.STRIDE) b.putFloat(i,b.getFloat(i)+1);
            var wall = List.of(a.array(),b.array());
            scene.enqueue(2,0,0,0,wall,false);
            scene.enqueue(1,-96,0,0,wall,false);
            scene.enqueue(3,176,0,0,wall,false);
            scene.enqueue(4,160,0,0,wall,true);
            scene.enqueue(5,128,0,0,wall,false);
            scene.remove(5);
            scene.enqueue(3,112,0,0,wall,false);
            scene.poll(0,0,0,true);
            var all = scene.snapshot(0,0,0);
            check(scene.pending()==0 && all.instances().size()==4 && all.instances().get(2).x()==112,
                    "cancelled and recycled lists");
            if (!scene.streaming()) return;
            var budget = new RtxSceneBudget(1,1,1L<<20,96);
            var first = budget.select(all,v->false,1000,false);
            check(first.instances().size()==3 && budget.queued()==1,"near and translucent exempt");
            check(first.tables().get(0).length==40 && first.tables().get(1).length==40,"full priority geometry");
            check(first.instances().getLast().x()==-96 && first.instances().getLast().xyz()[3]==2 &&
                    first.tables().getLast().length==20 && first.tables().getLast()[0]<0,"merged repeated sprite");
            var next = budget.select(all,v->v==first.instances().getLast().xyz(),1000,false);
            check(next.instances().size()==4 && !budget.partial() && next.words()==124,"incremental admission");
            check(next == budget.select(all,v->true,1000,false),"stable snapshot identity");
            var tiny = new RtxSceneBudget(1,1,1,96);
            check(tiny.select(all,v->false,1000,true).instances().size()==2 && tiny.trimmed()==2,"soft limit");
            b = ByteBuffer.wrap(b.array().clone()).order(ByteOrder.nativeOrder());
            b.putInt(20,0xff00ff00);
            scene.enqueue(1,-96,0,0,List.of(a.array(),b.array().clone()),false);
            scene.poll(0,0,0,true);
            check(scene.snapshot(0,0,0).coarse().getFirst().attributes().length==40,"do not merge AO gradient");
            scene.enqueue(1,160,0,0,wall,false);
            scene.clear();
            scene.poll(0,0,0,true);
            check(scene.snapshot(0,0,0).instances().isEmpty(),"old world cannot republish");
        } finally {
            scene.close();
        }
    }

    private static void verifyDynamic(byte[] quad) {
        var motion = new RtxDynamicScene.Batch();
        var now = new org.joml.Matrix4f().translation(3,4,5);
        var before = new org.joml.Matrix4f().translation(2,4,5);
        var identity = new org.joml.Matrix4f();
        var color = new org.joml.Vector4f(1);
        int mode = org.lwjgl.opengl.GL11.GL_QUADS;
        check(motion.append(quad,mode,now,before,identity,color,7,16,.5f),"animated quad");
        check(motion.count == 2 && motion.xyz[0] == 3 && motion.xyz[2] == 5.5f,"affine translation");
        check(motion.rows[0] == 0x107f0000 && motion.rows[20] == motion.rows[0],"world model normals and material");
        check(motion.rows[10] == 0x80000007 && Float.intBitsToFloat(motion.rows[11]) == 2,"skin and prior pose");
        var list = new java.util.ArrayList<org.lwjglx.graphics.TerrainLightingScope.Instance>();
        motion.instance(list,RtxDynamicScene.WORLD);
        motion.instance(list,RtxDynamicScene.HAND);
        check(list.getFirst().xyz() == list.getLast().xyz() && list.getFirst().xyz().length == 18,"unchanged BLAS");
        check(list.getFirst().mask() == 2 && list.getLast().mask() == 4,"world and hand visibility");
        check(!motion.append(new byte[5],mode,now,before,identity,color,0,0,0) && motion.count == 2,"bad stride");
        check(RtxDynamicScene.origin(-.5) == -16 && RtxDynamicScene.origin(16) == 16,"section rebasing");
        var old = ByteBuffer.wrap(quad.clone()).order(ByteOrder.nativeOrder()).putFloat(0,.25f);
        check(motion.append(quad,mode,now,before,identity,color,7,16,.5f,old.array())
                && Float.intBitsToFloat(motion.rows[51])==2.25f,"deforming mesh preceding vertex");
        check(motion.append(quad,mode,now,before,identity,color,7,16,.5f,null)
                && motion.rows[80]<0,"unmatched motion must reject history");
        var skin = new RtxDynamicScene.Skin(2,2);
        var pixels = java.nio.IntBuffer.wrap(new int[]{0,0x337799ff,0xff556677});
        pixels.position(1);
        skin.upload(1,0,1,2,pixels);
        check(skin.pixels[1] == 0x337799ff && skin.pixels[3] == 0xff556677 && pixels.position() == 1,"BGRA subregions");
        var grid = new TerrainLightingData(true);
        var view = new org.joml.Matrix4f().rotateY(.7f);
        grid.begin(view,-.25,64,16);
        grid.clip.set(view);
        var pose = RtxDynamicScene.transform(grid,new org.joml.Matrix4f(view).translate(1,2,3),identity,false);
        check(pose.equals(new org.joml.Matrix4f().translation(16.75f,2,3),1e-4f),"remove view before rebasing");
        var actors = new RtxDynamicScene();
        actors.scope(7,1,0);
        actors.scope(7,3,0);
        actors.scope(0,0,0);
        check(actors.capturing(),"nested shadow scope restores parent");
        for (int i=0; i<20; i++) actors.light(grid,0,65,17,1,1,false);
        var bytes = ByteBuffer.allocate(actors.bytes()).order(ByteOrder.nativeOrder());
        actors.lens(.75f,.125f,8);
        new RtxDynamicScene.Upload().write(actors,bytes,3,true,(a,b)->{});
        check(bytes.getInt(0)==3 && bytes.getInt(8)==148 && RtxDynamicScene.REPROJECTION==132 && bytes.getInt(12)==16,"dynamic ABI and light cap");
        check(bytes.getFloat(16)==16 && bytes.getFloat(20)==1 && bytes.getFloat(24)==1,"local light coordinates");
        check(bytes.getFloat(40)==.75f && Float.float16ToFloat((short)bytes.getInt(44))==.125f
                && Float.float16ToFloat((short)(bytes.getInt(44)>>>16))==8,"clock and lens beside first light");
        actors.finish();
        check(!actors.capturing() && actors.flags()==0,"no stale lights or poses");
    }

    public static void main(String[] args) throws java.io.IOException {
        verifyFrameInput();
        verifyWeather();
        verifyBindings("rtx.comp.spv",6);
        verifyBindings("rtx-sdk.comp.spv",16);
        var lut = ByteBuffer.allocate(17*17*17*16).order(ByteOrder.nativeOrder());
        RtxPost.bake(lut);
        check(lut.remaining() == lut.capacity(), "LUT extent");
        for (int i=0; i<lut.capacity(); i+=4) {
            float c = lut.getFloat(i);
            check(c >= 0 && c <= 1, "linear LUT gamut");
        }
        for (int i=0;i<3;i++) {
            check(lut.getFloat(i*4) == 0 && lut.getFloat(lut.capacity()-16+i*4) == 1, "LUT endpoints");
            check(lut.getFloat(16*(8*289+8*17+8)+i*4) == .5f, "neutral gray");
        }
        check(lut.getFloat(16*16)==1 && lut.getFloat(16*16+8)<.1f, "red-fastest LUT ordering");
        check(RtxPost.stops("NaN")==0 && RtxPost.stops("8")==5 && RtxPost.stops("-0.5")==-.5f, "exposure");
        var jitter = new java.util.HashSet<Float>();
        for (int i=1;i<=32;i++) {
            float dx = RtxReconstruction.halton(i,2), dy = RtxReconstruction.halton(i,3);
            check(Math.abs(dx)<.5f && Math.abs(dy)<.5f && jitter.add(dx), "DLSS sample sequence");
        }
        var scene = new RtxScene();
        var batch = ByteBuffer.allocate(4 * VertexArrays.STRIDE).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? 1 : 0, y = i >= 2 ? 1 : 0;
            batch.putFloat(x).putFloat(y).putFloat(.5f).putFloat(x).putFloat(y)
                    .putInt(0xff000000 | i).putLong(0);
        }
        verifyDynamic(batch.array());
        verifyStreaming(batch.array());
        var basis = new int[10];
        float[] triangle = {0,0,0, 1,0,0, 0,1,0};
        check(RtxScene.spriteAxes(triangle,0,basis,0)==0, "degenerate UVs");
        basis[4] = Float.floatToRawIntBits(-1);
        basis[8] = Float.floatToRawIntBits(1);
        check(RtxScene.spriteAxes(triangle,0,basis,0)==(4 | (5<<3)), "mirrored UVs");
        basis[4] = basis[8] = 0;
        basis[5] = basis[7] = Float.floatToRawIntBits(1);
        check(RtxScene.spriteAxes(triangle,0,basis,0)==(2 | (4<<3)), "rotated UVs");
        int opaqueNormal = 0x7f0000 | ((1 | (5<<3)) << 25);
        var quads = List.of(batch.array());
        scene.publish(3, -48, 64, 16, quads);
        scene.publish(1, -64, 80, 16, quads);
        var shot = scene.snapshot(-64, 64, 16);
        check(shot.instances().size() == 2 && shot.words() == 42, "section count");
        var first = shot.instances().getFirst();
        check(first.x() == 0 && first.y() == 16 && first.z() == 0, "origin and order");
        var table = ByteBuffer.allocate(168).order(ByteOrder.nativeOrder());
        var arena = new RtxScene.Arena();
        arena.update(shot, table, true, (offset, length) -> {});
        check(table.getInt(0) == 2 && table.getInt(4) == 22, "instance offsets");
        for (int i = 0; i < 6; i++) {
            int vertex = new int[]{0, 1, 2, 2, 3, 0}[i];
            int row = 2 + i / 3 * 10;
            check(table.getInt(4 * row) == opaqueNormal, "normal and sprite axes");
            int word = row + 1 + (i % 3) * 3;
            check(table.getInt(4 * (word + 2)) == (0xff000000 | vertex), "color");
            check(table.getFloat(4 * word) == first.xyz()[3*i]
                    && table.getFloat(4 * (word + 1)) == first.xyz()[3*i+1], "UV/position");
        }
        batch.putInt(28, 123);
        scene.publish(1, -64, 80, 16, quads);
        check(shot == scene.snapshot(-64, 64, 16), "lightmap-only rebuild");
        batch.putInt(20, -1);
        scene.publish(1, -64, 80, 16, quads);
        var tint = scene.snapshot(-64, 64, 16);
        check(tint != shot && tint.instances().getFirst().xyz() == first.xyz(), "tint change retains BLAS");
        int[] bytes = {0};
        arena.update(tint, table, false, (offset, length) -> bytes[0] += length);
        check(bytes[0] == 168 && table.getInt(20) == -1, "compact on overflow");
        var roomy = ByteBuffer.allocate(8192).order(ByteOrder.nativeOrder());
        arena.update(shot, roomy, true, (offset, length) -> {});
        bytes[0] = 0;
        arena.update(tint, roomy, false, (offset, length) -> bytes[0] += length);
        check(bytes[0] == 88 && roomy.getInt((roomy.getInt(0) + 3) * 4) == -1, "only upload changed table");
        check(tint != scene.snapshot(-48, 64, 16), "camera rebasing");
        scene.publish(1, -64, 80, 16, List.of());
        var opaque = scene.snapshot(0, 0, 0);
        scene.publish(4, -48, 64, 16, quads, true);
        var both = scene.snapshot(0, 0, 0);
        check(both.instances().size() == 2 && both.words() == 42, "two render passes");
        check(both.tables().get(0)[0] == opaqueNormal && both.tables().get(1)[0] == 0x017f0000
                && both.tables().get(1)[10] == 0x017f0000, "transmission bit on both triangles");
        scene.remove(4);
        check(scene.snapshot(0, 0, 0).instances().equals(opaque.instances()), "retire translucent pass");
        scene.remove(3);
        check(scene.snapshot(0, 0, 0).instances().isEmpty(), "empty scene");
    }
}
