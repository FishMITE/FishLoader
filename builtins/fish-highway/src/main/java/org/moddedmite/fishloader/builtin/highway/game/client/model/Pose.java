package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import com.google.gson.*;
import net.neoforged.neoforge.client.event.ModelEvent.*;

record Pose(float[] shift, float[] rotation, float[] scale, float[] origin) {
    private static float[] vector(JsonObject json,String key,float fallback) {
        if (!json.has(key)) return new float[]{fallback,fallback,fallback};
        var v=json.get(key);
        if (v.isJsonPrimitive() && key.equals("scale")) return new float[]{v.getAsFloat(),v.getAsFloat(),v.getAsFloat()};
        return Meshes.vector(v.getAsJsonArray(),3);
    }

    static Pose parse(JsonObject json,boolean root) {
        var shift=vector(json,"translation",0);
        var angles=vector(json,"rotation",0);
        var scale=vector(json,"scale",1);
        var origin=new float[]{8,8,8};
        if (root && json.has("origin")) {
            if (json.get("origin").isJsonArray()) origin=vector(json,"origin",0);
            else if (json.get("origin").getAsString().equals("corner")) origin=new float[3];
        }
        for (int i=0;i<3;i++) {
            if (!Float.isFinite(shift[i]+angles[i]+scale[i]+origin[i])) throw new IllegalArgumentException("Invalid transform");
            if (root) shift[i]*=16;
            else {
                shift[i]=Math.clamp(shift[i],-80f,80f);
                scale[i]=Math.clamp(scale[i],-4f,4f);
            }
        }
        return new Pose(shift,angles,scale,origin);
    }

    private Vertex transform(Vertex v) {
        float[] p={v.x(),v.y(),v.z()};
        for (int i=0;i<3;i++) p[i]=(p[i]-origin[i])*scale[i];
        for (int i=2;i>=0;i--) {
            int a=(i+1)%3,b=(i+2)%3;
            double angle=Math.toRadians(rotation[i]), cos=Math.cos(angle), sin=Math.sin(angle);
            float u=p[a], w=p[b];
            p[a]=(float)(cos*u-sin*w);
            p[b]=(float)(sin*u+cos*w);
        }
        for (int i=0;i<3;i++) p[i]+=origin[i]+shift[i];
        return new Vertex(p[0],p[1],p[2],v.u(),v.v());
    }

    Model apply(Model model) {
        var mesh=Meshes.geometry(model);
        return new Model(model.textures(),Meshes.map(mesh,q->{
            var vs=q.vertices().stream().map(this::transform).toList();
            if (scale[0]*scale[1]*scale[2]<0) vs=vs.reversed();
            return new Quad(q.texture(),q.cullFace()<0 ? -1 : Meshes.normal(vs),q.tint(),q.shade(),vs,q.material());
        }));
    }
}
