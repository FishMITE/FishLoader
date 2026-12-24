package net.xiaoyu233.fml.config;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static net.xiaoyu233.fml.config.RtxOption.*;

/** Presets change rendering quality while retaining SDK, display and lens choices. */
public enum RtxProfile {
    HIGH("high","1","6"), EXTREME("extreme","2","8"), FILM("film","2","16"), PHOTO("photo","2","16");
    public final String key;
    private final String spp, depth;
    RtxProfile(String key,String spp,String depth) { this.key=key; this.spp=spp; this.depth=depth; }
    public void apply(Map<RtxOption,String> draft) {
        var target = new EnumMap<RtxOption,String>(RtxOption.class);
        defaults(target);
        target.forEach((key,value) -> { if (!key.locked()) draft.put(key,value); });
    }
    private void defaults(Map<RtxOption,String> draft) {
        draft.put(MODE,this==PHOTO ? "photo" : "extreme");
        draft.put(SPP,spp);
        draft.put(DEPTH,depth);
        for (var o : List.of(ENTITIES,HAND,LIGHTS,MOVING,DI,GI,FILTER,MOTION,PBR,WEATHER,AIR,WATER,CAUSTICS,
                GLASS,TRANSMISSION,CLOUDS,WET,STREAM,POST,BLOOM,GRADE)) draft.put(o,"true");
        draft.put(DETAIL,this==HIGH ? "32" : this==EXTREME ? "64" : "128");
        draft.put(PARALLAX,Boolean.toString(this!=HIGH));
        draft.put(SHAFTS,Boolean.toString(this!=HIGH));
        draft.put(FOG,Boolean.toString(this!=HIGH));
        draft.put(LOD,this==HIGH ? "64" : this==EXTREME ? "96" : "128");
    }
    public static RtxProfile match(Map<RtxOption,String> d) {
        for (var profile : values()) {
            var candidate = new EnumMap<>(d);
            profile.defaults(candidate);
            if (candidate.equals(d)) return profile;
        }
        return null;
    }
}
