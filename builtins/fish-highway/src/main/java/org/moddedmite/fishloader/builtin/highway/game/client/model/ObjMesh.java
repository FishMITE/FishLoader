package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import com.google.gson.*;
import net.neoforged.neoforge.client.event.ModelEvent.*;
import net.minecraft.resources.Identifier;
import java.util.function.Function;

/** Wavefront positions are block units. Texture maps reference atlas identifiers. */
final class ObjMesh {
    private static Identifier relative(Identifier base,String file) {
        String path=base.getPath();
        return ModelResolver.id(file.contains(":") ? file : base.getNamespace()+":"+path.substring(0,path.lastIndexOf('/')+1)+file);
    }

    private static String[] fields(String line) {
        return line.split("#(?=\\s|$)",2)[0].strip().split("\\s+");
    }

    private static void materials(String text, Map<String,String> maps,Map<String,JsonObject> properties) {
        String name="";
        for (var line : text.lines().toList()) {
            var f=fields(line);
            if (f[0].equals("newmtl")) name=f[1];
            var attrs=properties.computeIfAbsent(name,k->new JsonObject());
            switch (f[0]) {
                case "d" -> attrs.addProperty("alpha",Float.parseFloat(f[f.length-1]));
                case "Tr" -> attrs.addProperty("alpha",1-Float.parseFloat(f[1]));
                case "Ke" -> {
                    float intensity=Math.max(Float.parseFloat(f[1]),Math.max(Float.parseFloat(f[2]),Float.parseFloat(f[3])));
                    attrs.addProperty("light_emission",Math.clamp(Math.round(15*intensity),0,15));
                }
            }
            if (f[0].equals("map_Kd")) maps.put(name,f[f.length-1]);
        }
    }

    private static float[] get(List<float[]> values,String index) {
        int n=Integer.parseInt(index);
        return values.get(n<0 ? values.size()+n : n-1);
    }

    private static boolean flag(JsonObject json,String key,boolean fallback) {
        return json.has(key) ? json.get(key).getAsBoolean() : fallback;
    }

    static Model parse(JsonObject json,TextureSlots slots,Function<Identifier,String> files,JsonObject defaults) {
        var properties=new HashMap<String,JsonObject>();
        var id=ModelResolver.id(json.get("model").getAsString());
        var points=new ArrayList<float[]>();
        var normals=new ArrayList<float[]>();
        var uv=new ArrayList<float[]>();
        var maps=new HashMap<String,String>();
        var textures=new LinkedHashMap<Material,Integer>();
        var quads=new ArrayList<Quad>();
        boolean flip=flag(json,"flip_v",false), shade=flag(json,"shade_quads",true);
        boolean cull=flag(json,"automatic_culling",true);
        if (json.has("mtl_override")) materials(files.apply(ModelResolver.id(json.get("mtl_override").getAsString())),maps,properties);
        var groups=new HashSet<String>();
        if (json.has("groups")) for (var g:json.getAsJsonArray("groups")) groups.add(g.getAsString());
        String material="texture", group="", object="";
        for (var line : files.apply(id).lines().toList()) {
            var f=fields(line);
            switch (f[0]) {
                case "mtllib" -> {
                    if (!json.has("mtl_override")) materials(files.apply(relative(id,f[1])),maps,properties);
                }
                case "usemtl" -> material=f[1];
                case "g" -> group=f.length>1 ? f[1] : "";
                case "o" -> object=f[1];
                case "v","vn" -> (f[0].equals("v") ? points : normals).add(new float[]{
                        Float.parseFloat(f[1]), Float.parseFloat(f[2]), Float.parseFloat(f[3])});
                case "vt" -> uv.add(new float[]{Float.parseFloat(f[1]),Float.parseFloat(f[2])});
                case "f" -> {
                    if (!groups.isEmpty() && !groups.contains(group) && !groups.contains(object)) continue;
                    String key=slots.getMaterial(material) != null ? "#"+material : maps.getOrDefault(material,"#texture");
                    if (key.endsWith(".png")) key=key.substring(0,key.length()-4);
                    if (!key.startsWith("#") && !key.contains(":")) key=id.getNamespace()+":"+key;
                    var texture=key.startsWith("#") ? ModelResolver.texture(slots,key) : new Material(ModelResolver.id(key));
                    int slot=textures.computeIfAbsent(texture,t->textures.size());
                    var vs=new ArrayList<Vertex>();
                    float[] normal=new float[3];
                    for (int i=1;i<f.length && !f[i].startsWith("#");i++) {
                        var ref=f[i].split("/",-1);
                        var p=get(points,ref[0]);
                        var t=ref.length>1 && !ref[1].isEmpty() ? get(uv,ref[1]) : new float[]{i<3?0:1,i==1||i==4?0:1};
                        if (ref.length>2 && !ref[2].isEmpty()) {
                            var n=get(normals,ref[2]);
                            for (int j=0;j<3;j++) normal[j]+=n[j];
                        }
                        vs.add(new Vertex(p[0]*16,p[1]*16,p[2]*16,t[0]*16,(flip?1-t[1]:t[1])*16));
                    }
                    if (vs.size()<3) throw new IllegalArgumentException("Incomplete OBJ face");
                    int side=Meshes.normal(vs);
                    if (normal[new int[]{1,1,2,2,0,0}[side]]*(side%2==0?-1:1)<0) {
                        Collections.reverse(vs);
                        side^=1;
                    }
                    int boundary=side%2*16;
                    int face=side;
                    if (!cull || !vs.stream().allMatch(v->Math.abs((face<2?v.y():face<4?v.z():v.x())-boundary)<.0001))
                        side=-1;
                    var attrs=new JsonObject();
                    if (json.has("materials") && json.getAsJsonObject("materials").has(material))
                        Meshes.inherit(attrs,json.getAsJsonObject("materials").getAsJsonObject(material));
                    Meshes.inherit(attrs,defaults);
                    if (properties.containsKey(material)) Meshes.inherit(attrs,properties.get(material));
                    if (vs.size()==4) quads.add(Meshes.material(new Quad(slot,side,-1,shade,vs),attrs));
                    else for (int i=2;i<vs.size();i++) quads.add(Meshes.material(new Quad(slot,side,-1,shade,
                            List.of(vs.getFirst(),vs.get(i-1),vs.get(i),vs.get(i))),attrs));
                }
            }
        }
        if (quads.isEmpty()) throw new IllegalArgumentException("No OBJ faces for "+id);
        return Meshes.textured(List.copyOf(textures.keySet()), Meshes.fixed(quads), false);
    }
}
