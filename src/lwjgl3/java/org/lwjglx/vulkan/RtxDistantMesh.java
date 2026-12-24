package org.lwjglx.vulkan;

import java.util.Arrays;
import java.util.HashMap;

/** Collapse horizontal runs of identical unit faces. Retain the original sprite
 * rectangle and repeat it per world cell in the shader. Never merge AO gradients,
 * cut planes, rotated non-cube geometry or the translucent pass. */
record RtxDistantMesh(float[] positions, int[] attributes) {
    private record Face(int x, int y, int z, int normal, int tint, int u0, int v0, int u1, int v1, int u2, int v2,
                        int u3, int v3) {
        Face shift(int axis, int delta) {
            return new Face(x+(axis==0 ? delta : 0), y, z+(axis==2 ? delta : 0),
                    normal,tint,u0,v0,u1,v1,u2,v2,u3,v3);
        }
    }

    private Face face(int f) {
        int row = f*20, p = f*18, normal = attributes[row];
        if ((normal >>> 25) == 0 || attributes[row+10] != normal) return null;
        int tint = attributes[row+3];
        for (int k=6; k<=9; k+=3) if (attributes[row+k] != tint) return null;
        if (attributes[row+16] != tint || (tint >>> 24) != 255) return null;
        int fixed = (normal & 255) != 0 ? 0 : (normal & 65280) != 0 ? 1 : 2;
        int[] origin = new int[3];
        for (int j=0; j<3; j++) {
            float a=positions[p+j], b=positions[p+3+j], c=positions[p+6+j], d=positions[p+12+j];
            if (a!=(int)a || b!=(int)b || c!=(int)c || d!=(int)d || a+c!=b+d) return null;
            float extent = Math.max(Math.abs(a-b),Math.abs(a-d));
            if (extent != (j==fixed ? 0 : 1) || (a!=b && a!=d)) return null;
            origin[j] = (int)Math.min(a,c);
        }
        return new Face(origin[0],origin[1],origin[2],normal,tint,attributes[row+1],attributes[row+2],
                attributes[row+4],attributes[row+5],attributes[row+7],attributes[row+8],attributes[row+14],attributes[row+15]);
    }

    RtxDistantMesh simplify() {
        int count = attributes.length/20;
        if (count < 2 || (attributes[0]&0x01000000)!=0) return this;
        var faces = new Face[count];
        var lookup = new HashMap<Face,Integer>();
        for (int i=0;i<count;i++) {
            Face face = face(i);
            if (face!=null && lookup.putIfAbsent(face,i)==null) faces[i] = face;
        }
        int[] lengths = new int[count];
        Arrays.fill(lengths,1);
        int remaining = count;
        for (int i=0;i<count;i++) {
            Face face = faces[i];
            if (face == null) continue;
            int axis = (face.normal & 255)==0 ? 0 : 2;
            if (lookup.containsKey(face.shift(axis,-1))) continue;
            for (int n=1;n<16;n++) {
                Integer next = lookup.get(face.shift(axis,n));
                if (next == null) break;
                lengths[next] = 0;
                lengths[i]++;
                remaining--;
            }
        }
        if (remaining*10 > count*9) return this;
        var xyz = new float[remaining*18];
        var table = new int[remaining*20];
        int out = 0;
        for (int i=0;i<count;i++) {
            if (lengths[i]==0) continue;
            System.arraycopy(positions,i*18,xyz,out*18,18);
            System.arraycopy(attributes,i*20,table,out*20,20);
            if (lengths[i]>1) {
                Face face = faces[i];
                int axis = (face.normal & 255)==0 ? 0 : 2;
                int low = axis==0 ? face.x : face.z;
                for (int k=out*18+axis;k<out*18+18;k+=3)
                    if (xyz[k]>low) xyz[k] += lengths[i]-1;
                table[out*20] |= Integer.MIN_VALUE;
                table[out*20+10] |= Integer.MIN_VALUE;
            }
            out++;
        }
        return new RtxDistantMesh(xyz,table);
    }
}
